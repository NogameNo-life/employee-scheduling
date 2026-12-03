package org.acme.employeescheduling.service;

import java.time.LocalDate;

import org.acme.employeescheduling.domain.Absence;
import org.acme.employeescheduling.domain.AbsenceType;
import org.acme.employeescheduling.domain.CrewSchedule;

/** Absences for tests, without a timesheet. */
final class TestAbsences {

    private TestAbsences() {
    }

    static Absence add(CrewSchedule schedule, int employeeId, AbsenceType type, LocalDate from, LocalDate to) {
        String code = switch (type) {
            case SICK_LEAVE -> "Б";
            case VACATION -> "О";
            case OTHER -> "А";
            case DISMISSAL -> "";
        };
        Absence absence = new Absence(employeeId + "-" + from + "-" + code, type, code, from, to);
        schedule.getEmployees().stream().filter(e -> e.getId() == employeeId).findFirst().orElseThrow()
                .getAbsences().add(absence);
        return absence;
    }
}
