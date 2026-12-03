package org.acme.employeescheduling.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Decodes the monthly timesheet string BD_RGR.STAB (TABU2). Port of the functions decodeST, decodeST1 and GetRVR of
 * the timesheet program; GetSTday, ss12 and val are rewritten from the format of the real strings.
 *
 * <p>
 * The month string is a list of days: {@code /<day>:<day string>}, and {@code /0:<totals>} for the whole month, e.g.
 * <pre>
 * /1:4!4!20_22_22_24;#60=1;;RN=2/2:7!7!0_1_2_6_6_8;#61=2;;RN=5/3:0!0;#0=4/.../0:165!165;;RN=56;RP=4
 * </pre>
 * A day string is {@code <hours>[;#<ng>=<trd>][;$<text>][;;<KEY>=<value>;...]}, where {@code <hours>} is
 * {@code fact[!schedule[!third]]}:
 * <ul>
 * <li>fact: hours worked; 100 is added as a flag (see {@link Hours#flag()});</li>
 * <li>schedule: hours by the schedule (for the balance);</li>
 * <li>third: in the original program "hours by the original schedule"; in the real strings it is a list of work
 * intervals, e.g. {@code 20_22_22_24} = 20:00-22:00 and 22:00-24:00 (see {@link Hours#intervals()}).</li>
 * </ul>
 * ng is the code of the kind of time (NS_TRD), trd the type of the day ({@value #DAY_OFF_TRD} = day off,
 * {@value #ABSENCE_TRD} = absence), text the designation shown in the timesheet ("Вх" for a day off, "Б", "О", "А"
 * for an absence), and the {@code KEY=value} list extra hours, e.g. {@code RN} = night hours, {@code RP} = hours on a
 * public holiday.
 *
 * <p>
 * Seen in real strings: work {@code 8!8!8_13_14_17;#13=0}, day off {@code 0!0;#0=4}, absence
 * {@code 100!8;#47=7;$Б} (sick leave, ng 47), {@code 100!0;#45=7;$О} (vacation, ng 45), {@code 100!8;#44=7;$А}
 * (ng 44). In an absence the fact has the +100 flag: 100 = 0 hours worked.
 *
 * <p>
 * The original functions return arrays; here they return records with the same values:
 * {@code decodeST1} -> [ng, trd, tr, tg, tb, nb, rs] = {@link TimesheetDay}.
 */
public final class StabDecoder {

    /** trd of a day off. */
    public static final int DAY_OFF_TRD = 4;

    /** trd of an absence (sick leave, vacation, ...): the designation says which one. */
    public static final int ABSENCE_TRD = 7;

    /** Designation of a day off (empty day string or trd = {@value #DAY_OFF_TRD}). */
    public static final String DAY_OFF_TEXT = "Вх";

    private StabDecoder() {
    }

    /**
     * Hours of a day ({@code GetRVR}).
     *
     * @param fact      hours worked (without the +100 flag)
     * @param schedule  hours by the schedule
     * @param third     the third value as the original program reads it ({@code val} of the third part): for an
     *                  interval list like {@code 20_22_22_24} it is the first number (20), not a number of hours
     * @param flag      true when the fact had 100 added: in the real strings, a day that was not worked (absence)
     * @param intervals the third part when it is an interval list ({@code 8_13.5_14.5_20} -> 8-13.5, 14.5-20,
     *                  in hours of the day); empty otherwise
     */
    public record Hours(double fact, double schedule, double third, boolean flag, List<Interval> intervals) {
    }

    /** A work interval in hours of the day, e.g. 14.5-20 = 14:30-20:00. */
    public record Interval(double from, double to) {
    }

    /**
     * One day of the timesheet ({@code decodeST1}).
     *
     * @param day    day of the month (1..31), 0 for the month totals
     * @param ng     code of the kind of time (NS_TRD), 0 if none
     * @param trd    type of the day, {@value #DAY_OFF_TRD} = day off
     * @param hours  hours of the day
     * @param text   designation (nb): "Вх" for a day off, the text after {@code ;$} otherwise ("" if none)
     * @param rs     the {@code KEY=value} list as the original returns it: {@code ;RN=2;RP=4;} (";;" if none)
     * @param extras the same list as a map, e.g. RN -> 2, RP -> 4
     */
    public record TimesheetDay(int day, int ng, int trd, Hours hours, String text, String rs, Map<String, Double> extras) {

        public boolean isDayOff() {
            return trd == DAY_OFF_TRD;
        }

        /** An absence (trd = {@value #ABSENCE_TRD}); {@link #text()} says which one, e.g. "Б". */
        public boolean isAbsence() {
            return trd == ABSENCE_TRD;
        }
    }

    /** The days 1..{@code days} of the month string ({@code decodeST}); a missing day is a day off. */
    public static List<TimesheetDay> decode(String stab, int days) {
        int count = days <= 0 ? 1 : days; // if (empty(n)) n := 1
        List<TimesheetDay> result = new ArrayList<>(count);
        for (int day = 1; day <= count; day++) {
            result.add(decodeDay(day, dayString(stab, day)));
        }
        return result;
    }

    /**
     * The month totals ({@code /0:...}); a day off when there are none. Not in the original decodeST. The hours are
     * read without the +100 flag of a day: a month has more than 100 hours (165 stays 165).
     */
    public static TimesheetDay totals(String stab) {
        String totals = dayString(stab, 0);
        if (totals.isBlank()) {
            return decodeDay(0, totals);
        }
        TimesheetDay day = decodeDay(0, totals);
        return new TimesheetDay(0, day.ng(), day.trd(), hours(totals, false), day.text(), day.rs(), day.extras());
    }

    /** One day string ({@code decodeST1}). */
    public static TimesheetDay decodeDay(int day, String dayString) {
        if (dayString == null || dayString.isBlank()) {
            // afill(mRet, 0); trd := 4; nb := 'Вх'; rs := ''
            return new TimesheetDay(day, 0, DAY_OFF_TRD, new Hours(0, 0, 0, false, List.of()), DAY_OFF_TEXT, "",
                    Map.of());
        }
        String kind = between(dayString, "#", ";");
        int ip = at("=", kind);
        int ng = (int) val(left(kind, ip - 1));
        int trd = (int) val(from(kind, ip + 1));
        Hours hours = hours(dayString);
        String text = trd == DAY_OFF_TRD ? DAY_OFF_TEXT : between(dayString, ";$", ";");
        String extrasText = between(dayString, ";;", "/");
        return new TimesheetDay(day, ng, trd, hours, text, ";" + extrasText + ";", extras(extrasText));
    }

    /** {@code GetRVR}: fact!schedule!third, or fact!schedule, or one number for all three. */
    static Hours hours(String dayString) {
        return hours(dayString, true);
    }

    /** @param dayFlag true: a fact of 100 or more is the +100 flag of a day (GetRVR); false: the month totals */
    private static Hours hours(String dayString, boolean dayFlag) {
        String s1 = between(dayString, "", ";");
        double fact;
        double schedule;
        double third;
        String thirdPart = null;
        int ip = at("!", s1);
        if (ip > 0) {
            fact = val(left(s1, ip - 1));
            s1 = from(s1, ip + 1);
            ip = at("!", s1);
            if (ip > 0) {
                schedule = val(left(s1, ip - 1));
                thirdPart = from(s1, ip + 1);
                third = val(thirdPart);
            } else {
                schedule = val(s1);
                third = schedule;
            }
        } else {
            fact = val(s1);
            schedule = fact;
            third = fact;
        }
        boolean flag = dayFlag && fact >= 100;
        if (flag) {
            fact -= 100;
        }
        return new Hours(fact, schedule, third, flag, intervals(thirdPart));
    }

    /** {@code 8_13.5_14.5_20} -> [8-13.5, 14.5-20]; empty if the part is not an even list of numbers with '_'. */
    static List<Interval> intervals(String part) {
        if (part == null || !part.contains("_")) {
            return List.of();
        }
        String[] numbers = part.trim().split("_");
        if (numbers.length % 2 != 0) {
            return List.of();
        }
        List<Interval> intervals = new ArrayList<>();
        for (int i = 0; i < numbers.length; i += 2) {
            try {
                intervals.add(new Interval(Double.parseDouble(numbers[i]), Double.parseDouble(numbers[i + 1])));
            } catch (NumberFormatException e) {
                return List.of();
            }
        }
        return List.copyOf(intervals);
    }

    /** {@code RN=2;RP=4} -> {RN=2, RP=4}; parts without '=' are skipped. */
    static Map<String, Double> extras(String text) {
        Map<String, Double> extras = new LinkedHashMap<>();
        for (String part : text.split(";")) {
            int eq = part.indexOf('=');
            if (eq > 0) {
                extras.put(part.substring(0, eq).trim(), val(part.substring(eq + 1)));
            }
        }
        return Map.copyOf(extras);
    }

    // ---------- The string functions of the original language ----------

    /** {@code GetSTday(st, day)}: the text after {@code /<day>:} up to the next '/'; "" if the day is not there. */
    static String dayString(String stab, int day) {
        if (stab == null) {
            return "";
        }
        String marker = "/" + day + ":";
        int start = stab.indexOf(marker);
        if (start < 0) {
            return "";
        }
        start += marker.length();
        int end = stab.indexOf('/', start);
        return end < 0 ? stab.substring(start) : stab.substring(start, end);
    }

    /**
     * {@code ss12(s, start, end)}: the text after the first {@code start} ("" = from the beginning) up to the next
     * {@code end} (not found = up to the end of the string). "" if {@code start} is not found.
     */
    static String between(String s, String start, String end) {
        int from = 0;
        if (!start.isEmpty()) {
            int found = s.indexOf(start);
            if (found < 0) {
                return "";
            }
            from = found + start.length();
        }
        int to = s.indexOf(end, from);
        return to < 0 ? s.substring(from) : s.substring(from, to);
    }

    /** {@code at(what, s)}: 1-based position, 0 if not found. */
    static int at(String what, String s) {
        return s.indexOf(what) + 1;
    }

    /** {@code left(s, n)}: the first n characters; "" for n <= 0. */
    static String left(String s, int n) {
        return n <= 0 ? "" : s.substring(0, Math.min(n, s.length()));
    }

    /** {@code s[pos]} (1-based): the text from that position to the end; "" past the end. */
    static String from(String s, int pos) {
        return pos < 1 ? s : pos > s.length() ? "" : s.substring(pos - 1);
    }

    /** {@code val(s)}: the number at the start of the string (spaces skipped), 0 if there is none: "20_22" -> 20. */
    static double val(String s) {
        if (s == null) {
            return 0;
        }
        String t = s.stripLeading();
        int i = 0;
        if (i < t.length() && (t.charAt(i) == '-' || t.charAt(i) == '+')) {
            i++;
        }
        boolean digits = false;
        boolean dot = false;
        while (i < t.length()) {
            char c = t.charAt(i);
            // ASCII digits only: Character.isDigit also accepts e.g. '٣', which Double.parseDouble rejects
            if (c >= '0' && c <= '9') {
                digits = true;
            } else if (c == '.' && !dot) {
                dot = true;
            } else {
                break;
            }
            i++;
        }
        if (!digits) {
            return 0;
        }
        String number = t.substring(0, i);
        if (number.endsWith(".")) {
            number = number.substring(0, number.length() - 1);
        }
        try {
            return Double.parseDouble(number);
        } catch (NumberFormatException e) {
            // Not expected (only ASCII digits, a sign and one dot), but like val(): no number = 0
            return 0;
        }
    }
}
