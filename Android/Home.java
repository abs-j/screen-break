package local.screenbreak.fresh;
import android.app.*;
import android.os.*;
import android.content.*;
import android.provider.Settings;
import android.net.Uri;
import android.widget.*;
import android.view.*;

public class Home extends Activity {
    TextView state,stats;
    Button pause;
    void option(LinearLayout box,String key,String title,boolean initial){
        CheckBox b=new CheckBox(this);b.setText(title);b.setChecked(prefs.getBoolean(key,initial));
        b.setOnClickListener(v->prefs.edit().putBoolean(key,b.isChecked()).apply());
        box.addView(b);
    }
    void pauseFor(int minutes){
        if(Rest.running)startForegroundService(new Intent(this,Rest.class).setAction("pause").putExtra("minutes",minutes));
    }
    SharedPreferences prefs;
    TextView line(LinearLayout box,String s,int size){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(0xffcdf4ea);
        v.setPadding(0,24,0,24);box.addView(v);return v;
    }
    void button(LinearLayout box,String s,String action){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);box.addView(b);
        b.setOnClickListener(v->{
            Intent i=new Intent(this,Rest.class).setAction(action);
            if(action.equals("stop")){stopService(i);return;}
            if(action.equals("resetSession")&&!Rest.running){
                Toast.makeText(this,"Timer is off. Enable it to start a fresh session.",Toast.LENGTH_SHORT).show();return;
            }
            if(!Settings.canDrawOverlays(this)){
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));return;
            }
            if(!action.equals("test") && Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
            startForegroundService(i);
        });
    }
    public void onCreate(Bundle saved){
        super.onCreate(saved); prefs=getSharedPreferences("local",0);
        ScrollView root=new ScrollView(this);root.setBackgroundColor(0xff0c2228);
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(60,150,60,100);root.addView(box);setContentView(root);
        LinearLayout bar=new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);box.addView(bar);
        line(bar,"ScreenBreak",26).setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        Button settings=new Button(this);settings.setText("Settings");settings.setAllCaps(false);bar.addView(settings);

        state=line(box,"",17);
        Button present=new Button(this);present.setText("Be present: app shield");present.setAllCaps(false);box.addView(present);
        present.setOnClickListener(v->startActivity(new Intent(this,Present.class)));
        button(box,"Enable timer","run");button(box,"Start next break now","now");
        button(box,"Test break notification","test");
        button(box,"Reset session","resetSession");
        pause=new Button(this);pause.setAllCaps(false);box.addView(pause);
        pause.setOnClickListener(v->{
            if(Rest.pausedUntil>SystemClock.elapsedRealtime()){pauseFor(0);return;}
            new AlertDialog.Builder(this).setTitle("Pause timer").setItems(new String[]{"15 minutes","30 minutes","60 minutes"},
                (dialog,index)->pauseFor(new int[]{15,30,60}[index])).show();
        });
        button(box,"Stop timer","stop");
        option(box,"journal","Share 30 days of break counts with Life Journal",false);
        line(box,"The opaque countdown lasts up to 5 seconds. Repeated skips add up to 3 seconds to the hold.",15);
        stats=line(box,"",16);
        TextView anchor=line(box,"Automatic controls",22);
        settings.setOnClickListener(v->root.smoothScrollTo(0,anchor.getTop()-box.getPaddingTop()));
        option(box,"video","Count video playback",true);
        option(box,"wait","Wait for a pause in tapping",true);
        option(box,"reset","Reset after 5 minutes away",true);
        option(box,"full","Defer in full screen or when presenting",false);
        option(box,"boot","Start when the phone boots",false);
        line(box,"Sound",22);
        option(box,"tone","Soft chimes",false);
        TextView volume=line(box,"Chime volume  "+prefs.getInt("volume",50)+"%",15);
        SeekBar slider=new SeekBar(this);slider.setMax(100);slider.setProgress(prefs.getInt("volume",50));box.addView(slider);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int n,boolean user){
                volume.setText("Chime volume  "+n+"%");
                if(user)prefs.edit().putInt("volume",n).apply();
            }
        });
        Button sample=new Button(this);sample.setText("Preview chime");box.addView(sample);
        sample.setOnClickListener(v->Rest.play(prefs.getInt("volume",50)));
        line(box,"Your break schedule",23);
        line(box,"Session changes keep time already worked. One snooze is available per break.",14);
        EditText[] inputs=new EditText[Timing.keys.length];
        for(int i=0;i<inputs.length;i++){
            LinearLayout row=new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            box.addView(row);
            TextView label=line(row,Timing.names[i]+"\n"+Timing.min[i]+"–"+Timing.max[i]+" "+Timing.units[i],15);
            label.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            EditText number=new EditText(this);
            number.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            number.setGravity(Gravity.END);
            number.setEms(5);
            number.setText(String.valueOf(Timing.read(prefs,i)));
            number.setSelectAllOnFocus(true);
            number.setId(View.generateViewId());
            label.setLabelFor(number.getId());
            inputs[i]=number;
            row.addView(number);
        }
        Button save=new Button(this);save.setText("Save timings");box.addView(save);
        save.setOnClickListener(v->{
            SharedPreferences.Editor editor=prefs.edit();
            for(int i=0;i<inputs.length;i++){
                int n=-1;
                try{n=Integer.parseInt(inputs[i].getText().toString());}catch(NumberFormatException ignored){}
                if(n<Timing.min[i]||n>Timing.max[i]){
                    inputs[i].requestFocus();
                    inputs[i].setError("Enter "+Timing.min[i]+"–"+Timing.max[i]);
                    return;
                }
                editor.putInt(Timing.keys[i],n);
            }
            editor.apply();
            Toast.makeText(this,"Timings saved",Toast.LENGTH_SHORT).show();
        });
        Button reset=new Button(this);reset.setText("Restore defaults");box.addView(reset);
        reset.setOnClickListener(v->{
            for(int i=0;i<inputs.length;i++)inputs[i].setText(String.valueOf(Timing.defaults[i]));
            Toast.makeText(this,"Tap Save timings to confirm",Toast.LENGTH_SHORT).show();
        });

        line(box,"No ScreenBreak account. Everything stays on this device unless you sign in to ChatGPT or add an OpenRouter key for AI roasts.",14);
    }
    final Handler handler=new Handler(Looper.getMainLooper());
    final Runnable update=new Runnable(){public void run(){
        state.setText(!Settings.canDrawOverlays(Home.this)?"Allow display over other apps, then tap Enable timer again.":Rest.status);
        stats.setText(History.summary(prefs));
        pause.setEnabled(Rest.running);
        pause.setText(Rest.pausedUntil>SystemClock.elapsedRealtime()?"Resume timer":"Pause timer");
        handler.postDelayed(this,500);
    }};
    public void onResume(){super.onResume();if(!Guard.running)Guard.start(this);update.run();}
    public void onPause(){handler.removeCallbacks(update);super.onPause();}
}
