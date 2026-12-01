package org.acme.employeescheduling.entity.tabu;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Timesheet of one employee for one month (BD_RGR in the tabu2 database). Only the columns the absences need; the
 * days are in {@link #stab} (see StabDecoder). An employee can have several rows in a month.
 */
@Entity
@Getter
@Setter
@Table(name = "BD_RGR", schema = "dbo")
public class BdRgr {

    @Id
    @Column(name = "F_GUID", nullable = false)
    public UUID id;

    @Column(name = "F_DEL")
    public Integer deleted;

    /** Personnel number (BD_CARD.TABN). */
    @Column(name = "TABN")
    public Integer employeeId;

    /** Year, 4 digits. */
    @Column(name = "GG")
    public Integer year;

    /** Month, 1..12. */
    @Column(name = "MM")
    public Integer month;

    @Column(name = "OBJ")
    public String department;

    /** The days of the month as one string. */
    @Column(name = "STAB")
    public String stab;
}
