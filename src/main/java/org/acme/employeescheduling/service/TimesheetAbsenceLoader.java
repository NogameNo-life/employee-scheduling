package org.acme.employeescheduling.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.acme.employeescheduling.domain.Absence;
import org.acme.employeescheduling.domain.AbsenceType;
import org.acme.employeescheduling.entity.tabu.BdRgr;
import org.acme.employeescheduling.repository.tabu.TimesheetRepository;
import org.acme.employeescheduling.service.StabDecoder.TimesheetDay;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Absences of one month from the timesheet (BD_RGR.STAB, tabu2). Only the absences are used, not the hours. Never
 * fails: without a timesheet the result is empty and has a warning.
 */
@Service
public class TimesheetAbsenceLoader {

    private static final Logger LOGGER = LoggerFactory.getLogger(TimesheetAbsenceLoader.class);

    private final TimesheetRepository repository;

    public TimesheetAbsenceLoader(TimesheetRepository repository) {
        this.repository = repository;
    }

    /**
     * @param absences personnel number -> absences by date, without overlaps; only employees who have one
     * @param warning  for the user; not null: the timesheet could not be read or has no rows, {@code absences} is
     *                 empty and says nothing about who is absent
     */
    public record TimesheetAbsences(Map<Integer, List<Absence>> absences, String warning) {
    }

    /** One department (OBJ). */
    public TimesheetAbsences load(String department, YearMonth month) {
        return load(List.of(department), month);
    }

    /** Several departments together: an employee can have rows in more than one. */
    public TimesheetAbsences load(Collection<String> departments, YearMonth month) {
        List<BdRgr> rows = new ArrayList<>();
        try {
            for (String department : departments) {
                rows.addAll(findRows(department, month));
            }
        } catch (RuntimeException e) {
            LOGGER.warn("Could not read the timesheet (BD_RGR, tabu2) of {} for departments {}.", month, departments, e);
            return new TimesheetAbsences(Map.of(), "Табель недоступен");
        }
        if (rows.isEmpty()) {
            LOGGER.warn("The timesheet (BD_RGR) has no rows of {} for departments {}.", month, departments);
            return new TimesheetAbsences(Map.of(), "В табеле нет строк за %02d.%d".formatted(month.getMonthValue(),
                    month.getYear()));
        }
        return new TimesheetAbsences(toAbsences(rows, month), null);
    }

    protected List<BdRgr> findRows(String department, YearMonth month) {
        return repository.findByDepartmentAndMonth(department, month.getYear(), month.getMonthValue());
    }

    /** Absences of the employees; the rows of one employee are merged. */
    static Map<Integer, List<Absence>> toAbsences(List<BdRgr> rows, YearMonth month) {
        Map<Integer, List<BdRgr>> rowsByEmployee = new LinkedHashMap<>();
        for (BdRgr row : rows) {
            if (row.employeeId != null) {
                rowsByEmployee.computeIfAbsent(row.employeeId, id -> new ArrayList<>()).add(row);
            }
        }
        long withSeveralRows = rowsByEmployee.values().stream().filter(list -> list.size() > 1).count();
        if (withSeveralRows > 0) {
            LOGGER.info("Timesheet of {}: {} employees have several rows, their absences are merged.", month,
                    withSeveralRows);
        }

        Map<Integer, List<Absence>> result = new LinkedHashMap<>();
        rowsByEmployee.forEach((employeeId, employeeRows) -> {
            List<Absence> absences = toAbsences(employeeId, employeeRows, month);
            if (!absences.isEmpty()) {
                result.put(employeeId, absences);
            }
        });
        return result;
    }

    /**
     * Consecutive absence days with the same designation are one absence. Days off between them do not split it, but
     * days off at its start or end are not part of it.
     */
    private static List<Absence> toAbsences(int employeeId, List<BdRgr> rows, YearMonth month) {
        List<List<TimesheetDay>> decoded = rows.stream()
                .map(row -> StabDecoder.decode(row.stab, month.lengthOfMonth()))
                .toList();
        List<Absence> result = new ArrayList<>();
        String code = null; // of the open absence
        LocalDate from = null;
        LocalDate to = null;
        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            int index = day - 1;
            List<TimesheetDay> sameDay = decoded.stream().map(days -> days.get(index)).toList();
            String dayCode = absenceCode(employeeId, month.atDay(day), sameDay);
            boolean dayOff = dayCode == null && sameDay.stream().allMatch(TimesheetDay::isDayOff);
            if (dayOff) {
                continue;
            }
            if (code != null && !code.equals(dayCode)) {
                result.add(Absence.of(employeeId, code, from, to));
                code = null;
            }
            if (dayCode != null) {
                if (code == null) {
                    code = dayCode;
                    from = month.atDay(day);
                }
                to = month.atDay(day);
            }
        }
        if (code != null) {
            result.add(Absence.of(employeeId, code, from, to));
        }
        return List.copyOf(result);
    }

    /**
     * The designation of the absence on a day, null if there is none. If the rows of the employee disagree: an
     * absence wins over work, sick leave over vacation, vacation over the others, then the first row.
     */
    private static String absenceCode(int employeeId, LocalDate date, List<TimesheetDay> sameDay) {
        List<String> codes = sameDay.stream().filter(TimesheetDay::isAbsence).map(day -> day.text().trim()).distinct()
                .toList();
        if (codes.size() > 1) {
            LOGGER.warn("Timesheet: employee {} has different absences {} on {}.", employeeId, codes, date);
        }
        return codes.stream().min((a, b) -> Integer.compare(priority(a), priority(b))).orElse(null);
    }

    private static int priority(String code) {
        return switch (AbsenceType.fromCode(code)) {
            case SICK_LEAVE -> 0;
            case VACATION -> 1;
            default -> 2;
        };
    }
}
