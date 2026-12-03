package org.acme.employeescheduling.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.acme.employeescheduling.service.StabDecoder.Interval;
import org.acme.employeescheduling.service.StabDecoder.TimesheetDay;
import org.junit.jupiter.api.Test;

class StabDecoderTest {

    /** A real BD_RGR.STAB (December, 31 days): night 20-24, night 0-8, day off, day 8-20, ... */
    private static final String STAB = "/1:4!4!20_22_22_24;#60=1;;RN=2/2:7!7!0_1_2_6_6_8;#61=2;;RN=5/3:0!0;#0=4"
            + "/4:11!11!8_13.5_14.5_20;#446=0/5:4!4!20_22_22_24;#60=1;;RN=2/6:7!7!0_1_2_6_6_8;#61=2;;RN=5/7:0!0;#0=4"
            + "/8:11!11!8_13.5_14.5_20;#446=0/9:4!4!20_22_22_24;#60=1;;RN=2/10:7!7!0_1_2_6_6_8;#61=2;;RN=5"
            + "/11:0!0;#0=4/12:11!11!8_13.5_14.5_20;#446=0/13:4!4!20_22_22_24;#60=1;;RN=2"
            + "/14:7!7!0_1_2_6_6_8;#61=2;;RN=5/15:0!0;#0=4/16:11!11!8_13.5_14.5_20;#446=0"
            + "/17:4!4!20_22_22_24;#60=1;;RN=2/18:7!7!0_1_2_6_6_8;#61=2;;RN=5/19:0!0;#0=4"
            + "/20:11!11!8_13.5_14.5_20;#446=0/21:4!4!20_22_22_24;#60=1;;RN=2/22:7!7!0_1_2_6_6_8;#61=2;;RN=5"
            + "/23:0!0;#0=4/24:11!11!8_13.5_14.5_20;#446=0/25:4!4!20_22_22_24;#60=1;;RN=2;RP=4"
            + "/26:7!7!0_1_2_6_6_8;#61=2;;RN=5/27:0!0;#0=4/28:11!11!8_13.5_14.5_20;#446=0"
            + "/29:4!4!20_22_22_24;#60=1;;RN=2/30:7!7!0_1_2_6_6_8;#61=2;;RN=5/31:0!0;#0=4/0:165!165;;RN=56;RP=4";

    @Test
    void decodesEveryDayOfTheMonth() {
        List<TimesheetDay> days = StabDecoder.decode(STAB, 31);

        assertThat(days).hasSize(31);
        assertThat(days).extracting(TimesheetDay::day).startsWith(1, 2, 3).endsWith(31);
        // The 4-day pattern: night start, night end, day off, day
        assertThat(days.subList(0, 8)).extracting(TimesheetDay::ng).containsExactly(60, 61, 0, 446, 60, 61, 0, 446);
        assertThat(days.subList(0, 8)).extracting(TimesheetDay::trd).containsExactly(1, 2, 4, 0, 1, 2, 4, 0);
        assertThat(days.subList(0, 4)).extracting(day -> day.hours().fact()).containsExactly(4.0, 7.0, 0.0, 11.0);
        // Sum of the fact hours = the month totals
        assertThat(days.stream().mapToDouble(day -> day.hours().fact()).sum()).isEqualTo(165.0);
    }

    @Test
    void nightStart() {
        TimesheetDay day = StabDecoder.decode(STAB, 31).get(0);

        assertThat(day.ng()).isEqualTo(60);
        assertThat(day.trd()).isEqualTo(1);
        assertThat(day.hours().fact()).isEqualTo(4.0);
        assertThat(day.hours().schedule()).isEqualTo(4.0);
        assertThat(day.hours().third()).isEqualTo(20.0); // val("20_22_22_24"), as in the original
        assertThat(day.hours().flag()).isFalse();
        assertThat(day.hours().intervals()).containsExactly(new Interval(20, 22), new Interval(22, 24));
        assertThat(day.text()).isEmpty();
        assertThat(day.rs()).isEqualTo(";RN=2;");
        assertThat(day.extras()).isEqualTo(Map.of("RN", 2.0));
        assertThat(day.isDayOff()).isFalse();
    }

    @Test
    void dayShiftWithABreak() {
        TimesheetDay day = StabDecoder.decode(STAB, 31).get(3);

        assertThat(day.ng()).isEqualTo(446);
        assertThat(day.trd()).isZero();
        assertThat(day.hours().fact()).isEqualTo(11.0);
        assertThat(day.hours().intervals()).containsExactly(new Interval(8, 13.5), new Interval(14.5, 20));
        assertThat(day.rs()).isEqualTo(";;");
        assertThat(day.extras()).isEmpty();
    }

    @Test
    void dayOff() {
        TimesheetDay day = StabDecoder.decode(STAB, 31).get(2);

        assertThat(day.ng()).isZero();
        assertThat(day.trd()).isEqualTo(StabDecoder.DAY_OFF_TRD);
        assertThat(day.isDayOff()).isTrue();
        assertThat(day.text()).isEqualTo("Вх");
        assertThat(day.hours().fact()).isZero();
        assertThat(day.hours().intervals()).isEmpty();
    }

    @Test
    void holidayHours() {
        TimesheetDay day = StabDecoder.decode(STAB, 31).get(24);

        assertThat(day.day()).isEqualTo(25);
        assertThat(day.rs()).isEqualTo(";RN=2;RP=4;");
        assertThat(day.extras()).isEqualTo(Map.of("RN", 2.0, "RP", 4.0));
    }

    @Test
    void dayTenIsNotDayOne() {
        // "/1:" must not match "/10:"
        assertThat(StabDecoder.dayString(STAB, 1)).isEqualTo("4!4!20_22_22_24;#60=1;;RN=2");
        assertThat(StabDecoder.dayString(STAB, 10)).isEqualTo("7!7!0_1_2_6_6_8;#61=2;;RN=5");
    }

    @Test
    void monthTotals() {
        TimesheetDay totals = StabDecoder.totals(STAB);

        assertThat(totals.day()).isZero();
        assertThat(totals.hours().fact()).isEqualTo(165.0); // not the +100 flag of a day
        assertThat(totals.hours().flag()).isFalse();
        assertThat(totals.hours().schedule()).isEqualTo(165.0);
        assertThat(totals.extras()).isEqualTo(Map.of("RN", 56.0, "RP", 4.0));
    }

    @Test
    void emptyOrMissingDayIsADayOff() {
        assertThat(StabDecoder.decode("", 3)).allSatisfy(day -> {
            assertThat(day.isDayOff()).isTrue();
            assertThat(day.text()).isEqualTo("Вх");
            assertThat(day.rs()).isEmpty();
        });
        assertThat(StabDecoder.decode(null, 1)).singleElement().satisfies(day -> assertThat(day.isDayOff()).isTrue());
        // n empty -> 1 day, as in the original
        assertThat(StabDecoder.decode(STAB, 0)).hasSize(1);
    }

    /** An office schedule (8-17) with absences, in the format of the real strings (made-up days). */
    private static final String WITH_ABSENCES = "/1:0!0;#0=4/2:8!8!8_13_14_17;#13=0/3:100!8;#47=7;$Б"
            + "/4:100!8;#47=7;$Б/5:100!0;#45=7;$О/6:100!8;#44=7;$А/7:8!8!8.5_13_14_17.5;#16=0/0:116!48";

    @Test
    void absences() {
        List<TimesheetDay> days = StabDecoder.decode(WITH_ABSENCES, 7);

        assertThat(days).extracting(TimesheetDay::isAbsence)
                .containsExactly(false, false, true, true, true, true, false);
        assertThat(days).extracting(TimesheetDay::text).containsExactly("Вх", "", "Б", "Б", "О", "А", "");
        assertThat(days).extracting(TimesheetDay::ng).containsExactly(0, 13, 47, 47, 45, 44, 16);

        TimesheetDay sick = days.get(2);
        assertThat(sick.trd()).isEqualTo(StabDecoder.ABSENCE_TRD);
        assertThat(sick.hours().fact()).isZero(); // 100 = flag + 0 hours
        assertThat(sick.hours().flag()).isTrue();
        assertThat(sick.hours().schedule()).isEqualTo(8.0);
        assertThat(sick.isDayOff()).isFalse();
        assertThat(sick.rs()).isEqualTo(";;");

        TimesheetDay vacationOnAWeekend = days.get(4);
        assertThat(vacationOnAWeekend.hours().schedule()).isZero();
        assertThat(vacationOnAWeekend.isAbsence()).isTrue();

        assertThat(days.get(6).hours().intervals()).containsExactly(new Interval(8.5, 13), new Interval(14, 17.5));
    }

    @Test
    void oneNumberIsAllThreeHoursAndHundredIsAFlag() {
        assertThat(StabDecoder.hours("8;#1=0")).satisfies(hours -> {
            assertThat(hours.fact()).isEqualTo(8.0);
            assertThat(hours.schedule()).isEqualTo(8.0);
            assertThat(hours.third()).isEqualTo(8.0);
        });
        assertThat(StabDecoder.hours("108!8;#1=0")).satisfies(hours -> {
            assertThat(hours.fact()).isEqualTo(8.0);
            assertThat(hours.flag()).isTrue();
        });
    }

    @Test
    void valReadsTheLeadingNumber() {
        assertThat(StabDecoder.val("20_22_22_24")).isEqualTo(20.0);
        assertThat(StabDecoder.val(" 13.5x")).isEqualTo(13.5);
        assertThat(StabDecoder.val("7.")).isEqualTo(7.0);
        assertThat(StabDecoder.val("")).isZero();
        assertThat(StabDecoder.val("abc")).isZero();
        assertThat(StabDecoder.val("+5")).isEqualTo(5.0);
        assertThat(StabDecoder.val("-.5")).isEqualTo(-0.5);
        // Other digits than 0-9 are not a number (Double.parseDouble would throw)
        assertThat(StabDecoder.val("٣")).isZero();
        assertThat(StabDecoder.val("５")).isZero();
        assertThat(StabDecoder.val("8٣")).isEqualTo(8.0);
        assertThat(StabDecoder.decodeDay(1, "٣!٣;#47=7;$Б").hours().fact()).isZero();
    }
}
