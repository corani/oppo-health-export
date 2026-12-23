package dev.daniel.healthexport;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;

final class Jobs {
    static final String AUTHORITY = "dev.daniel.healthexport.results";
    static synchronized String latest(Context c) {
        try { return new String(Files.readAllBytes(new File(c.getFilesDir(), "latest").toPath()),StandardCharsets.UTF_8).trim(); }
        catch (IOException e) { return ""; }
    }
    static String validId(String id) {
        if (id == null || !id.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,79}")) throw new IllegalArgumentException("Invalid request ID.");
        return id;
    }
    static File dir(Context c, String id) { return new File(new File(c.getFilesDir(), "jobs"), validId(id)); }
    static synchronized void write(File file, String text) throws IOException {
        File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
        Files.write(tmp.toPath(), text.getBytes(StandardCharsets.UTF_8));
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
    static String read(Context c, String id, String name) {
        try { return new String(Files.readAllBytes(new File(dir(c,id), name).toPath()),StandardCharsets.UTF_8); }
        catch (Exception e) { return ""; }
    }
    static synchronized void recover(Context c) {
        String id = latest(c); if (id.isEmpty() || CollectorService.running()) return;
        try {
            JSONObject s = new JSONObject(read(c,id,"status.json"));
            if (s.optString("state").equals("running")) {
                s.put("state", "interrupted").put("message", "Collection was interrupted. Start a new collection.");
                write(new File(dir(c,id),"status.json"), s.toString(2));
            }
        } catch (Exception ignored) { }
    }
    static final class Job {
        final Context context; final String id; final LocalDate start, end;
        final SortedMap<LocalDate,HealthData.Day> days = new TreeMap<>();
        final File folder; final String began = Instant.now().toString();
        String state = "running", message = "Starting", appVersion = "";
        Job(Context c, String id, LocalDate start, LocalDate end) throws Exception {
            context = c.getApplicationContext(); this.id = validId(id); this.start=start; this.end=end;
            HealthData.validateRange(start,end,LocalDate.now());
            folder = dir(c,id);
            if (!folder.mkdirs()) throw new IllegalArgumentException("Request ID already exists. Use a new ID.");
            for (LocalDate date=start; !date.isAfter(end); date=date.plusDays(1)) days.put(date,new HealthData.Day(date));
            try { appVersion = c.getPackageManager().getPackageInfo("com.heytap.health",0).versionName; } catch (Exception ignored) { }
            save(); write(new File(c.getFilesDir(),"latest"), id);
        }
        synchronized void progress(String text) throws Exception { message=text; save(); }
        synchronized void save() throws Exception {
            JSONArray rows = new JSONArray(); int completed = 0;
            StringBuilder markdown = new StringBuilder();
            for (HealthData.Day day : days.values()) {
                List<String> missing = day.missing(); boolean complete = missing.isEmpty() && day.errors.isEmpty();
                if (complete) completed++;
                markdown.append("## ").append(day.date).append("\n\n");
                if (!complete) markdown.append("> [!warning] Incomplete collection. Missing: ").append(String.join(", ",missing))
                    .append(". Errors: ").append(String.join("; ",day.errors)).append("\n");
                List<String> unavailable = HealthData.unavailableFields(day.fields);
                if (!unavailable.isEmpty()) markdown.append("> Unavailable in OPPO Health: ").append(String.join(", ",unavailable)).append("\n");
                markdown.append("> [!info]- Stats\n");
                JSONObject values = exportValues(HealthData.DAILY_FIELDS, day.fields, markdown);
                markdown.append('\n');
                JSONArray sessions = new JSONArray();
                for (HealthData.Session session : day.sessions.values()) {
                    markdown.append("### ").append(session.label).append(session.nap ? " (nap)" : "").append("\n\n");
                    markdown.append(">sleep-start:: ").append(session.start).append("\n>sleep-end:: ").append(session.end).append('\n');
                    List<String> expected = new ArrayList<>(session.nap ? Collections.singletonList("sleep-duration") : HealthData.SESSION_FIELDS);
                    for (String field : session.values.keySet()) if (!expected.contains(field)) expected.add(field);
                    JSONObject stats = exportValues(expected, session.values, markdown);
                    markdown.append('\n');
                    sessions.put(new JSONObject().put("label",session.label).put("start",session.start).put("end",session.end)
                        .put("nap",session.nap).put("source_values",new JSONObject(session.sourceValues)).put("stats",stats).put("complete",session.missing().isEmpty())
                        .put("missing",new JSONArray(session.missing())).put("unavailable",new JSONArray(HealthData.unavailableFields(session.values))));
                }
                if (!day.sleepOverview.isEmpty()) {
                    markdown.append("### Sleep overview (source text; may include naps)\n\n");
                    for (Map.Entry<String,String> entry : day.sleepOverview.entrySet()) markdown.append("- ").append(entry.getKey().replace("tv_", "").replace('_', ' ')).append(": ").append(entry.getValue()).append('\n');
                    markdown.append('\n');
                }
                rows.put(new JSONObject().put("date",day.date.toString()).put("complete",complete).put("stats",values)
                    .put("sleep_sessions",sessions).put("sleep_sessions_read",day.sessionsRead).put("sleep_overview",new JSONObject(day.sleepOverview))
                    .put("unavailable",new JSONArray(unavailable)).put("missing",new JSONArray(missing)).put("errors",new JSONArray(day.errors)));
            }
            JSONObject data = new JSONObject().put("schema_version",2).put("request_id",id).put("state",state)
                .put("start",start.toString()).put("end",end.toString()).put("timezone",ZoneId.systemDefault().getId())
                .put("started_at",began).put("updated_at",Instant.now().toString()).put("oppo_health_version",appVersion)
                .put("sleep_policy","all sessions, including naps; interpretation left to consumer").put("heart_rate_source","Heart rate screen")
                .put("wrist_temperature_source","Sleep / Vital signs").put("days",rows);
            JSONObject status = new JSONObject().put("request_id",id).put("state",state).put("message",message)
                .put("complete_days",completed).put("total_days",days.size()).put("updated_at",Instant.now().toString());
            write(new File(folder,"result.json"),data.toString(2));
            write(new File(folder,"result.md"),markdown.toString());
            write(new File(folder,"status.json"),status.toString(2));
        }
        private JSONObject exportValues(List<String> expected, Map<String,String> fields, StringBuilder markdown) throws JSONException {
            JSONObject values = new JSONObject();
            for (String field : expected) {
                String value = fields.getOrDefault(field, "-");
                if (value.equals("-")) values.put(field, value);
                else if (field.equals("steps-km") || field.equals("wrist-temp")) values.put(field, Double.parseDouble(value));
                else values.put(field, Integer.parseInt(value));
                markdown.append('>').append(field).append(":: ").append(value.startsWith("+") ? value.substring(1) : value).append('\n');
            }
            return values;
        }
        synchronized void finish(String terminal, String text) {
            state=terminal; message=text;
            try { save(); } catch (Exception e) { android.util.Log.e("HealthExport","Cannot persist result",e); }
        }
    }
}
