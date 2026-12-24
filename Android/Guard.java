package local.screenbreak.fresh;
import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
/** Watches which app is in front and puts the shield over the chosen ones. */
public class Guard extends Service {
    static boolean running;
    static final String[] keys={"window","opensCap","launchDelay"};
    static final String[] names={"Time per window","Windows per app each day","Launch delay"};
    static final String[] units={" min",", 0 for no limit"," sec"};
    static final int[] defaults={10,5,10},min={1,0,0},max={120,50,120};
    static int read(SharedPreferences p,int i){return Math.max(min[i],Math.min(max[i],p.getInt(keys[i],defaults[i])));}
    static int delay(SharedPreferences p,String app){return p.getInt("delay:"+app,read(p,2));}
    static Set<String> chosen(SharedPreferences p){return p.getStringSet("shielded",Collections.<String>emptySet());}
    static boolean ready(Context c){return Settings.canDrawOverlays(c)&&Usage.allowed(c);}
    static boolean locked(SharedPreferences p){
        LocalTime t=LocalTime.now();
        return p.getBoolean("lockout",false)&&Gate.within(t.getHour()*60+t.getMinute(),p.getInt("lockFrom",1320),p.getInt("lockTo",420));
    }
    static int used(SharedPreferences p,String app){
        return p.getLong("gateDay",-1)==LocalDate.now().toEpochDay()?p.getInt("used:"+app,0):0;
    }
    static void start(Context c){
        if(c.getSharedPreferences("local",0).getBoolean("shield",false)&&ready(c)){
            try{c.startForegroundService(new Intent(c,Guard.class));}
            catch(IllegalStateException | SecurityException unavailable){/* Restarted when ScreenBreak is next opened. */}
        }
    }
    final Handler h=new Handler(Looper.getMainLooper());
    SharedPreferences prefs;
    WindowManager wm;
    AudioManager audio;
    AudioFocusRequest focus;
    Veil veil;
    TextView banner;
    String front="",veiled="",using="",dismissed="";
    long ignoreBefore,seen;
    boolean preview;
    public IBinder onBind(Intent i){return null;}
    public void onCreate(){
        super.onCreate();
        prefs=getSharedPreferences("local",0);
        wm=getSystemService(WindowManager.class);
        audio=getSystemService(AudioManager.class);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setOnAudioFocusChangeListener(n->{},h).build();
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("shield","Be present shield",NotificationManager.IMPORTANCE_LOW));
        startForeground(10,new Notification.Builder(this,"shield").setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("Be present").setContentText("Shielding your chosen apps").setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this,2,new Intent(this,Present.class),PendingIntent.FLAG_IMMUTABLE)).build());
        running=true;
        // Pick up the app that is already open when the service starts.
        seen=System.currentTimeMillis()-3600000;
    }
    public int onStartCommand(Intent i,int flags,int id){
        if(i!=null&&"preview".equals(i.getAction())&&Settings.canDrawOverlays(this)){
            hide();preview=true;show(i.getStringExtra("app"),false,Gate.ASK);
        }
        h.removeCallbacks(loop);loop.run();
        return prefs.getBoolean("shield",false)?START_STICKY:START_NOT_STICKY;
    }
    final Runnable loop=new Runnable(){public void run(){
        boolean on=prefs.getBoolean("shield",false)&&ready(Guard.this);
        if(!on&&!preview){stopSelf();return;}
        boolean awake=getSystemService(PowerManager.class).isInteractive()&&!getSystemService(KeyguardManager.class).isKeyguardLocked();
        if(awake&&on)track();
        if(!preview)check(awake);
        else if(!awake)endPreview();
        h.postDelayed(this,awake?400:1500);
    }};
    /** Events can arrive late, so each pass rereads the last few seconds. */
    void track(){
        long now=System.currentTimeMillis();
        UsageEvents events=getSystemService(UsageStatsManager.class).queryEvents(Math.min(seen,now)-5000,now+1000);
        UsageEvents.Event e=new UsageEvents.Event();
        while(events!=null&&events.getNextEvent(e))
            if(e.getEventType()==Tally.RESUMED&&e.getTimeStamp()>ignoreBefore)front=e.getPackageName();
        seen=now;
    }
    void check(boolean awake){
        String app=front;
        boolean calling=audio.getMode()!=AudioManager.MODE_NORMAL;
        if(!awake||calling||Rest.covering||!chosen(prefs).contains(app)){
            hide();hideBanner();
            if(!chosen(prefs).contains(app))using="";
            return;
        }
        long now=System.currentTimeMillis(),until=prefs.getLong("until:"+app,0);
        int state=Gate.decide(now,until,read(prefs,0),used(prefs,app),read(prefs,1),locked(prefs));
        if(state==Gate.OPEN){
            hide();using=app;
            int left=Gate.secondsLeft(now,until);
            if(left<=Gate.WARN&&!dismissed.equals(app+until))warn(app,until,left);else hideBanner();
            return;
        }
        hideBanner();
        if(veil!=null&&veiled.equals(app+state))return;
        hide();
        show(app,app.equals(using),state);
    }
    WindowManager.LayoutParams layout(int w,int height){
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(w,height,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        p.setFitInsetsTypes(0);
        p.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        return p;
    }
    void show(String app,boolean timeUp,int state){
        int cap=read(prefs,1),used=used(prefs,app),minutes=read(prefs,0);
        String name=Usage.label(this,app);
        String title=state==Gate.LOCKED?"Locked for now":state==Gate.CAPPED?"That's all for today":timeUp?"Time's up":"Be present";
        String detail=state==Gate.LOCKED?name+" opens again at "+clock(prefs.getInt("lockTo",420))
            :state==Gate.CAPPED?name+": "+used+" of "+cap+" windows used"
            :timeUp?"Stop here, or take another "+minutes+" min of "+name+"?"+(cap>0?"\n"+(cap-used)+" of "+cap+" windows left today":"")
            :name+(cap>0?"  ·  "+(cap-used)+" of "+cap+" windows left today":"");
        if(preview)title="Preview";
        Veil next=new Veil(this,title,detail,state==Gate.ASK,delay(prefs,app),"Continue for "+minutes+" min",new Veil.Choice(){
            public void stop(){Guard.this.stop(app,timeUp);}
            public void proceed(){Guard.this.proceed(app,timeUp);}
        });
        WindowManager.LayoutParams p=layout(-1,-1);p.format=PixelFormat.OPAQUE;
        try{wm.addView(next,p);}catch(RuntimeException ex){return;}
        veil=next;veiled=app+state;
        audio.requestAudioFocus(focus);
        Roast.get(this,app,timeUp,used,prefs.getInt("stopStreak",0),(text,problem)->next.roast(text));
    }
    static String clock(int minutes){return String.format(Locale.ROOT,"%02d:%02d",minutes/60,minutes%60);}
    void score(boolean stopped,boolean timeUp){
        Gate g=new Gate(prefs.getInt("xp",0),prefs.getInt("stopStreak",0));
        if(stopped)g.stop(timeUp);else g.proceed(timeUp);
        prefs.edit().putInt("xp",g.xp).putInt("stopStreak",g.streak).apply();
    }
    void stop(String app,boolean timeUp){
        if(preview){endPreview();return;}
        score(true,timeUp);
        using="";
        long left=System.currentTimeMillis();
        // The shield is still visible here, which is what lets a service open the home screen.
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        h.postDelayed(()->{
            if(!front.equals(app))return;
            ignoreBefore=left;front="";hide();
            // If home never opened, the app is still there and the shield returns.
            h.postDelayed(()->{if(front.isEmpty())front=app;},1500);
        },900);
    }
    void proceed(String app,boolean timeUp){
        if(preview){Toast.makeText(this,"Solved. The app would open now.",Toast.LENGTH_SHORT).show();endPreview();return;}
        score(false,timeUp);
        long day=LocalDate.now().toEpochDay();
        SharedPreferences.Editor e=prefs.edit();
        if(prefs.getLong("gateDay",-1)!=day)
            for(String k:prefs.getAll().keySet())if(k.startsWith("used:"))e.remove(k);
        e.putLong("gateDay",day).putInt("used:"+app,used(prefs,app)+1)
            .putLong("until:"+app,System.currentTimeMillis()+read(prefs,0)*60000L).apply();
        using=app;hide();
    }
    void endPreview(){preview=false;hide();}
    void hide(){
        if(veil==null)return;
        wm.removeViewImmediate(veil);veil=null;veiled="";
        audio.abandonAudioFocusRequest(focus);
    }
    void warn(String app,long until,int left){
        if(banner==null){
            float d=getResources().getDisplayMetrics().density;
            banner=new TextView(this);
            banner.setTextColor(Veil.WHITE);banner.setTextSize(15);
            banner.setPadding(Math.round(20*d),Math.round(12*d),Math.round(20*d),Math.round(12*d));
            android.graphics.drawable.GradientDrawable g=new android.graphics.drawable.GradientDrawable();
            g.setColor(0xf0123b3a);g.setCornerRadius(24*d);g.setStroke(Math.round(d),0x669be3cd);
            banner.setBackground(g);
            banner.setOnClickListener(v->{dismissed=app+until;hideBanner();});
            WindowManager.LayoutParams p=layout(-2,-2);
            p.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
            p.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;p.y=Math.round(56*d);
            try{wm.addView(banner,p);}catch(RuntimeException ex){banner=null;return;}
        }
        banner.setText(left+"s left. Wrap it up.");
    }
    void hideBanner(){if(banner!=null){wm.removeViewImmediate(banner);banner=null;}}
    public void onDestroy(){
        h.removeCallbacksAndMessages(null);hide();hideBanner();running=false;super.onDestroy();
    }
}
