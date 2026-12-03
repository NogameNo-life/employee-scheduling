package org.acme.employeescheduling.repository.tabu;

import java.util.List;
import java.util.UUID;

import org.acme.employeescheduling.entity.tabu.BdRgr;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Timesheets (BD_RGR). Reads the tabu2 database (see TabuDataSourceConfig).
 */
public interface TimesheetRepository extends JpaRepository<BdRgr, UUID> {

    /** The non-deleted rows of one department (OBJ) and month; ordered, so a reload gives the same result. */
    @Query("select t from BdRgr t where t.department = :department and t.year = :year and t.month = :month"
            + " and coalesce(t.deleted, 0) = 0 order by t.employeeId, t.id")
    List<BdRgr> findByDepartmentAndMonth(@Param("department") String department, @Param("year") int year,
            @Param("month") int month);
}
