package dev.daniel.healthexport;

import java.time.LocalDate;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.regex.*;

/** Parsing is independent of Android so date, unit and nap handling can be tested. */
public final class HealthData {
    public static String clean(String s) {
        return s == null ? "" : s.replace(' ', ' ').replaceAll("[\\u200e\\u200f\\u202a-\\u202e\\u2066-\\u2069]", "").trim();
    }
    public static String number(String s) {
        Matcher m = Pattern.compile("[+-]?\\d+(?:\\.\\d+)?").matcher(clean(s).replace(",", "").replace('−', '-'));
        return m.find() ? m.group() : null;
    }
    public static int minutes(String s) {
        Matcher m = Pattern.compile("(\\d+)\\s*(h|min)\\b").matcher(clean(s));
        int total = 0; boolean found = false;
        while (m.find()) { found = true; total += Integer.parseInt(m.group(1)) * (m.group(2).equals("h") ? 60 : 1); }
        return found ? total : -1;
    }
    public static String percent(String s) {
        Matcher m = Pattern.compile("(\\d+)\\s*%").matcher(clean(s));
        return m.find() ? m.group(1) : null;
    }
    public static LocalDate[] previousWeek(LocalDate now) {
        LocalDate end = now.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusDays(1);
        return new LocalDate[] { end.minusDays(6), end };
    }
    public static void validateRange(LocalDate start, LocalDate end, LocalDate today) {
        if (start.isAfter(end)) throw new IllegalArgumentException("Start date must be on or before end date.");
        if (end.isAfter(today)) throw new IllegalArgumentException("Future dates cannot be collected.");
        if (start.isBefore(today.minusYears(5))) throw new IllegalArgumentException("Choose dates within the last five years.");
        if (java.time.temporal.ChronoUnit.DAYS.between(start, end) > 365) throw new IllegalArgumentException("Collect at most 366 days at a time.");
    }
    public static boolean matchesDay(String label, LocalDate day) {
        String expected = day.getMonth().getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH) + " " + day.getDayOfMonth();
        return clean(label).replaceAll("\\s+", " ").matches(Pattern.quote(expected.substring(0, 4)) + (day.getDayOfMonth() < 10 ? "0?" : "") + day.getDayOfMonth() + "(?:[^0-9].*)?");
    }
    public static final List<String> DAILY_FIELDS = Collections.unmodifiableList(Arrays.asList(
        "steps-count", "steps-km", "active-cals", "climbed-floors", "sleep-score",
        "sleep-heartrate", "resting-heartrate", "walking-heartrate", "spo2-min", "spo2-max", "wrist-temp"));
    public static final List<String> SESSION_FIELDS = Collections.unmodifiableList(Arrays.asList(
        "sleep-duration", "sleep-deep", "sleep-deep-minutes", "sleep-light", "sleep-light-minutes",
        "sleep-rem", "sleep-rem-minutes", "sleep-awake"));
    public static boolean unavailable(String text) {
        return clean(text).matches("(?i)(?:No data|[-–—]{1,2})(?:\\s*(?:bpm|%|°?C|℃|km|kcal|steps|floors|min))?");
    }
    public static List<String> absent(List<String> expected, Map<String,String> values) {
        List<String> out = new ArrayList<>(expected); out.removeAll(values.keySet()); return out;
    }
    public static List<String> unavailableFields(Map<String,String> values) {
        List<String> out = new ArrayList<>(); values.forEach((key,value) -> { if (value.equals("-")) out.add(key); }); return out;
    }
    public static final class Day {
        public final LocalDate date;
        public final Map<String,String> fields = new LinkedHashMap<>();
        public final List<String> errors = new ArrayList<>();
        public final Map<String,Session> sessions = new LinkedHashMap<>();
        public final Map<String,String> sleepOverview = new LinkedHashMap<>();
        public boolean sessionsRead;
        private Session current;
        public Day(LocalDate date) { this.date = date; }
        public void put(String key, String value) { if (value != null && !value.isEmpty()) fields.put(key, value); }
        public void observe(String key, String text, String value) { put(key, unavailable(text) ? "-" : value); }
        public void session(String label) {
            String text = clean(label);
            Matcher m = Pattern.compile("(?:Sleep|Nap|Session \\d+) \\((\\d{2}:\\d{2})[–-](\\d{2}:\\d{2})\\):(.+)").matcher(text);
            if (!m.find()) {
                current = null;
                String error = "Unrecognized sleep session: " + text;
                if (!errors.contains(error)) errors.add(error);
                return;
            }
            String key = m.group(1) + "-" + m.group(2);
            current = sessions.computeIfAbsent(key, k -> new Session(text, m.group(1), m.group(2)));
            if (text.startsWith("Nap ")) current.nap = true;
            int duration = minutes(m.group(3));
            if (duration >= 0) current.values.put("sleep-duration", String.valueOf(duration));
            else if (unavailable(m.group(3))) current.values.put("sleep-duration", "-");
        }
        public void sleepValue(String id, String text) {
            if (current == null) return;
            current.sourceValues.put(id, clean(text));
            if (id.equals("tv_nap_sleep_time_value")) { current.nap = true; return; }
            String key = id.equals("tv_deep_sleep_value") ? "sleep-deep" : id.equals("tv_light_sleep_value") ? "sleep-light"
                : id.equals("tv_rem_sleep_value") ? "sleep-rem" : id.equals("tv_wake_sleep_value") ? "sleep-awake" : null;
            if (key == null) return;
            if (unavailable(text)) {
                current.values.put(key, "-");
                if (!key.equals("sleep-awake")) current.values.put(key + "-minutes", "-");
                return;
            }
            int duration = minutes(text);
            if (duration >= 0) current.values.put(key.equals("sleep-awake") ? key : key + "-minutes", String.valueOf(duration));
            if (!key.equals("sleep-awake")) {
                String pct = percent(text); if (pct != null) current.values.put(key, pct);
            }
        }
        public List<String> missing() {
            List<String> out = absent(DAILY_FIELDS, fields);
            if (!sessionsRead || sessions.isEmpty()) out.add("sleep_sessions");
            int i = 0;
            for (Session session : sessions.values()) {
                for (String field : session.missing()) out.add("sleep_sessions[" + i + "]." + field);
                i++;
            }
            return out;
        }
    }
    public static final class Session {
        public final String label, start, end;
        public boolean nap;
        public final Map<String,String> values = new LinkedHashMap<>();
        public final Map<String,String> sourceValues = new LinkedHashMap<>();
        Session(String label, String start, String end) { this.label = label; this.start = start; this.end = end; }
        public List<String> missing() { return absent(nap ? Collections.singletonList("sleep-duration") : SESSION_FIELDS, values); }
    }
}
