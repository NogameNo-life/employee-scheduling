package org.acme.employeescheduling.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import org.acme.employeescheduling.domain.Absence;
import org.acme.employeescheduling.domain.AbsenceType;
import org.acme.employeescheduling.entity.tabu.BdRgr;
import org.acme.employeescheduling.repository.tabu.TimesheetRepository;
import org.acme.employeescheduling.service.TimesheetAbsenceLoader.TimesheetAbsences;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TimesheetAbsenceLoaderTest {

    private static final YearMonth DECEMBER = YearMonth.of(2026, 12);

    private final TimesheetRepository repository = mock(TimesheetRepository.class);
    private final TimesheetAbsenceLoader loader = new TimesheetAbsenceLoader(repository);

    private static BdRgr row(int employeeId, String stab) {
        BdRgr row = new BdRgr();
        row.employeeId = employeeId;
        row.stab = stab;
        return row;
    }

    private static String absent(int from, int to, String code) {
        return days(from, to, "100!8;#47=7;$" + code);
    }

    private static String off(int from, int to) {
        return days(from, to, "0!0;#0=4");
    }

    private static String work(int from, int to) {
        return days(from, to, "8!8!8_13_14_17;#13=0");
    }

    private static String days(int from, int to, String text) {
        StringBuilder stab = new StringBuilder();
        for (int day = from; day <= to; day++) {
            stab.append('/').append(day).append(':').append(text);
        }
        return stab.toString();
    }

    /** "Б 3-6, А 20-26" of employee 1. */
    private static List<String> absences(YearMonth month, BdRgr... rows) {
        return TimesheetAbsenceLoader.toAbsences(List.of(rows), month).getOrDefault(1, List.of()).stream()
                .map(a -> a.code() + " " + a.from().getDayOfMonth() + "-" + a.to().getDayOfMonth())
                .toList();
    }

    @Test
    void twoAbsencesWithTheirDatesAndCodes() {
        BdRgr row = row(1, work(1, 2) + absent(3, 6, "Б") + off(7, 8) + work(9, 18) + off(19, 19) + absent(20, 26, "А")
                + off(27, 27) + work(28, 31) + "/0:116!48");

        List<Absence> absences = TimesheetAbsenceLoader.toAbsences(List.of(row), DECEMBER).get(1);

        assertThat(absences).containsExactly(
                new Absence("1-2026-12-03-Б", AbsenceType.SICK_LEAVE, "Б", DECEMBER.atDay(3), DECEMBER.atDay(6)),
                new Absence("1-2026-12-20-А", AbsenceType.OTHER, "А", DECEMBER.atDay(20), DECEMBER.atDay(26)));
    }

    @Test
    void aWeekendBetweenDifferentAbsencesBelongsToNone() {
        assertThat(absences(DECEMBER, row(1, absent(3, 4, "Б") + off(5, 6) + absent(7, 9, "А") + work(10, 31))))
                .containsExactly("Б 3-4", "А 7-9");
    }

    @Test
    void vacationOverAWeekendIsOneAbsence() {
        assertThat(absences(DECEMBER, row(1, work(1, 1) + off(2, 2) + absent(3, 4, "О") + off(5, 6)
                + absent(7, 9, "О") + off(10, 11) + work(12, 31)))).containsExactly("О 3-9");
    }

    @Test
    void workSplitsAnAbsence() {
        assertThat(absences(DECEMBER, row(1, absent(1, 2, "Б") + work(3, 3) + absent(4, 5, "Б") + work(6, 31))))
                .containsExactly("Б 1-2", "Б 4-5");
    }

    @Test
    void codes() {
        assertThat(AbsenceType.fromCode("О")).isEqualTo(AbsenceType.VACATION);
        assertThat(AbsenceType.fromCode("ож")).isEqualTo(AbsenceType.OTHER);
        assertThat(absences(DECEMBER, row(1, absent(1, 31, "ож")))).containsExactly("ож 1-31");
        assertThat(absences(DECEMBER, row(1, absent(1, 1, "Р") + absent(2, 2, "А")))).containsExactly("Р 1-1", "А 2-2");
    }

    @Test
    void rowsOfOneEmployeeAreMerged() {
        assertThat(absences(DECEMBER, row(1, work(1, 4) + absent(5, 8, "Б")), row(1, absent(9, 10, "Б") + work(11, 31))))
                .containsExactly("Б 5-10");
        // An absence wins over work, sick leave over the others; work in one row is not a day off
        assertThat(absences(DECEMBER, row(1, absent(1, 4, "О") + work(5, 31)),
                row(1, work(1, 1) + absent(2, 2, "Б") + off(3, 31)))).containsExactly("О 1-1", "Б 2-2", "О 3-4");
        assertThat(absences(DECEMBER, row(1, absent(1, 1, "Б") + off(2, 2) + absent(3, 3, "Б")),
                row(1, work(2, 2)))).containsExactly("Б 1-1", "Б 3-3");
    }

    @Test
    void employeesWithoutAbsencesAreNotInTheMap() {
        assertThat(TimesheetAbsenceLoader.toAbsences(List.of(row(1, work(1, 31)), row(2, null), row(3, "/0:0!0")),
                DECEMBER)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({ "2027-02, 28", "2028-02, 29", "2026-11, 30", "2026-12, 31" })
    void lastDayOfTheMonth(YearMonth month, int days) {
        // The string has 31 days: days after the end of the month are ignored
        assertThat(absences(month, row(1, absent(1, 31, "Б")))).containsExactly("Б 1-" + days);
        assertThat(absences(month, row(1, work(1, days - 1) + absent(days, days, "О"))))
                .containsExactly("О " + days + "-" + days);
    }

    @Test
    void readsEveryDepartment() {
        when(repository.findByDepartmentAndMonth("A", 2026, 12)).thenReturn(List.of(row(1, absent(1, 2, "Б"))));
        when(repository.findByDepartmentAndMonth("B", 2026, 12)).thenReturn(List.of(row(2, absent(3, 3, "О"))));

        TimesheetAbsences result = loader.load(List.of("A", "B"), DECEMBER);

        assertThat(result.warning()).isNull();
        assertThat(result.absences()).containsOnlyKeys(1, 2);
        assertThat(loader.load("A", DECEMBER).absences()).containsOnlyKeys(1);
    }

    @Test
    void unreachableTimesheet() {
        when(repository.findByDepartmentAndMonth("A", 2026, 12)).thenThrow(new IllegalStateException("down"));

        assertThat(loader.load("A", DECEMBER)).isEqualTo(new TimesheetAbsences(Map.of(), "Табель недоступен"));
    }

    @Test
    void noRows() {
        assertThat(loader.load("A", DECEMBER))
                .isEqualTo(new TimesheetAbsences(Map.of(), "В табеле нет строк за 12.2026"));
    }
}
