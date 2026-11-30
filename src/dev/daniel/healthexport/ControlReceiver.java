package dev.daniel.healthexport;

import android.content.*;
import java.time.LocalDate;

public final class ControlReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        try {
            if ("dev.daniel.healthexport.CANCEL".equals(intent.getAction())) {
                CollectorService.cancel(); setResultCode(0); setResultData("Cancellation requested"); return;
            }
            if (!"dev.daniel.healthexport.COLLECT".equals(intent.getAction())) throw new IllegalArgumentException("Unknown action");
            String id = intent.getStringExtra("request_id");
            if (id == null) id = "adb-" + System.currentTimeMillis();
            CollectorService.start(context,id,LocalDate.parse(intent.getStringExtra("start")),LocalDate.parse(intent.getStringExtra("end")));
            setResultCode(0); setResultData(id);
        } catch (Exception e) { setResultCode(1); setResultData(e.getMessage() == null ? e.toString() : e.getMessage()); }
    }
}
