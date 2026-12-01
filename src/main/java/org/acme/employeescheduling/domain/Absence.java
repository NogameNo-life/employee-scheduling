package org.acme.employeescheduling.domain;

import java.time.LocalDate;

/**
 * The employee works no shift that starts on a date from {@code from} to {@code to} (both included), e.g. vacation
 * or sick leave. {@code to} is null for a dismissal: from {@code from} on. Read from the timesheet (BD_RGR), users
 * cannot enter absences.
 *
 * @param id   made from the data, so it is the same after a reload
 * @param code the designation in the timesheet, e.g. "Б", "О", "А" ("" if it has none)
 */
public record Absence(String id, AbsenceType type, String code, LocalDate from, LocalDate to) {

    /** An absence from the timesheet. */
    public static Absence of(int employeeId, String code, LocalDate from, LocalDate to) {
        return new Absence(employeeId + "-" + from + "-" + code, AbsenceType.fromCode(code), code, from, to);
    }

    public boolean covers(LocalDate date) {
        return !date.isBefore(from) && (to == null || !date.isAfter(to));
    }

    /**
     * The code shown in the program: "ОТ" for a vacation ("О" is the sleep day here), the timesheet code for OTHER
     * ("ПР" if it has none).
     */
    public String letter() {
        return switch (type) {
            case SICK_LEAVE -> "Б";
            case VACATION -> "ОТ";
            case DISMISSAL -> "У";
            case OTHER -> code == null || code.isBlank() ? "ПР" : code;
        };
    }
}
