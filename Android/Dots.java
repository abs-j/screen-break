package local.screenbreak.fresh;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.animation.LinearInterpolator;
/** One dot per minute today. Pink dots are past yesterday's pace, faint ones are what is left of it. */
final class Dots extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density=getResources().getDisplayMetrics().density;
    private int today,pace;
    private float shown;
    private ValueAnimator fill;
    Dots(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void show(int today,int pace,long ms){
        this.today=today;this.pace=pace;
        if(fill!=null)fill.cancel();
        fill=ValueAnimator.ofFloat(0,today);
        fill.setInterpolator(new LinearInterpolator());
        fill.setDuration(ms);
        fill.addUpdateListener(a->{shown=(float)a.getAnimatedValue();invalidate();});
        fill.start();
    }
    protected void onDraw(Canvas canvas){
        int total=Math.max(today,pace);
        if(total==0||getWidth()==0||getHeight()==0)return;
        int columns=Gate.columns(total,getWidth(),getHeight(),46*density);
        float cell=getWidth()/(float)columns;
        for(int i=0;i<total;i++){
            float on=Math.max(0,Math.min(1,shown-i));
            boolean past=pace>0&&i>=pace;
            paint.setColor(past?Veil.PINK:Veil.LIGHT);
            paint.setAlpha(Math.round(36+219*on));
            canvas.drawCircle(cell*(i%columns+.5f),cell*(i/columns+.5f),cell*.4f,paint);
        }
    }
    protected void onDetachedFromWindow(){if(fill!=null)fill.cancel();super.onDetachedFromWindow();}
}
