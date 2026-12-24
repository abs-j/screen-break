package local.screenbreak.fresh;
import android.app.*;
import android.content.*;
import android.os.*;
import android.hardware.camera2.*;
import android.media.*;
import android.graphics.*;
import android.view.*;
import android.provider.Settings;
import java.util.*;
public class Rest extends Service {
    static boolean running,covering;
    static long pausedUntil;
    long lastInput,screenOffAt,checked;
    boolean video,presenting,deviceBusy;
    void sense(AudioManager a){
        video=false;
        if(prefs.getBoolean("video",true)){
            try{
                for(AudioPlaybackConfiguration player:a.getActivePlaybackConfigurations()){
                    if(player.getAudioAttributes().getContentType()==AudioAttributes.CONTENT_TYPE_MOVIE){
                        video=true;break;
                    }
                }
            }catch(SecurityException ignored){}
        }
        presenting=false;
        if(prefs.getBoolean("full",false)){
            WindowInsets insets=sensor.getRootWindowInsets();
            android.hardware.display.DisplayManager displays=getSystemService(android.hardware.display.DisplayManager.class);
            presenting=(insets!=null&&!insets.isVisible(WindowInsets.Type.statusBars()))
                || displays.getDisplays(android.hardware.display.DisplayManager.DISPLAY_CATEGORY_PRESENTATION).length>0;
        }
    }
    static String status="Timer off";
    final Cycle c=new Cycle();
    Cycle demo;
    long demoUntil;
    boolean enabled;
    void endTest(){
        demo=null;
        if(!enabled)stopSelf();
        render();
    }
    final Handler h=new Handler(Looper.getMainLooper());
    final Set<String> cameras=new HashSet<>();
    final CameraManager.AvailabilityCallback camera=new CameraManager.AvailabilityCallback(){
        public void onCameraAvailable(String id){cameras.remove(id);}
        public void onCameraUnavailable(String id){cameras.add(id);}
    };
    WindowManager wm;
    View sensor;
    Face face;
    SharedPreferences prefs;
    long last,touch;
    boolean off=true,blocked;
    int lead,idleMs,holdMs;
    final SharedPreferences.OnSharedPreferenceChangeListener changed=(prefs,key)->loadTiming();
    void loadTiming(){
        lead=Math.min(5,Timing.read(prefs,1));
        idleMs=Timing.read(prefs,8)*1000;
        holdMs=Timing.read(prefs,7)*1000;
        c.configure(Timing.read(prefs,0),new int[]{Timing.read(prefs,2),Timing.read(prefs,3),Timing.read(prefs,4)},Timing.read(prefs,5),Timing.read(prefs,6));
    }
    float density;
    public IBinder onBind(Intent i){return null;}
    int dp(int n){return Math.round(n*density);}
    WindowManager.LayoutParams layout(int w,int height,int flags){
        return new WindowManager.LayoutParams(w,height,2038,flags|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
    }
    public void onCreate(){
        super.onCreate();
        String id="timer";
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(id,"Active timer",NotificationManager.IMPORTANCE_LOW));
        startForeground(9,new Notification.Builder(this,id).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("ScreenBreak").setContentText("Active screen timer enabled").setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this,1,new Intent(this,Home.class),PendingIntent.FLAG_IMMUTABLE)).build());
        prefs=getSharedPreferences("local",0);
        c.recorded=done->History.record(prefs,done);
        loadTiming();
        prefs.registerOnSharedPreferenceChangeListener(changed);
        wm=getSystemService(WindowManager.class);
        density=getResources().getDisplayMetrics().density;
        sensor=new View(this){public boolean onTouchEvent(MotionEvent e){
            if(e.getActionMasked()==MotionEvent.ACTION_OUTSIDE)lastInput=touch=SystemClock.elapsedRealtime();
            return false;
        }};
        WindowManager.LayoutParams p=layout(1,1,WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        p.gravity=Gravity.TOP|Gravity.START;
        try{wm.addView(sensor,p);}catch(RuntimeException ex){stopSelf();return;}
        getSystemService(CameraManager.class).registerAvailabilityCallback(camera,h);
        last=touch=SystemClock.elapsedRealtime();
    }
    public int onStartCommand(Intent i,int flags,int id){
        boolean testing=i!=null && "test".equals(i.getAction());
        if(!testing){running=enabled=true;demo=null;}
        if(i!=null && "resetSession".equals(i.getAction())){
            c.restartSession();
            touch=last=SystemClock.elapsedRealtime();
            android.widget.Toast.makeText(this,"Session reset. Next break and statistics unchanged.",android.widget.Toast.LENGTH_SHORT).show();
        }
        if(i!=null && "pause".equals(i.getAction())){
            pausedUntil=SystemClock.elapsedRealtime()+60000L*i.getIntExtra("minutes",0);
        }
        h.removeCallbacks(loop);
        loop.run();
        if(testing){
            if(off || deviceBusy || (enabled && (c.resting || c.warning(lead)))){
                android.widget.Toast.makeText(this,deviceBusy?"Wait until the call or presentation ends":"A break is already active or due",android.widget.Toast.LENGTH_SHORT).show();
                if(!enabled)stopSelf();
            }else{
                demo=c.preview(lead);
                demoUntil=SystemClock.elapsedRealtime()+Math.min(lead,10)*1000L;
                render();
            }
        }
        if(i!=null && "now".equals(i.getAction()) && !blocked && !off && !c.resting){c.start();tone();render();}
        return enabled?START_STICKY:START_NOT_STICKY;
    }
    final Runnable loop=new Runnable(){public void run(){
        if(!Settings.canDrawOverlays(Rest.this)){stopSelf();return;}
        long now=SystemClock.elapsedRealtime();
        boolean sleep=!getSystemService(PowerManager.class).isInteractive() || getSystemService(KeyguardManager.class).isKeyguardLocked();
        if(!off && sleep)screenOffAt=now;
        if(off && !sleep){
            if(now>=pausedUntil&&screenOffAt>0&&prefs.getBoolean("reset",true))c.away((now-screenOffAt)/1000.0);
            touch=now;
        }
        off=sleep;
        AudioManager a=getSystemService(AudioManager.class);
        blocked=a.getMode()!=AudioManager.MODE_NORMAL || !cameras.isEmpty();
        try{blocked|=!a.getActiveRecordingConfigurations().isEmpty();}catch(SecurityException ignored){}
        if(now>=checked){sense(a);checked=now+1000;}
        deviceBusy=blocked||presenting;
        blocked=deviceBusy||now<pausedUntil;
        if(!off&&(video||blocked||c.resting))touch=now;
        if(!off&&now-touch>=idleMs&&prefs.getBoolean("reset",true))c.away((now-touch)/1000.0);
        boolean before=c.resting;
        if(enabled && now-last<2000)c.advance((now-last)/1000.0,now-touch<idleMs,blocked||off,now-lastInput<2000&&prefs.getBoolean("wait",true));
        last=now;
        if(demo!=null){
            if(now>=demoUntil || deviceBusy || off || (enabled && (c.resting || c.warning(lead)))){
                demo=null;
                if(!enabled){stopSelf();return;}
            }else demo.left=(demo.resting?0:lead-Math.min(lead,10))+(demoUntil-now)/1000.0;
        }
        if(before!=c.resting){tone();touch=now;}
        render();
        h.postDelayed(this,off?1000:250);
    }};
    void render(){
        boolean idle=last-touch>=idleMs && !c.resting;
        status=(blocked?"Deferred":idle?"Idle":title()+"  "+time(c.left))+"  ·  "+c.misses+" skipped";
        if(c.grace>0&&!blocked)status="Waiting for a pause";
        if(presenting)status="Presentation deferred";
        if(last<pausedUntil)status="Paused  "+time((pausedUntil-last)/1000.0);
        if(demo!=null)status="Notification preview";
        Cycle shown=demo==null?c:demo;
        boolean show=demo!=null || (enabled&&!blocked&&!off&&!idle&&(c.resting||c.warning(lead)));
        if(face!=null&&(!show||shown!=face.shown)){wm.removeViewImmediate(face);face=null;}
        if(face!=null && face.full!=shown.resting){
            face.full=shown.resting;
            face.pressed=0;
            face.hold=0;
            face.invalidate();
        }
        if(show&&face==null){
            face=new Face(shown);
            WindowManager.LayoutParams p=layout(-1,-1,WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
            p.format=PixelFormat.OPAQUE;
            p.setFitInsetsTypes(0);
            p.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            face.setBackgroundColor(0xff08131f);
            try{wm.addView(face,p);}catch(RuntimeException ex){face=null;stopSelf();}
        }
        covering=face!=null;
    }
    public void onDestroy(){
        prefs.unregisterOnSharedPreferenceChangeListener(changed);
        h.removeCallbacksAndMessages(null);
        getSystemService(CameraManager.class).unregisterAvailabilityCallback(camera);
        if(sensor.isAttachedToWindow())wm.removeView(sensor);
        if(face!=null&&face.isAttachedToWindow())wm.removeView(face);
        running=covering=false;pausedUntil=0;status="Timer off";super.onDestroy();
    }
    String title(){return new String[]{"Rest your eyes","Take a breath","Move & hydrate"}[c.index];}
    String time(double v){int s=(int)Math.ceil(v);return String.format(Locale.ROOT,"%d:%02d",s/60,s%60);}
    void tone(){
        if(!prefs.getBoolean("tone",false))return;
        play(prefs.getInt("volume",50));
    }
    static void play(int percent){
        new Thread(()->{
            short[] data=new short[22050];
            for(int j=0;j<data.length;j++){double t=j/22050.0;data[j]=(short)(3900*Math.sin(3317.52*t)*Math.exp(-6*t)*Math.min(1,t*80));}
            AudioTrack track=null;
            try{
                track=new AudioTrack(AudioManager.STREAM_MUSIC,22050,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT,data.length*2,AudioTrack.MODE_STATIC);
                track.setVolume(percent/100f);track.write(data,0,data.length);track.play();SystemClock.sleep(1100);
            }catch(RuntimeException ignored){}finally{if(track!=null)track.release();}
        }).start();
    }
    class Face extends View {
        boolean full;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final int mint=0xff9be3cd,white=0xfff0faf7;
        float w,y;
        long hold;
        int pressed;
        final String tip=History.tip(prefs,c.index);
        final Cycle shown;
        Face(Cycle shown){super(Rest.this);this.shown=shown;this.full=shown.resting;p.setTextAlign(Paint.Align.CENTER);}
        void label(String text,float x,float y,float size,int color){
            p.setColor(color);p.setTextSize(size);drawCanvas.drawText(text,x,y-(p.ascent()+p.descent())/2,p);
        }
        int required(){return Math.min(15000,holdMs+Math.min(3,shown.misses)*1000);}
        Canvas drawCanvas;
        protected void onDraw(Canvas canvas){
            Cycle c=shown;
            drawCanvas=canvas;
            long now=SystemClock.elapsedRealtime();
            double left=Math.max(0,c.left-(now-last)/1000.0);
            float progress=(float)Math.min(1,left/Math.max(1,full?c.duration:lead));
            float scale=Math.min(density,getWidth()/340f);
            scale=Math.min(scale,getHeight()/480f);
            canvas.scale(scale,scale);
            w=getWidth()/scale;float mid=w/2,hgt=getHeight()/scale;
            float cy=hgt/2-18;
            p.setShader(new RadialGradient(mid,cy,hgt*.75f,0xff194443,0xff08131f,Shader.TileMode.CLAMP));
            canvas.drawRect(0,0,w,hgt,p);p.setShader(null);
            if(!full){
                label(shown==demo?"Preview":title(),mid,cy-94,24,white);
                label(time(left),mid,cy,50,mint);
                p.setColor(mint);canvas.drawRoundRect(mid-112,cy+50,mid-112+224*progress,cy+54,2,2,p);
                y=cy+120;
                label("Start now",mid-76,y,16,mint);
                if(!c.delayed)label("Snooze "+(c.snooze/60)+"m",mid+76,y,15,white);
            }else{
                label(title(),mid,cy-153,28,white);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);p.setStrokeCap(Paint.Cap.ROUND);
                p.setColor(0x22ffffff);canvas.drawCircle(mid,cy,105,p);
                p.setColor(mint);canvas.drawArc(mid-105,cy-105,mid+105,cy+105,-90,360*progress,false,p);
                p.setStyle(Paint.Style.FILL);
                if(c.index==1){
                    double t=c.duration-left;p.setColor(0x229be3cd);
                    canvas.drawCircle(mid,cy,(float)(71-20*Math.cos(t*Math.PI/4)),p);
                    label(t%8<4?"Breathe in":"Breathe out",mid,cy+36,13,mint);
                }
                label(time(left),mid,cy,42,white);
                label(tip,mid,cy+144,15,white);
                y=cy+205;
                if(shown==demo){
                    label("End preview",mid,y,15,mint);
                    drawCanvas=null;postInvalidateOnAnimation();return;
                }
                if(!c.delayed)label("Snooze "+(c.snooze/60)+"m",mid-76,y,14,mint);
                label("Hold "+(required()/1000)+"s to skip",mid+76,y,14,0xffb0c9c6);
                p.setColor(0x33ffffff);canvas.drawRoundRect(mid+31,y+16,mid+121,y+19,2,2,p);
                if(hold!=0){
                    float f=Math.min(1,(now-hold)/(float)required());p.setColor(mint);
                    canvas.drawRoundRect(mid+31,y+16,mid+31+90*f,y+19,2,2,p);
                    if(f>=1){hold=0;post(()->{if(face==this){c.finish(false);touch=SystemClock.elapsedRealtime();render();}});}
                }
            }
            drawCanvas=null;postInvalidateOnAnimation();
        }
        public boolean onTouchEvent(MotionEvent e){
            float x=(e.getX()/getWidth()-.5f)*w, dy=e.getY()*w/getWidth();
            int hit=full?(Math.abs(dy-y)>28?0:Math.abs(x-76)<62?3:Math.abs(x+76)<62?2:0):
                (Math.abs(dy-y)>28?0:Math.abs(x+76)<64?1:!shown.delayed&&Math.abs(x-76)<64?2:0);
            if(shown==demo && full)hit=Math.abs(dy-y)<30 && Math.abs(x)<85?2:0;
            if(e.getActionMasked()==0){pressed=hit;if(hit==3)hold=SystemClock.elapsedRealtime();}
            if(hit!=pressed||e.getActionMasked()==3||e.getPointerCount()>1){hold=0;pressed=0;}
            if(e.getActionMasked()==1){
                if(shown!=c){
                    if(shown==demo && pressed==1){
                        demo.start();demoUntil=SystemClock.elapsedRealtime()+5000;
                        tone();render();
                    }else if(shown==demo && pressed==2)endTest();
                    pressed=0;
                    return true;
                }
                hold=0;touch=SystemClock.elapsedRealtime();
                if(pressed==1){c.start();tone();}
                if(pressed==2&&!c.delayed){History.snooze(prefs);c.postpone();}
                pressed=0;render();
            }
            return true;
        }
    }
}
