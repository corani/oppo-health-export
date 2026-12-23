import dev.daniel.healthexport.HealthData;
import java.time.LocalDate;

public class HealthDataTest {
    public static void main(String[] args) {
        var d = new HealthData.Day(LocalDate.of(2026,11,22));
        d.session("Session 1 (00:21–08:58):  8 h 35 min");
        d.sleepValue("tv_deep_sleep_value", "1 h 22 min | 16%");
        d.sleepValue("tv_light_sleep_value", "4 h 58 min | 57%");
        d.sleepValue("tv_rem_sleep_value", "2 h 15 min | 27%");
        d.sleepValue("tv_wake_sleep_value", "1 | 3 min");
        d.session("Session 2 (19:12–19:59): 48 min");
        d.sleepValue("tv_nap_sleep_time_value", "48 min");
        assert d.sessions.size() == 2;
        var main = d.sessions.get("00:21-08:58");
        assert main.values.get("sleep-duration").equals("515");
        assert main.values.get("sleep-deep").equals("16");
        assert main.values.get("sleep-deep-minutes").equals("82");
        assert main.values.get("sleep-awake").equals("3");
        assert main.start.equals("00:21") && main.end.equals("08:58");
        assert main.missing().isEmpty() : main.missing();
        var nap = d.sessions.get("19:12-19:59");
        assert nap.nap && nap.values.get("sleep-duration").equals("48");
        assert nap.missing().isEmpty();
        assert !d.fields.containsKey("sleep-duration") : "App must not select or combine sessions";
        var split = new HealthData.Day(LocalDate.of(2026,12,7));
        split.session("Session 1 (23:51–04:37): 4 h 43 min");
        split.sleepValue("tv_deep_sleep_value", "57 min | 21%");
        split.sleepValue("tv_light_sleep_value", "2 h 31 min | 52%");
        split.sleepValue("tv_rem_sleep_value", "1 h 15 min | 27%");
        split.sleepValue("tv_wake_sleep_value", "1 | 4 min");
        split.session("Session 2 (05:04–07:28): 2 h 16 min");
        split.sleepValue("tv_deep_sleep_value", "11 min | 9%");
        split.sleepValue("tv_light_sleep_value", "1 h 47 min | 77%");
        split.sleepValue("tv_rem_sleep_value", "18 min | 14%");
        split.sleepValue("tv_wake_sleep_value", "1 | 9 min");
        // Overlapping UI snapshots must update the identified card, not duplicate it.
        split.session("Session 1 (23:51–04:37): 4 h 43 min");
        split.sleepValue("tv_deep_sleep_value", "57 min | 21%");
        assert split.sessions.size() == 2;
        assert split.sessions.get("23:51-04:37").values.get("sleep-awake").equals("4");
        assert split.sessions.get("05:04-07:28").values.get("sleep-deep").equals("9");
        assert split.sessions.values().stream().allMatch(v -> v.missing().isEmpty());
        assert !split.fields.containsKey("sleep-awake") : "Gap interpretation belongs to the skill";
        assert split.missing().contains("sleep_sessions") : "Reading values does not prove every session was scanned";
        split.sessionsRead = true;
        assert !split.missing().contains("sleep_sessions");
        split.observe("walking-heartrate", "-- bpm", null);
        assert split.fields.get("walking-heartrate").equals("-");
        assert HealthData.unavailableFields(split.fields).contains("walking-heartrate");
        assert !split.missing().contains("walking-heartrate");
        split.observe("resting-heartrate", "", null);
        assert split.missing().contains("resting-heartrate") : "Unread is not source-unavailable";
        split.observe("wrist-temp", "0.0°C", HealthData.number("0.0°C"));
        assert split.fields.get("wrist-temp").equals("0.0");
        assert !HealthData.unavailableFields(split.fields).contains("wrist-temp");
        split.session("unexpected label");
        assert !split.errors.isEmpty();
        assert !HealthData.unavailable("") && !HealthData.unavailable("0 bpm") && !HealthData.unavailable("-0.2°C");
        assert HealthData.unavailable("-- bpm") && HealthData.unavailable("No data") && HealthData.unavailable("-");
        assert HealthData.minutes("2 | 6 min") == 6;
        assert HealthData.minutes("No data") == -1;
        assert HealthData.number("0 floors").equals("0");
        assert HealthData.number("−0.4°C") != null;
        assert HealthData.number("-0.4°C").equals("-0.4");
        assert HealthData.number("‪+0.4‬°C (Above baseline)").equals("+0.4");
        assert HealthData.matchesDay("Nov 29，Sun", LocalDate.of(2026,11,29));
        assert HealthData.matchesDay("Dec 07，Mon", LocalDate.of(2026,12,7));
        assert HealthData.matchesDay("Dec 7，Mon", LocalDate.of(2026,12,7));
        assert HealthData.matchesDay("Dec 01，Tue", LocalDate.of(2026,12,1));
        assert !HealthData.matchesDay("Dec 07，Mon", LocalDate.of(2026,12,6));
        assert !HealthData.matchesDay("Dec 17，Thu", LocalDate.of(2026,12,1));
        assert !HealthData.matchesDay("Nov 07，Sat", LocalDate.of(2026,12,7));
        assert !HealthData.matchesDay("Nov 29，Sun", LocalDate.of(2026,11,2));
        for (String date : new String[] {"2026-11-30", "2026-12-01", "2026-12-06"}) {
            var week = HealthData.previousWeek(LocalDate.parse(date));
            assert week[0].toString().equals("2026-11-23");
            assert week[1].toString().equals("2026-11-29");
        }
        var year = HealthData.previousWeek(LocalDate.of(2027,1,1));
        assert year[0].toString().equals("2026-12-21");
        assert year[1].toString().equals("2026-12-27");
        assert new HealthData.Day(LocalDate.now()).missing().size() == 12;
        System.out.println("Parser checks passed: all sessions, split nights, naps, unavailable versus unread, zero values, and date boundaries.");
    }
}
