package org.acme.employeescheduling.domain;

/** Why an employee does not work for a period (see {@link Absence}). */
public enum AbsenceType {
    VACATION,
    SICK_LEAVE,
    /**
     * Left the company: the absence has no end. TODO: not produced, it is not known yet how a dismissal looks in
     * the timesheet (BD_RGR.STAB).
     */
    DISMISSAL,
    OTHER;

    /** The type of a timesheet designation: "Б" sick leave, "О" vacation, anything else OTHER. */
    public static AbsenceType fromCode(String code) {
        if ("Б".equals(code)) {
            return SICK_LEAVE;
        }
        return "О".equals(code) ? VACATION : OTHER;
    }
}
