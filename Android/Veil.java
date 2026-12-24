package local.screenbreak.fresh;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
/** The full screen shield: roast and wait, then a challenge somewhere on the screen. */
final class Veil extends FrameLayout {
    static final int MINT=0xff9be3cd,WHITE=0xfff0faf7,SOFT=0xffb0c9c6,DARK=0xff08131f;
    interface Choice {void stop();void proceed();}
    private static final Random random=new Random();
    private static int lastKind=-1;
    private static int[] lastSpot;
    private final Choice choice;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final LinearLayout page;
    private final TextView roast,count;
    private final Button go;
    private final boolean mayContinue;
    private LinearLayout panel;
    private long readyAt;
    private final float density=getResources().getDisplayMetrics().density;
    private int dp(int n){return Math.round(n*density);}

    Veil(Context c,String title,String detail,boolean mayContinue,int wait,String proceedLabel,Choice choice){
        super(c);
        this.choice=choice;this.mayContinue=mayContinue;
        setClickable(true);
        page=column();page.setGravity(Gravity.CENTER);
        page.setPadding(dp(28),dp(64),dp(28),dp(48));
        ScrollView scroll=new ScrollView(c);scroll.setFillViewport(true);
        scroll.addView(page,new ScrollView.LayoutParams(-1,-1));
        addView(scroll,new LayoutParams(-1,-1));
        text(page,title,28,WHITE);
        text(page,detail,15,SOFT);
        roast=text(page,"Reading your screen time…",21,MINT);
        roast.setPadding(0,dp(36),0,dp(28));
        roast.setMinLines(3);roast.setGravity(Gravity.CENTER);
        roast.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        count=text(page,"",42,WHITE);
        Button stop=button("Close app",true);
        stop.setOnClickListener(v->choice.stop());
        page.addView(stop,wide());
        go=button(proceedLabel,false);
        if(mayContinue){
            go.setOnClickListener(v->challenge(null));
            page.addView(go,wide());
            readyAt=SystemClock.elapsedRealtime()+wait*1000L;
            tick.run();
        }else count.setVisibility(GONE);
    }
    private final Runnable tick=new Runnable(){public void run(){
        long left=(readyAt-SystemClock.elapsedRealtime()+999)/1000;
        go.setEnabled(left<=0);go.setAlpha(left<=0?1:.4f);
        count.setText(left>0?String.valueOf(left):"");
        count.setContentDescription(left>0?left+" seconds until you can continue":"");
        if(left>0)h.postDelayed(this,200);
    }};
    void roast(String text){roast.setText(text);}
    protected void onSizeChanged(int w,int height,int ow,int oh){
        super.onSizeChanged(w,height,ow,oh);
        setBackground(backdrop(height));
        if(panel!=null&&ow>0)h.post(()->challenge("New layout, new spot."));
    }
    private Drawable backdrop(int height){
        GradientDrawable g=new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setGradientRadius(Math.max(1,height*.75f));
        g.setColors(new int[]{0xff194443,DARK});
        return g;
    }
    private LinearLayout column(){
        LinearLayout l=new LinearLayout(getContext());l.setOrientation(LinearLayout.VERTICAL);return l;
    }
    private TextView text(LinearLayout box,String s,int size,int color){
        TextView v=new TextView(getContext());v.setText(s);v.setTextSize(size);v.setTextColor(color);
        v.setGravity(Gravity.CENTER);v.setPadding(0,dp(4),0,dp(4));
        box.addView(v,new LinearLayout.LayoutParams(-1,-2));return v;
    }
    private GradientDrawable shape(int fill,int line){
        GradientDrawable g=new GradientDrawable();g.setCornerRadius(dp(14));g.setColor(fill);
        if(line!=0)g.setStroke(dp(1),line);
        return g;
    }
    private Button button(String s,boolean strong){
        Button b=new Button(getContext());b.setText(s);b.setAllCaps(false);b.setTextSize(16);
        b.setStateListAnimator(null);b.setMinHeight(dp(50));
        b.setTextColor(strong?DARK:MINT);
        b.setBackground(shape(strong?MINT:0x11ffffff,strong?0:0x669be3cd));
        return b;
    }
    private LinearLayout.LayoutParams wide(){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(12);return p;
    }
    /** Shows a fresh challenge, of a different kind and in a different place from the last one. */
    private void challenge(String note){
        h.removeCallbacksAndMessages(null);
        removeAllViews();
        Puzzle puzzle=Puzzle.next(random,lastKind);
        lastKind=puzzle.kind;
        TextView head=new TextView(getContext());
        head.setText(note==null?"Solve this to continue":note);
        head.setTextSize(17);head.setTextColor(note==null?WHITE:MINT);head.setGravity(Gravity.CENTER);
        head.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        LayoutParams top=new LayoutParams(-1,-2,Gravity.TOP);top.topMargin=dp(52);
        addView(head,top);
        Button stop=button("Close app",true);
        stop.setOnClickListener(v->choice.stop());
        LayoutParams bottom=new LayoutParams(-1,-2,Gravity.BOTTOM);
        bottom.setMargins(dp(28),0,dp(28),dp(40));
        addView(stop,bottom);
        panel=column();
        panel.setBackground(shape(0xff12302f,0x449be3cd));
        panel.setPadding(dp(14),dp(12),dp(14),dp(14));
        text(panel,puzzle.title,14,SOFT);
        text(panel,puzzle.prompt,puzzle.kind==Puzzle.MEMORY||puzzle.kind==Puzzle.ORDER?16:23,WHITE);
        TextView typed=text(panel,progress(puzzle),18,MINT);
        List<Button> tiles=new ArrayList<>();
        int cell=dp(puzzle.columns==3?58:46);
        LinearLayout row=null;
        for(int i=0;i<puzzle.tiles.length;i++){
            if(i%puzzle.columns==0){
                row=new LinearLayout(getContext());row.setGravity(Gravity.CENTER);
                panel.addView(row,new LinearLayout.LayoutParams(-1,-2));
            }
            String label=puzzle.tiles[i];
            Button b=button(puzzle.kind==Puzzle.MEMORY?"":label,false);
            b.setPadding(0,0,0,0);b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);
            if(puzzle.kind==Puzzle.MEMORY)b.setContentDescription("Tile "+label);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(cell,cell);
            p.setMargins(dp(2),dp(2),dp(2),dp(2));
            row.addView(b,p);tiles.add(b);
            b.setOnClickListener(v->{
                if(!puzzle.tap(label)){challenge("Not quite. New challenge, new spot.");return;}
                typed.setText(progress(puzzle));
                if(puzzle.kind==Puzzle.ORDER){b.setEnabled(false);b.setAlpha(.25f);}
                if(puzzle.kind==Puzzle.MEMORY)flash(b,160);
                if(puzzle.solved())choice.proceed();
            });
        }
        int width=Math.min(getWidth()-dp(24),(cell+dp(4))*puzzle.columns+dp(32));
        panel.measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
        int left=dp(12),above=dp(96),below=dp(104);
        int[] spot=Puzzle.spot(random,getWidth()-width-2*left,getHeight()-panel.getMeasuredHeight()-above-below,lastSpot);
        lastSpot=spot;
        LayoutParams place=new LayoutParams(width,-2,Gravity.TOP|Gravity.LEFT);
        place.leftMargin=left+spot[0];place.topMargin=above+spot[1];
        addView(panel,place);
        if(puzzle.kind==Puzzle.MEMORY){
            for(Button b:tiles)b.setEnabled(false);
            for(int i=0;i<puzzle.answer.length;i++){
                Button b=tiles.get(Integer.parseInt(puzzle.answer[i])-1);
                h.postDelayed(()->flash(b,420),700+i*620L);
            }
            h.postDelayed(()->{for(Button b:tiles)b.setEnabled(true);head.setText("Your turn");},700+puzzle.answer.length*620L);
        }
    }
    private void flash(Button b,long ms){
        b.setBackground(shape(MINT,0));
        h.postDelayed(()->b.setBackground(shape(0x11ffffff,0x669be3cd)),ms);
    }
    private static String progress(Puzzle p){
        StringBuilder s=new StringBuilder();
        boolean show=p.kind==Puzzle.MATH||p.kind==Puzzle.SERIES||p.kind==Puzzle.WORD;
        for(int i=0;i<p.answer.length;i++)s.append(i>0?" ":"").append(i>=p.at?"·":show?p.answer[i]:"●");
        return s.toString();
    }
    protected void onDetachedFromWindow(){h.removeCallbacksAndMessages(null);super.onDetachedFromWindow();}
}
