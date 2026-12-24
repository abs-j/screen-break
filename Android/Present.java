package local.screenbreak.fresh;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;
/** Settings for the Be present shield. */
public class Present extends Activity {
    // Suggested the first time only. YouTube is here in both its normal and ReVanced forms.
    static final String[] usual={"com.instagram.android","com.zhiliaoapp.musically","com.reddit.frontpage","com.twitter.android","com.facebook.katana",
        "com.snapchat.android","com.instagram.barcelona","com.google.android.youtube","app.revanced.android.youtube"};
    SharedPreferences prefs;
    LinearLayout delays;
    TextView state;
    Button overlay,access;
    CheckBox on;
    TextView line(ViewGroup box,String s,int size){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(0xffcdf4ea);
        v.setPadding(0,24,0,24);box.addView(v);return v;
    }
    Button button(ViewGroup box,String s,View.OnClickListener click){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setOnClickListener(click);box.addView(b);return b;
    }
    void say(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    public void onCreate(Bundle saved){
        super.onCreate(saved);prefs=getSharedPreferences("local",0);
        if(!prefs.contains("shielded")){
            Set<String> found=new HashSet<>();
            for(String s:usual)if(getPackageManager().getLaunchIntentForPackage(s)!=null)found.add(s);
            prefs.edit().putStringSet("shielded",found).apply();
        }
        ScrollView root=new ScrollView(this);root.setBackgroundColor(0xff0c2228);
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(60,150,60,100);root.addView(box);setContentView(root);
        line(box,"Be present",26);
        line(box,"Chosen apps open behind a shield. Wait, read your roast and solve a challenge to get a timed window. When it ends, stop or choose again.",15);
        state=line(box,"",16);
        overlay=button(box,"Allow display over other apps",v->startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))));
        access=button(box,"Allow usage access",v->startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        on=new CheckBox(this);on.setText("Shield my chosen apps");on.setTextSize(17);box.addView(on);
        on.setOnClickListener(v->{
            if(on.isChecked()&&!Guard.ready(this)){on.setChecked(false);say("Allow both permissions first");return;}
            prefs.edit().putBoolean("shield",on.isChecked()).apply();
            if(on.isChecked()){
                if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
                Guard.start(this);
            }
        });
        button(box,"Preview the shield",v->{
            if(!Settings.canDrawOverlays(this)){say("Allow display over other apps first");return;}
            Set<String> apps=Guard.chosen(prefs);
            startForegroundService(new Intent(this,Guard.class).setAction("preview").putExtra("app",apps.isEmpty()?getPackageName():apps.iterator().next()));
        });
        line(box,"Apps and launch delays",22);
        line(box,"Tap an app to give it its own delay.",14);
        button(box,"Choose apps",v->choose());
        delays=new LinearLayout(this);delays.setOrientation(LinearLayout.VERTICAL);box.addView(delays);
        line(box,"Limits",22);
        EditText[] inputs=new EditText[Guard.keys.length];
        for(int i=0;i<inputs.length;i++){
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);box.addView(row);
            TextView label=line(row,Guard.names[i]+"\n"+Guard.min[i]+"–"+Guard.max[i]+Guard.units[i],15);
            label.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            EditText n=inputs[i]=new EditText(this);
            n.setInputType(InputType.TYPE_CLASS_NUMBER);n.setGravity(Gravity.END);n.setEms(5);n.setSelectAllOnFocus(true);
            n.setText(String.valueOf(Guard.read(prefs,i)));n.setId(View.generateViewId());label.setLabelFor(n.getId());
            row.addView(n);
        }
        button(box,"Save limits",v->{
            SharedPreferences.Editor e=prefs.edit();
            for(int i=0;i<inputs.length;i++){
                int n=-1;
                try{n=Integer.parseInt(inputs[i].getText().toString());}catch(NumberFormatException ignored){}
                if(n<Guard.min[i]||n>Guard.max[i]){
                    inputs[i].requestFocus();inputs[i].setError("Enter "+Guard.min[i]+"–"+Guard.max[i]);return;
                }
                e.putInt(Guard.keys[i],n);
            }
            e.apply();fill();say("Limits saved");
        });
        line(box,"Lockout hours",22);
        CheckBox lock=new CheckBox(this);lock.setText("Block chosen apps completely during these hours");
        lock.setChecked(prefs.getBoolean("lockout",false));box.addView(lock);
        lock.setOnClickListener(v->prefs.edit().putBoolean("lockout",lock.isChecked()).apply());
        time(box,"From","lockFrom",1320);time(box,"Until","lockTo",420);
        line(box,"AI roasts",22);
        line(box,"With a key saved, each shield sends OpenRouter the shielded app's name, its minutes and opens today and yesterday, your total phone minutes, windows used, streak and the time. No other app is named. Without a key, roasts are written on this phone from the same numbers.",14);
        EditText key=new EditText(this);key.setHint(prefs.contains("aiKey")?"Key saved. Enter a new one to replace it":"OpenRouter key");
        key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);box.addView(key);
        EditText model=new EditText(this);model.setHint(Roast.MODEL);model.setContentDescription("OpenRouter model");
        model.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        model.setText(prefs.getString("aiModel",Roast.MODEL));box.addView(model);
        button(box,"Save AI settings",v->{
            String m=model.getText().toString().trim(),k=key.getText().toString().trim();
            prefs.edit().putString("aiModel",m.isEmpty()?Roast.MODEL:m).apply();
            if(!k.isEmpty()&&!Secret.save(prefs,k)){say("The key could not be stored");return;}
            key.setText("");if(prefs.contains("aiKey"))key.setHint("Key saved. Enter a new one to replace it");
            say("AI settings saved");
        });
        TextView result=new TextView(this);
        button(box,"Test a roast",v->{
            Set<String> apps=Guard.chosen(prefs);
            if(!Usage.allowed(this)){say("Allow usage access first");return;}
            if(apps.isEmpty()){say("Choose an app first");return;}
            result.setText("Reading your screen time…");
            String app=apps.iterator().next();
            Roast.get(this,app,false,Guard.used(prefs,app),prefs.getInt("stopStreak",0),null,
                (text,problem)->result.setText(text+"\n\n"+(problem.isEmpty()?"Written by AI":"Written on this phone. "+problem)));
        });
        result.setTextSize(16);result.setTextColor(0xff9be3cd);result.setPadding(0,24,0,24);box.addView(result);
        button(box,"Remove saved key",v->{Secret.save(prefs,"");key.setHint("OpenRouter key");say("Key removed");});
    }
    void time(ViewGroup box,String name,String key,int initial){
        Button b=button(box,"",null);
        Runnable show=()->b.setText(name+"  "+Guard.clock(prefs.getInt(key,initial)));
        show.run();
        b.setOnClickListener(v->{
            int t=prefs.getInt(key,initial);
            new TimePickerDialog(this,(p,hour,minute)->{prefs.edit().putInt(key,hour*60+minute).apply();show.run();},t/60,t%60,true).show();
        });
    }
    void choose(){
        PackageManager m=getPackageManager();
        Set<String> chosen=new HashSet<>(Guard.chosen(prefs)),skip=Usage.homes(this);
        skip.add(getPackageName());
        TreeMap<String,String> apps=new TreeMap<>();
        for(ResolveInfo i:m.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
            String p=i.activityInfo.packageName;
            // Never offer the dialer or Settings: calls and turning this off must stay reachable.
            if(skip.contains(p)||p.equals("com.android.settings")||p.equals(getSystemService(android.telecom.TelecomManager.class).getDefaultDialerPackage()))continue;
            String name=i.activityInfo.applicationInfo.loadLabel(m).toString();
            apps.put((chosen.contains(p)?"0":"1")+name.toLowerCase(Locale.ROOT)+p,p+"\n"+name);
        }
        List<String> ids=new ArrayList<>(),names=new ArrayList<>();
        for(String s:apps.values()){String[] v=s.split("\n",2);ids.add(v[0]);names.add(v[1]);}
        boolean[] ticks=new boolean[ids.size()];
        for(int i=0;i<ticks.length;i++)ticks[i]=chosen.contains(ids.get(i));
        new AlertDialog.Builder(this).setTitle("Shield these apps").setMultiChoiceItems(names.toArray(new String[0]),ticks,(d,i,yes)->{
            if(yes)chosen.add(ids.get(i));else chosen.remove(ids.get(i));
        }).setPositiveButton("Save",(d,i)->{prefs.edit().putStringSet("shielded",chosen).apply();fill();}).setNegativeButton("Cancel",null).show();
    }
    void fill(){
        delays.removeAllViews();
        TreeMap<String,String> apps=new TreeMap<>();
        for(String p:Guard.chosen(prefs))apps.put(Usage.label(this,p)+"\n"+p,p);
        for(Map.Entry<String,String> e:apps.entrySet()){
            String app=e.getValue(),name=e.getKey().split("\n")[0],key="delay:"+app;
            button(delays,name+"   ·   "+(prefs.contains(key)?prefs.getInt(key,0)+"s delay":"default delay ("+Guard.read(prefs,2)+"s)"),v->{
                int[] choices={-1,0,5,10,15,30,60};
                String[] labels={"Default","No delay","5 seconds","10 seconds","15 seconds","30 seconds","60 seconds"};
                new AlertDialog.Builder(this).setTitle(name+" launch delay").setItems(labels,(d,i)->{
                    if(i==0)prefs.edit().remove(key).apply();else prefs.edit().putInt(key,choices[i]).apply();
                    fill();
                }).show();
            });
        }
    }
    final Handler handler=new Handler(Looper.getMainLooper());
    final Runnable update=new Runnable(){public void run(){
        overlay.setVisibility(Settings.canDrawOverlays(Present.this)?View.GONE:View.VISIBLE);
        access.setVisibility(Usage.allowed(Present.this)?View.GONE:View.VISIBLE);
        boolean wanted=prefs.getBoolean("shield",false);
        on.setChecked(wanted);
        state.setText((!Guard.ready(Present.this)?"Needs permission":wanted&&Guard.running?"Shield on":"Shield off")
            +"\n"+prefs.getInt("xp",0)+" XP   ·   stopped on time "+prefs.getInt("stopStreak",0)+" in a row");
        handler.postDelayed(this,1000);
    }};
    public void onResume(){super.onResume();fill();if(!Guard.running)Guard.start(this);update.run();}
    public void onPause(){handler.removeCallbacks(update);super.onPause();}
}
