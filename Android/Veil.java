package local.screenbreak.fresh;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
/** The full screen shield: a dot for every minute, a roast and a wait, then a challenge. */
final class Veil extends FrameLayout {
    static final int INDIGO=0xff2b2a6b,LIGHT=0xffe8e6ff,SOFT=0xffbdbaea,PINK=0xfff0508a;
    private static final int TILE=0xff3f3e8c;
    interface Choice {void stop();void proceed();}
    private static final Random random=new Random();
    private static int lastKind=-1;
    private final Choice choice;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final String app,proceedLabel;
    private final TextView headline,caption,roast,note,go;
    private final Dots dots;
    private final long readyAt;
    private final float density=getResources().getDisplayMetrics().density;
    private int dp(int n){return Math.round(n*density);}

    Veil(Context c,String app,String status,boolean mayContinue,int wait,String proceedLabel,Choice choice){
        super(c);
        this.choice=choice;this.app=app;this.proceedLabel=proceedLabel;
        readyAt=SystemClock.elapsedRealtime()+(mayContinue?wait*1000L:4000);
        setClickable(true);setBackgroundColor(INDIGO);
        LinearLayout page=column();
        page.setPadding(dp(26),dp(60),dp(26),dp(36));
        ScrollView scroll=new ScrollView(c);scroll.setFillViewport(true);
        scroll.addView(page,new ScrollView.LayoutParams(-1,-2));
        addView(scroll,new LayoutParams(-1,-1));
        text(page,status,14,SOFT,false);
        headline=text(page,"Counting your minutes…",28,LIGHT,true);
        headline.setPadding(0,dp(6),0,dp(18));
        dots=new Dots(c);
        LinearLayout.LayoutParams area=new LinearLayout.LayoutParams(-1,0,1);
        dots.setMinimumHeight(dp(140));page.addView(dots,area);
        caption=text(page," ",13,SOFT,false);
        caption.setPadding(0,dp(10),0,dp(16));
        roast=text(page,"Reading your screen time…",19,LIGHT,true);
        roast.setMinLines(4);
        roast.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        note=text(page,"",12,SOFT,false);note.setVisibility(GONE);
        page.addView(close(),wide(dp(54),dp(14)));
        go=text(page,"",16,LIGHT,false);
        go.setGravity(Gravity.CENTER);go.setLayoutParams(wide(dp(52),dp(4)));
        if(mayContinue){
            go.setOnClickListener(v->{if(SystemClock.elapsedRealtime()>=readyAt)challenge(null);});
            tick.run();
        }else go.setVisibility(GONE);
    }
    private final Runnable tick=new Runnable(){public void run(){
        long left=(readyAt-SystemClock.elapsedRealtime()+999)/1000;
        go.setText(left>0?"Continue in "+left:proceedLabel);
        go.setEnabled(left<=0);go.setTextColor(left>0?SOFT:LIGHT);
        if(left>0)h.postDelayed(this,200);
    }};
    void facts(Facts f){
        int now=f.today,pace=f.yesterdayByNow;
        headline.setText((now==0?"Under a minute":Facts.many(now,"minute"))+" of "+app+" today");
        caption.setText(pace==0?(now==0?"None by this time yesterday either":"None by this time yesterday")
            :now>pace?"Pink is past yesterday's "+pace+" by now"
            :now==pace?"Level with this time yesterday":"Faint dots are yesterday's "+pace+" by now");
        // The dots finish filling shortly before Continue unlocks.
        dots.show(now,pace,Math.max(700,Math.round((readyAt-SystemClock.elapsedRealtime())*.8)));
    }
    void roast(String text,String problem){
        roast.setText(text);
        note.setText("Backup line. "+problem);
        note.setVisibility(problem.isEmpty()?GONE:VISIBLE);
    }
    private LinearLayout column(){
        LinearLayout l=new LinearLayout(getContext());l.setOrientation(LinearLayout.VERTICAL);return l;
    }
    private TextView text(LinearLayout box,String s,int size,int color,boolean bold){
        TextView v=new TextView(getContext());v.setText(s);v.setTextSize(size);v.setTextColor(color);
        if(bold)v.setTypeface(Typeface.create(Typeface.SANS_SERIF,size>=24?700:500,false));
        box.addView(v,new LinearLayout.LayoutParams(-1,-2));return v;
    }
    private GradientDrawable shape(int fill){
        GradientDrawable g=new GradientDrawable();g.setCornerRadius(dp(14));g.setColor(fill);return g;
    }
    private Button button(String s,int fill,int color){
        Button b=new Button(getContext());b.setText(s);b.setAllCaps(false);b.setTextSize(17);
        b.setStateListAnimator(null);b.setTextColor(color);
        b.setTypeface(Typeface.create(Typeface.SANS_SERIF,700,false));
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x55f0508a),shape(fill),null));
        return b;
    }
    private Button close(){
        Button b=button("Close "+app,LIGHT,INDIGO);b.setSingleLine();b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setOnClickListener(v->choice.stop());return b;
    }
    private LinearLayout.LayoutParams wide(int height,int top){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height);p.topMargin=top;return p;
    }
    /** Shows a fresh challenge of a different kind from the last one, always in the same place. */
    private void challenge(String note){
        h.removeCallbacksAndMessages(null);
        removeAllViews();
        Puzzle puzzle=Puzzle.next(random,lastKind);
        lastKind=puzzle.kind;
        LinearLayout page=column();page.setPadding(dp(26),dp(60),dp(26),dp(36));
        ScrollView scroll=new ScrollView(getContext());scroll.setFillViewport(true);
        scroll.addView(page,new ScrollView.LayoutParams(-1,-2));
        addView(scroll,new LayoutParams(-1,-1));
        TextView head=text(page,note==null?"Solve this to continue":note,14,SOFT,false);
        head.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        text(page,puzzle.title,28,LIGHT,true).setPadding(0,dp(6),0,0);
        LinearLayout middle=column();middle.setGravity(Gravity.CENTER);
        page.addView(middle,new LinearLayout.LayoutParams(-1,0,1));
        TextView prompt=text(middle,puzzle.prompt,puzzle.kind==Puzzle.MEMORY||puzzle.kind==Puzzle.ORDER?17:30,LIGHT,true);
        prompt.setGravity(Gravity.CENTER);
        TextView typed=text(middle,progress(puzzle),22,LIGHT,true);
        typed.setGravity(Gravity.CENTER);typed.setPadding(0,dp(8),0,dp(16));
        List<Button> tiles=new ArrayList<>();
        int gap=dp(4),room=getWidth()-dp(52);
        int cell=Math.min(dp(puzzle.columns==3?84:62),room/puzzle.columns-2*gap);
        LinearLayout row=null;
        for(int i=0;i<puzzle.tiles.length;i++){
            if(i%puzzle.columns==0){
                row=new LinearLayout(getContext());row.setGravity(Gravity.CENTER);
                middle.addView(row,new LinearLayout.LayoutParams(-1,-2));
            }
            String label=puzzle.tiles[i];
            Button b=button(puzzle.kind==Puzzle.MEMORY?"":label,TILE,LIGHT);
            b.setTextSize(20);b.setPadding(0,0,0,0);b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);
            if(puzzle.kind==Puzzle.MEMORY)b.setContentDescription("Tile "+label);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(cell,cell);
            p.setMargins(gap,gap,gap,gap);
            row.addView(b,p);tiles.add(b);
            b.setOnClickListener(v->{
                if(!puzzle.tap(label)){challenge("Not quite. Here's a new one.");return;}
                typed.setText(progress(puzzle));
                if(puzzle.kind==Puzzle.ORDER){b.setEnabled(false);b.setAlpha(.25f);}
                if(puzzle.kind==Puzzle.MEMORY)flash(b,160);
                if(puzzle.solved())choice.proceed();
            });
        }
        page.addView(close(),wide(dp(54),dp(14)));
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
        b.setBackground(shape(PINK));
        h.postDelayed(()->b.setBackground(shape(TILE)),ms);
    }
    private static String progress(Puzzle p){
        StringBuilder s=new StringBuilder();
        boolean show=p.kind==Puzzle.MATH||p.kind==Puzzle.SERIES||p.kind==Puzzle.WORD;
        for(int i=0;i<p.answer.length;i++)s.append(i>0?" ":"").append(i>=p.at?"○":show?p.answer[i]:"●");
        return s.toString();
    }
    protected void onDetachedFromWindow(){h.removeCallbacksAndMessages(null);super.onDetachedFromWindow();}
}
