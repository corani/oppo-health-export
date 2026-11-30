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
        d.finishSleep();
        assert d.fields.get("sleep-duration").equals("515") : d.fields;
        assert d.fields.get("sleep-deep").equals("16");
        assert d.fields.get("sleep-awake").equals("3");
        assert d.fields.get("sleep-start").equals("00:21");
        assert HealthData.minutes("2 | 6 min") == 6;
        assert HealthData.minutes("No data") == -1;
        assert HealthData.number("0 floors").equals("0");
        assert HealthData.number("−0.4°C") != null;
        assert HealthData.number("-0.4°C").equals("-0.4");
        assert HealthData.number("‪+0.4‬°C (Above baseline)").equals("+0.4");
        assert HealthData.matchesDay("Nov 29，Sun", LocalDate.of(2026,11,29));
        assert !HealthData.matchesDay("Nov 29，Sun", LocalDate.of(2026,11,2));
        for (String date : new String[] {"2026-11-30", "2026-12-01", "2026-12-06"}) {
            var week = HealthData.previousWeek(LocalDate.parse(date));
            assert week[0].toString().equals("2026-11-23");
            assert week[1].toString().equals("2026-11-29");
        }
        var year = HealthData.previousWeek(LocalDate.of(2027,1,1));
        assert year[0].toString().equals("2026-12-21");
        assert year[1].toString().equals("2026-12-27");
        assert new HealthData.Day(LocalDate.now()).missing().size() == 17;
        System.out.println("Parser checks passed: main session, naps, awake minutes, zero values, and date boundaries.");
    }
}
