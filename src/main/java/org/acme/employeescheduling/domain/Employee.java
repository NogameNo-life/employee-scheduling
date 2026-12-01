package org.acme.employeescheduling.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Employee (BD_CARD.TABN). */
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Employee {

    /** Order of the employees of a crew: by position (employees without one last), then by name. */
    public static final Comparator<Employee> BY_POSITION_AND_NAME = Comparator
            .comparing(Employee::getPosition, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Employee::getFullName, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Employee::getId);

    @EqualsAndHashCode.Include
    private Integer id;

    private String fullName;

    /** Position in the crew, for display (PLR_TB.POS); null: not set. */
    private Integer position;

    /** The crew this employee belongs to at the start of the month (PLR_TB). */
    private Crew crew;

    /** Moves to another crew during the month, sorted by date (see {@link #getCrewOn}). */
    private List<CrewChange> crewChanges = new ArrayList<>();

    /** Vacation, sick leave, ...: from the timesheet (BD_RGR), sorted by date, they do not overlap. */
    private List<Absence> absences = new ArrayList<>();

    public Employee(Integer id, String fullName, Crew crew) {
        this.id = id;
        this.fullName = fullName;
        this.crew = crew;
    }

    /** The crew on {@code date}: {@link #crew}, or the crew of the last change up to that date. */
    public Crew getCrewOn(LocalDate date) {
        Crew result = crew;
        for (CrewChange change : crewChanges) {
            if (!change.from().isAfter(date)) {
                result = change.crew();
            }
        }
        return result;
    }

    /** Every crew the employee is in during the month: {@link #crew} and the crews of the changes. */
    @JsonIgnore
    public Set<Crew> getCrewsOfMonth() {
        Set<Crew> crews = new LinkedHashSet<>();
        crews.add(crew);
        crewChanges.forEach(change -> crews.add(change.crew()));
        return crews;
    }

    public Optional<Absence> getAbsenceOn(LocalDate date) {
        return absences.stream().filter(absence -> absence.covers(date)).findFirst();
    }

    public boolean isUnavailableOn(LocalDate date) {
        return getAbsenceOn(date).isPresent();
    }

    @Override
    public String toString() {
        return fullName + " (" + id + ")";
    }
}
