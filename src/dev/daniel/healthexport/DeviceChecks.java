package dev.daniel.healthexport;

import android.app.Instrumentation;
import android.graphics.*;
import android.os.Bundle;

/** Run with am instrument; uses Android's actual font rasterizer and a real OPPO gauge crop. */
public final class DeviceChecks extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle out=new Bundle();
        try {
            android.app.Activity activity=startActivitySync(new android.content.Intent(getTargetContext(),MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            waitForIdleSync();
            if(activity==null)throw new AssertionError("Main screen did not launch");
            Bitmap fixture=BitmapFactory.decodeStream(getTargetContext().getAssets().open("score-69.png"));
            ScoreOcr.Read read=ScoreOcr.read(fixture);fixture.recycle();
            if(read==null||read.value!=69)throw new AssertionError("Real score-69 fixture: "+read);
            Bitmap blank=Bitmap.createBitmap(562,803,Bitmap.Config.ARGB_8888);
            if(ScoreOcr.read(blank)!=null)throw new AssertionError("Empty image must fail closed");blank.recycle();
            out.putString("stream","PASS: main screen launched; real gauge score "+read+"; empty-image rejection.\n");finish(-1,out);
        }catch(Throwable e){out.putString("stream","FAIL: "+e+"\n");finish(1,out);}
    }
}
