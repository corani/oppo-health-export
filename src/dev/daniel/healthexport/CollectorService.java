package dev.daniel.healthexport;

import android.accessibilityservice.*;
import android.app.KeyguardManager;
import android.content.*;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.Button;
import java.io.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

public final class CollectorService extends AccessibilityService {
    static final String OPPO="com.heytap.health", PREFIX=OPPO+":id/";
    private static volatile CollectorService instance;
    private volatile boolean busy,cancelled;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Button overlay; private PowerManager.WakeLock wake;
    private Jobs.Job job;
    static boolean available(){return instance!=null;}
    static boolean running(){return instance!=null&&instance.busy;}
    static void cancel(){if(instance!=null)instance.cancelled=true;}
    static synchronized void start(Context context,String id,LocalDate start,LocalDate end)throws Exception{
        CollectorService service=instance;
        if(service==null)throw new IllegalStateException("Enable Health Export in Android accessibility settings first.");
        if(service.busy)throw new IllegalStateException("A collection is already running.");
        if(((KeyguardManager)context.getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked()||!((PowerManager)context.getSystemService(POWER_SERVICE)).isInteractive())throw new IllegalStateException("Unlock the phone before collecting.");
        HealthData.validateRange(start,end,LocalDate.now());
        service.job=new Jobs.Job(context,id,start,end);service.cancelled=false;service.busy=true;
        service.main.post(service::showOverlay);service.worker.submit(service::collect);
    }
    @Override protected void onServiceConnected(){super.onServiceConnected();instance=this;Jobs.recover(this);}
    @Override public void onAccessibilityEvent(AccessibilityEvent event){}
    @Override public void onInterrupt(){cancelled=true;}
    @Override public void onDestroy(){cancelled=true;instance=null;worker.shutdownNow();hideOverlay();super.onDestroy();}
    private void showOverlay(){
        try{
            overlay=new Button(this);overlay.setText("Collecting health stats · Tap to stop");overlay.setTextSize(12);overlay.setAllCaps(false);overlay.setOnClickListener(v->cancelled=true);
            WindowManager.LayoutParams p=new WindowManager.LayoutParams(-1,Math.round(42*getResources().getDisplayMetrics().density),WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,PixelFormat.TRANSLUCENT);p.gravity=Gravity.BOTTOM;
            ((WindowManager)getSystemService(WINDOW_SERVICE)).addView(overlay,p);
            wake=((PowerManager)getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"health-export:collect");wake.acquire(60*60*1000L);
        }catch(Exception e){android.util.Log.w("HealthExport","Overlay unavailable",e);}
    }
    private void hideOverlay(){if(overlay!=null){try{((WindowManager)getSystemService(WINDOW_SERVICE)).removeView(overlay);}catch(Exception ignored){}overlay=null;}if(wake!=null&&wake.isHeld())wake.release();}
    private void check()throws InterruptedException{if(cancelled||Thread.currentThread().isInterrupted())throw new InterruptedException("Collection stopped.");}
    private void pause(long ms)throws InterruptedException{for(long left=ms;left>0;left-=100){check();Thread.sleep(Math.min(left,100));}}
    private void collect(){
        try{
            for(String screen:new String[]{"Steps","Heart rate","SpO2","Sleep"}){
                job.progress("Opening "+screen);openScreen(screen);resetToday(screen);
                LocalDate current=LocalDate.now();
                while(current.isAfter(job.end)){previous(screen,current.minusDays(1));current=current.minusDays(1);}
                for(LocalDate date=job.end;!date.isBefore(job.start);date=date.minusDays(1)){
                    check();job.progress(date+" · "+screen);scrollTop();assertDate(screen,date);
                    HealthData.Day day=job.days.get(date);readScreen(screen,day);job.save();
                    if(date.isAfter(job.start))previous(screen,date.minusDays(1));
                }
            }
            boolean complete=job.days.values().stream().allMatch(d->d.missing().isEmpty()&&d.errors.isEmpty());
            job.finish(complete?"complete":"partial",complete?"Collection complete.":"Some fields could not be read. Review missing values before importing.");
        }catch(InterruptedException e){job.finish("cancelled","Collection stopped. Partial results retained.");}
        catch(Exception e){android.util.Log.e("HealthExport","Collection failed",e);job.finish("failed",e.getMessage()==null?e.toString():e.getMessage());}
        finally{busy=false;main.post(()->{hideOverlay();startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP));});}
    }
    private void openScreen(String screen)throws Exception{
        startActivity(new Intent().setClassName(OPPO,OPPO+".oobe.LaunchActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));pause(1100);
        Snapshot s=null;
        for(int i=0;i<12;i++){s=snapshot();if(s.byId("app_navigation_health")!=null)break;performGlobalAction(GLOBAL_ACTION_BACK);pause(550);}
        if(s==null||s.byId("app_navigation_health")==null)throw new IOException("Could not reach OPPO Health's dashboard.");
        click(s.byId("app_navigation_health"));pause(400);scrollTop();
        for(int i=0;i<6;i++){
            s=snapshot();Item title=s.items.stream().filter(n->n.id.equals("tv_title")&&n.text.equals(screen)&&n.bounds.centerY()>sHeight()*.15&&n.bounds.centerY()<sHeight()*.85).findFirst().orElse(null);
            if(title!=null){
                click(title);
                for(int attempt=0;attempt<30;attempt++){pause(200);if(snapshot().byId(dateId(screen))!=null){pause(500);return;}}
                throw new IOException("Timed out opening the "+screen+" screen.");
            }scroll(false,.28f);
        }throw new IOException("Could not find the "+screen+" card.");
    }
    private void resetToday(String screen)throws Exception{
        Snapshot s=snapshot();Item date=s.byId(screen.equals("Steps")?"step_date":"tv_date");if(date==null)throw new IOException("Date control missing on "+screen);
        if(HealthData.matchesDay(date.text,LocalDate.now())){pause(1200);return;}
        click(date);pause(400);s=snapshot();Item today=s.byId("save");
        if(today==null||!today.text.equals("Today"))throw new IOException("OPPO's date picker changed; cannot safely select today.");
        click(today);pause(500);assertDate(screen,LocalDate.now());pause(1200);
    }
    private String dateId(String screen){return screen.equals("Steps")?"step_date":"tv_date";}
    private void assertDate(String screen,LocalDate date)throws Exception{
        Item label=null;
        for(int i=0;i<25;i++){
            label=snapshot().byId(dateId(screen));
            if(label!=null&&HealthData.matchesDay(label.text,date))return;
            pause(200);
        }
        throw new IOException("Expected "+date+" on "+screen+", found "+(label==null?"no date":label.text));
    }
    private void previous(String screen,LocalDate date)throws Exception{
        Snapshot s=snapshot();Item previous=s.byId(screen.equals("Heart rate")?"iv_pre":"iv_last");if(previous==null)throw new IOException("Previous-day control missing.");
        click(previous);
        for(int i=0;i<20;i++){pause(150);Item d=snapshot().byId(dateId(screen));if(d!=null&&HealthData.matchesDay(d.text,date)){pause(1500);return;}}
        throw new IOException("Date did not change to "+date);
    }
    private void readScreen(String screen,HealthData.Day day)throws Exception{
        int max=screen.equals("Sleep")?20:6;boolean attemptedScore=false;
        for(int page=0;page<max;page++){
            assertDate(screen,day.date);Snapshot s=snapshot();
            if(screen.equals("Steps")){
                String steps=s.text("steps");
                if(steps.matches("[0-9,]+\\s+steps"))day.put("steps-count",HealthData.number(steps));
                for(int i=0;i<s.items.size()-1;i++){Item item=s.items.get(i);if(!item.id.equals("detail_item_main_msg"))continue;
                    String key=item.text.equals("Distance")?"steps-km":item.text.equals("Active calories")?"active-cals":item.text.equals("Climbed")?"climbed-floors":null;
                    if(key!=null)day.put(key,HealthData.number(s.nextText(i,"detail_item_sub_msg")));
                }
                if(day.fields.keySet().containsAll(Arrays.asList("steps-count","steps-km","active-cals","climbed-floors")))return;
            }else if(screen.equals("Heart rate")){
                for(int i=0;i<s.items.size()-1;i++){Item item=s.items.get(i);if(!item.id.equals("tv_title"))continue;
                    String key=item.text.equals("Resting")?"resting-heartrate":item.text.equals("Walking average")?"walking-heartrate":item.text.equals("Sleep benchmark")?"sleep-heartrate":null;
                    if(key!=null){String value=s.nextText(i,"tv_status");if(value.matches("\\d+\\s+bpm")&&Integer.parseInt(HealthData.number(value))>=20)day.put(key,HealthData.number(value));}
                }
                if(day.fields.keySet().containsAll(Arrays.asList("resting-heartrate","walking-heartrate","sleep-heartrate")))return;
            }else if(screen.equals("SpO2")){
                Matcher m=Pattern.compile("(\\d+)\\s*[-–]\\s*(\\d+)").matcher(s.text("tv_range_value"));
                if(m.find()){day.put("spo2-min",m.group(1));day.put("spo2-max",m.group(2));return;}
            }else{
                for(Item item:s.items){if(item.id.equals("tv_sleep_frg_time"))day.session(item.text);else day.sleepValue(item.id,item.text);}
                day.put("wrist-temp",HealthData.number(s.text("tvWristValue")));day.finishSleep();
                if(!day.fields.containsKey("sleep-score")){
                    Item title=s.items.stream().filter(n->n.id.equals("tv_sleep_time_desc")&&n.text.equals("Sleep score")).findFirst().orElse(null);
                    Item ranking=s.byId("tv_sleep_ranking");
                    if(title!=null&&ranking!=null&&title.bounds.bottom>s.height*.25&&ranking.bounds.bottom<s.height*.83){
                        attemptedScore=true;Bitmap shot=screenshot();Rect card=parentBounds(title.node,"rootView");
                        int left=(int)(s.width*.07),right=(int)(s.width*.46),top=Math.max(title.bounds.bottom,(int)(s.height*.25)),bottom=Math.min(card.bottom,(int)(s.height*.89));
                        if(bottom>top+100){Bitmap crop=Bitmap.createBitmap(shot,left,top,right-left,bottom-top);ScoreOcr.Read read=ScoreOcr.read(crop);
                            if(read!=null){day.put("sleep-score",String.valueOf(read.value));android.util.Log.i("HealthExport",day.date+" score "+read);}
                            else {try(FileOutputStream out=new FileOutputStream(new File(job.folder,day.date+"-score.png"))){crop.compress(Bitmap.CompressFormat.PNG,100,out);}}
                            crop.recycle();
                        }shot.recycle();
                    }
                }
                if(day.fields.keySet().containsAll(Arrays.asList("sleep-score","sleep-duration","sleep-deep","sleep-light","sleep-rem","sleep-start","sleep-awake","wrist-temp")))return;
            }
            if(s.items.stream().anyMatch(n->n.text.equals("No data"))){break;}
            String before=s.fingerprint();scroll(false,screen.equals("Sleep")?.16f:.28f);if(snapshot().fingerprint().equals(before))break;
        }
        if(screen.equals("Sleep")&&!day.fields.containsKey("sleep-score"))day.errors.add(attemptedScore?"Sleep score could not be recognized confidently.":"Sleep score card not found.");
    }
    private int sHeight(){return getResources().getDisplayMetrics().heightPixels;}
    private void scrollTop()throws Exception{
        for(int i=0;i<9;i++){Snapshot s=snapshot();String before=s.fingerprint();scroll(true,.42f);if(snapshot().fingerprint().equals(before))return;}
    }
    private void scroll(boolean up,float distance)throws Exception{Snapshot s=snapshot();float from=up?s.height*.40f:s.height*.82f,to=up?from+s.height*distance:from-s.height*distance;gesture(s.width*.52f,from,s.width*.52f,to,600);pause(300);}
    private void click(Item item)throws Exception{
        if(item==null)throw new IOException("Missing control");
        AccessibilityNodeInfo n=item.node;
        for(int i=0;i<5&&n!=null;i++,n=n.getParent())if(n.isClickable()&&n.isEnabled()&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK))return;
        Rect r=item.bounds;if(r.isEmpty())throw new IOException("Control is not visible: "+item.id);gesture(r.centerX(),r.centerY(),r.centerX(),r.centerY(),60);
    }
    private void gesture(float x1,float y1,float x2,float y2,long duration)throws Exception{
        check();CompletableFuture<Boolean> done=new CompletableFuture<>();main.post(()->{
            Path p=new Path();p.moveTo(x1,y1);p.lineTo(x2,y2);
            boolean ok=dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,duration)).build(),new GestureResultCallback(){public void onCompleted(GestureDescription g){done.complete(true);}public void onCancelled(GestureDescription g){done.complete(false);}},main);
            if(!ok)done.complete(false);
        });if(!done.get(5,TimeUnit.SECONDS))throw new IOException("Navigation gesture interrupted.");
    }
    private Snapshot snapshot()throws Exception{
        check();if(((KeyguardManager)getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked())throw new IOException("Phone locked. Unlock it and start again.");
        if(Build.VERSION.SDK_INT>=33)clearCache();
        AccessibilityNodeInfo root=getRootInActiveWindow();
        for(int i=0;root==null&&i<15;i++){pause(150);root=getRootInActiveWindow();}
        if(root==null||!OPPO.contentEquals(root.getPackageName()==null?"":root.getPackageName()))throw new IOException("OPPO Health is no longer in the foreground ("+(root==null?"no window":root.getPackageName())+"). Collection stopped.");
        return new Snapshot(root,getResources().getDisplayMetrics().widthPixels,getResources().getDisplayMetrics().heightPixels);
    }
    private Rect parentBounds(AccessibilityNodeInfo n,String id){while(n!=null){if((PREFIX+id).equals(n.getViewIdResourceName())){Rect r=new Rect();n.getBoundsInScreen(r);return r;}n=n.getParent();}return new Rect(0,0,getResources().getDisplayMetrics().widthPixels,sHeight());}
    private Bitmap screenshot()throws Exception{
        CompletableFuture<Bitmap> result=new CompletableFuture<>();main.post(()->takeScreenshot(Display.DEFAULT_DISPLAY,getMainExecutor(),new TakeScreenshotCallback(){
            public void onSuccess(ScreenshotResult r){try(HardwareBuffer b=r.getHardwareBuffer()){Bitmap hardware=Bitmap.wrapHardwareBuffer(b,r.getColorSpace());if(hardware==null)throw new IOException("Empty screenshot");Bitmap copy=hardware.copy(Bitmap.Config.ARGB_8888,false);hardware.recycle();result.complete(copy);}catch(Exception e){result.completeExceptionally(e);}}
            public void onFailure(int code){result.completeExceptionally(new IOException("Screenshot unavailable ("+code+")"));}
        }));return result.get(8,TimeUnit.SECONDS);
    }
    static final class Item {
        final String id,text;final Rect bounds=new Rect();final AccessibilityNodeInfo node;
        Item(AccessibilityNodeInfo n){node=n;String rid=n.getViewIdResourceName();id=rid==null?"":rid.replace(PREFIX,"");text=HealthData.clean(n.getText()==null?"":n.getText().toString());n.getBoundsInScreen(bounds);}
    }
    static final class Snapshot {
        final List<Item> items=new ArrayList<>();final int width,height;
        Snapshot(AccessibilityNodeInfo root,int w,int h){width=w;height=h;walk(root);}
        void walk(AccessibilityNodeInfo n){if(n==null||!n.isVisibleToUser())return;items.add(new Item(n));for(int i=0;i<n.getChildCount();i++)walk(n.getChild(i));}
        Item byId(String id){return items.stream().filter(n->n.id.equals(id)).findFirst().orElse(null);}
        String text(String id){Item n=byId(id);return n==null?"":n.text;}
        String nextText(int after,String id){for(int i=after+1;i<Math.min(items.size(),after+7);i++)if(items.get(i).id.equals(id))return items.get(i).text;return "";}
        String fingerprint(){StringBuilder s=new StringBuilder();for(Item n:items)if(!n.text.isEmpty())s.append(n.id).append(n.text).append(n.bounds.top);return s.toString();}
    }
}
