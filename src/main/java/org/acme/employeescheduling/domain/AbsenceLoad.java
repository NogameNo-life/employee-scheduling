package org.acme.employeescheduling.domain;

import java.time.LocalDateTime;

/**
 * Where the absences of a version come from.
 *
 * @param employees employees of the version with an absence
 * @param absences  absences of the version
 * @param loadedAt  the last time the timesheet was read; null: never (the absences are unknown)
 * @param warning   why the last reading failed, for the user; null: it was successful
 */
public record AbsenceLoad(int employees, int absences, LocalDateTime loadedAt, String warning) {
}
