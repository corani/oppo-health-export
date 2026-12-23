package dev.daniel.healthexport;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.time.*;
import org.json.JSONObject;

public final class MainActivity extends Activity {
    private LocalDate start, end;
    private Button startButton, endButton, collect, stop;
    private TextView status, permission;
    private EditText result;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String lastResult = "", format = "result.md";
    private final Runnable refresh = new Runnable() { public void run() { update(); handler.postDelayed(this,1000); } };
    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LocalDate[] week = HealthData.previousWeek(LocalDate.now()); start=week[0]; end=week[1];
        if (state!=null) { start=LocalDate.parse(state.getString("start",start.toString())); end=LocalDate.parse(state.getString("end",end.toString())); }
        getWindow().setStatusBarColor(Color.rgb(15,28,28)); getWindow().setNavigationBarColor(Color.rgb(15,28,28));
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(Color.rgb(15,28,28));
        LinearLayout content = new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL); content.setPadding(dp(22),dp(18),dp(22),dp(28)); scroll.addView(content);
        content.setOnApplyWindowInsetsListener((v,insets)-> { android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()); content.setPadding(dp(22),dp(18)+i.top,dp(22),dp(28)+i.bottom); return insets; });
        TextView eyebrow=label("OPPO HEALTH",12); eyebrow.setTextColor(Color.rgb(133,224,205)); content.addView(eyebrow);
        TextView title=label("Health Export",30); title.setTypeface(null,Typeface.BOLD); content.addView(title);
        content.addView(label("Your daily stats, ready for your notes.",16));
        content.addView(label("Date range",18));
        LinearLayout dates=new LinearLayout(this); dates.setOrientation(LinearLayout.HORIZONTAL); content.addView(dates);
        startButton=button("",v->pick(true)); endButton=button("",v->pick(false)); dates.addView(startButton,new LinearLayout.LayoutParams(0,dp(72),1)); dates.addView(endButton,new LinearLayout.LayoutParams(0,dp(72),1)); dateLabels();
        content.addView(button("Previous Monday - Sunday",v->{ LocalDate[] w=HealthData.previousWeek(LocalDate.now()); start=w[0]; end=w[1]; dateLabels(); }));
        permission=label("",14); content.addView(permission);
        content.addView(button("Enable accessibility access",v->{ Intent i=new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS); startActivity(i); }));
        content.addView(label("Keep the phone unlocked while collecting. OPPO Health will open and navigate the selected dates. All sleep sessions, including naps, are kept. Data stays on this phone.",14));
        LinearLayout actions=new LinearLayout(this); content.addView(actions);
        collect=button("Collect",v->begin()); collect.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(133,224,205))); collect.setTextColor(Color.rgb(15,28,28));
        stop=button("Stop",v->CollectorService.cancel()); actions.addView(collect,new LinearLayout.LayoutParams(0,dp(56),1)); actions.addView(stop,new LinearLayout.LayoutParams(0,dp(56),1));
        status=label("Ready",15); content.addView(status);
        LinearLayout outputActions=new LinearLayout(this); content.addView(outputActions);
        outputActions.addView(button("Markdown",v->{format="result.md";lastResult="";update();}),new LinearLayout.LayoutParams(0,dp(52),1));
        outputActions.addView(button("JSON",v->{format="result.json";lastResult="";update();}),new LinearLayout.LayoutParams(0,dp(52),1));
        outputActions.addView(button("Copy",v->{ ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Health stats",result.getText())); Toast.makeText(this,"Copied",Toast.LENGTH_SHORT).show(); }),new LinearLayout.LayoutParams(0,dp(52),1));
        result=new EditText(this); result.setTypeface(Typeface.MONOSPACE); result.setTextSize(12); result.setGravity(Gravity.TOP); result.setTextIsSelectable(true); result.setShowSoftInputOnFocus(false); result.setMinLines(10); result.setHint("Collected stats appear here."); content.addView(result,new LinearLayout.LayoutParams(-1,-2));
        content.addView(label("All three heart rates come from Heart rate. Wrist temperature comes from Sleep / Vital signs. Missing data is reported explicitly.",12));
        setContentView(scroll); Jobs.recover(this);
    }
    private TextView label(String text,int size) { TextView t=new TextView(this); t.setText(text);t.setTextColor(Color.rgb(228,237,235));t.setTextSize(size);t.setPadding(0,dp(9),0,dp(9));return t; }
    private Button button(String text,View.OnClickListener listener) { Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(14);b.setOnClickListener(listener);return b; }
    private void dateLabels() {startButton.setText("From\n"+start);endButton.setText("Through\n"+end);}
    private void pick(boolean first) {
        LocalDate value=first?start:end;
        DatePickerDialog dialog=new DatePickerDialog(this,(view,y,m,d)->{ if(first)start=LocalDate.of(y,m+1,d);else end=LocalDate.of(y,m+1,d);dateLabels(); },value.getYear(),value.getMonthValue()-1,value.getDayOfMonth());
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());dialog.show();
    }
    private void begin() {
        try { CollectorService.start(this,"manual-"+System.currentTimeMillis(),start,end); update(); }
        catch(Exception e) { new AlertDialog.Builder(this).setTitle("Cannot start collection").setMessage(e.getMessage()).setPositiveButton("OK",null).show(); }
    }
    private void update() {
        boolean active=CollectorService.running();collect.setEnabled(!active);stop.setEnabled(active);startButton.setEnabled(!active);endButton.setEnabled(!active);
        permission.setText(CollectorService.available()?"Accessibility connected":"Enable Health Export in Android's accessibility settings.");
        String id=Jobs.latest(this); if(id.isEmpty())return;
        try { JSONObject s=new JSONObject(Jobs.read(this,id,"status.json"));status.setText(s.optString("state")+" · "+s.optInt("complete_days")+"/"+s.optInt("total_days")+" days complete\n"+s.optString("message")); } catch(Exception ignored) { }
        String data=Jobs.read(this,id,format);if(!data.equals(lastResult)){result.setText(data);lastResult=data;}
    }
    @Override protected void onResume(){super.onResume();handler.post(refresh);}
    @Override protected void onPause(){handler.removeCallbacks(refresh);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle b){b.putString("start",start.toString());b.putString("end",end.toString());super.onSaveInstanceState(b);}
}
