package dev.daniel.healthexport;

import android.graphics.*;
import java.util.*;

/** Small offline digit reader for OPPO's colored sleep-score gauge. Uncertain reads fail closed. */
final class ScoreOcr {
    static final int W=32,H=48;
    static final class Read {
        final int value; final double error, margin;
        Read(int value,double error,double margin){this.value=value;this.error=error;this.margin=margin;}
        public String toString(){return value+" (error="+error+", margin="+margin+")";}
    }
    private static final class Glyph { final int digit;final boolean[] pixels;Glyph(int d,boolean[] p){digit=d;pixels=p;} }
    private static List<Glyph> templates;
    private static boolean colored(int p) { int r=Color.red(p),g=Color.green(p),b=Color.blue(p);return Math.max(r,Math.max(g,b))>105 && Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))>45; }
    static Read read(Bitmap image) {
        int w=image.getWidth(),h=image.getHeight();boolean[] mask=new boolean[w*h];
        int[] pixels=new int[w*h];image.getPixels(pixels,0,w,0,0,w,h);
        for(int i=0;i<pixels.length;i++)mask[i]=colored(pixels[i]);
        boolean[] seen=new boolean[mask.length];int[] queue=new int[mask.length];List<Rect> boxes=new ArrayList<>();
        for(int index=0;index<mask.length;index++){
            if(!mask[index]||seen[index])continue;
            int head=0,tail=1;queue[0]=index;seen[index]=true;int left=index%w,right=left,top=index/w,bottom=top;
            while(head<tail){int p=queue[head++],x=p%w,y=p/w;left=Math.min(left,x);right=Math.max(right,x);top=Math.min(top,y);bottom=Math.max(bottom,y);
                for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){int xx=x+dx,yy=y+dy;if(xx<0||xx>=w||yy<0||yy>=h)continue;int j=yy*w+xx;if(mask[j]&&!seen[j]){seen[j]=true;queue[tail++]=j;}}
            }
            Rect b=new Rect(left,top,right+1,bottom+1);
            if(b.height()>=Math.max(12,w*.06)&&b.height()<w*.38&&b.width()>3&&b.width()<w*.30&&tail>25)boxes.add(b);
        }
        boxes.sort(Comparator.comparingInt(b->b.left));
        if(boxes.size()<1||boxes.size()>3)return null;
        int top=boxes.get(0).top,height=boxes.get(0).height();
        for(Rect b:boxes)if(Math.abs(b.top-top)>height*.2||Math.abs(b.height()-height)>height*.25)return null;
        ensureTemplates();int value=0;double worst=0,margin=1;
        for(Rect b:boxes){boolean[] normalized=normalize(mask,w,b);double[] scores=new double[10];Arrays.fill(scores,Double.MAX_VALUE);
            for(Glyph template:templates)scores[template.digit]=Math.min(scores[template.digit],distance(normalized,template.pixels));
            int best=0;for(int d=1;d<10;d++)if(scores[d]<scores[best])best=d;
            double second=Double.MAX_VALUE;for(int d=0;d<10;d++)if(d!=best)second=Math.min(second,scores[d]);
            worst=Math.max(worst,scores[best]);margin=Math.min(margin,second-scores[best]);value=value*10+best;
        }
        if(value>100||worst>.095||margin<.012)return null;
        return new Read(value,worst,margin);
    }
    private static boolean[] normalize(boolean[] mask,int width,Rect b){
        boolean[] out=new boolean[W*H];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int sx=b.left+Math.min(b.width()-1,(int)((x+.5)*b.width()/W)),sy=b.top+Math.min(b.height()-1,(int)((y+.5)*b.height()/H));out[y*W+x]=mask[sy*width+sx];
        }return out;
    }
    private static synchronized void ensureTemplates(){
        if(templates!=null)return;templates=new ArrayList<>();
        for(String family:new String[]{"sans-serif-light","sans-serif","sans-serif-thin","sans-serif-condensed-light"})for(int digit=0;digit<10;digit++){
            Bitmap b=Bitmap.createBitmap(180,180,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(b);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(Color.WHITE);paint.setTextSize(128);paint.setTypeface(Typeface.create(family,Typeface.NORMAL));canvas.drawText(String.valueOf(digit),20,140,paint);
            boolean[] mask=new boolean[180*180];Rect box=new Rect(180,180,0,0);
            for(int y=0;y<180;y++)for(int x=0;x<180;x++)if(Color.alpha(b.getPixel(x,y))>100){mask[y*180+x]=true;box.left=Math.min(box.left,x);box.top=Math.min(box.top,y);box.right=Math.max(box.right,x+1);box.bottom=Math.max(box.bottom,y+1);}
            templates.add(new Glyph(digit,normalize(mask,180,box)));b.recycle();
        }
    }
    private static double distance(boolean[] a,boolean[] b){return (directed(a,b)+directed(b,a))/2;}
    private static double directed(boolean[] a,boolean[] b){
        double sum=0;int count=0;
        for(int y=0;y<H;y++)for(int x=0;x<W;x++)if(a[y*W+x]){
            count++;int best=16;
            for(int dy=-4;dy<=4;dy++)for(int dx=-4;dx<=4;dx++){int xx=x+dx,yy=y+dy;if(xx>=0&&xx<W&&yy>=0&&yy<H&&b[yy*W+xx])best=Math.min(best,dx*dx+dy*dy);}
            sum+=Math.sqrt(best)/4;
        }return count==0?1:sum/count;
    }
}
