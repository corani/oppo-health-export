package dev.daniel.healthexport;

import java.time.LocalDate;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.regex.*;

/** Parsing is independent of Android so date, unit and nap handling can be tested. */
public final class HealthData {
    public static final List<String> FIELDS = Collections.unmodifiableList(Arrays.asList(
        "steps-count", "steps-km", "active-cals", "climbed-floors", "sleep-score",
        "sleep-duration", "sleep-deep", "sleep-light", "sleep-rem", "sleep-start",
        "sleep-awake", "sleep-heartrate", "resting-heartrate", "walking-heartrate",
        "spo2-min", "spo2-max", "wrist-temp"));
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
        return clean(label).replaceAll("\\s+", " ").matches(Pattern.quote(expected) + "(?:[^0-9].*)?");
    }
    public static final class Day {
        public final LocalDate date;
        public final Map<String,String> fields = new LinkedHashMap<>();
        public final List<String> errors = new ArrayList<>();
        private final Map<String,Session> sessions = new LinkedHashMap<>();
        private Session current;
        public Day(LocalDate date) { this.date = date; }
        public void put(String key, String value) { if (value != null && !value.isEmpty()) fields.put(key, value); }
        public void session(String label) {
            String text = clean(label);
            Matcher m = Pattern.compile("(?:Sleep|Session \\d+) \\((\\d{2}:\\d{2})[–-](\\d{2}:\\d{2})\\):(.+)").matcher(text);
            if (!m.find()) { current = null; return; }
            String key = m.group(1) + "-" + m.group(2);
            current = sessions.computeIfAbsent(key, k -> new Session(m.group(1), minutes(m.group(3))));
        }
        public void sleepValue(String id, String text) {
            if (current == null) return;
            if (id.equals("tv_nap_sleep_time_value")) current.nap = true;
            if (id.equals("tv_deep_sleep_value")) current.values.put("sleep-deep", percent(text));
            if (id.equals("tv_light_sleep_value")) current.values.put("sleep-light", percent(text));
            if (id.equals("tv_rem_sleep_value")) current.values.put("sleep-rem", percent(text));
            if (id.equals("tv_wake_sleep_value")) {
                int n = minutes(text); if (n >= 0) current.values.put("sleep-awake", String.valueOf(n));
            }
        }
        public void finishSleep() {
            Session main = sessions.values().stream().filter(s -> !s.nap && s.duration >= 0 && s.values.get("sleep-deep") != null)
                .max(Comparator.comparingInt(s -> s.duration)).orElse(null);
            if (main != null) {
                put("sleep-duration", String.valueOf(main.duration)); put("sleep-start", main.start);
                main.values.forEach(this::put);
            }
        }
        public List<String> missing() { List<String> out = new ArrayList<>(FIELDS); out.removeAll(fields.keySet()); return out; }
    }
    private static final class Session {
        final String start; final int duration; boolean nap;
        final Map<String,String> values = new LinkedHashMap<>();
        Session(String start, int duration) { this.start = start; this.duration = duration; }
    }
}
