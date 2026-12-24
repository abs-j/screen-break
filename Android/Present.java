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
    Button overlay,access,signIn,signOut,model;
    TextView chat;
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
        line(box,"Sign in to have ChatGPT write your roasts using your own plan. Each shield sends OpenAI your name and goals below, the time and date, your shielded apps by name with their minutes and opens today and over the last week, total phone time, windows used, streak and recent roasts. Apps you have not shielded are never named.",14);
        chat=line(box,"",16);
        signIn=button(box,"Continue with ChatGPT",v->{
            chat.setText("Finish signing in on the browser page, then come back here.");
            Chat.signIn(getApplicationContext(),problem->{
                if(!problem.isEmpty()){say(problem);account();return;}
                account();
                if(!isFinishing()&&!isDestroyed())new AlertDialog.Builder(this).setTitle("You're using your ChatGPT plan")
                    .setMessage("Roasts in ScreenBreak now use your ChatGPT plan. Manage usage in your ChatGPT settings, under Usage.").setPositiveButton("Got it",null).show();
            });
        });
        model=button(box,"",v->models());
        signOut=button(box,"Sign out of ChatGPT",v->new AlertDialog.Builder(this).setTitle("Sign out of ChatGPT?").setItems(new String[]{"Sign out","Sign out and forget this account"},
            (d,i)->Chat.signOut(getApplicationContext(),i==1,problem->{say(problem.isEmpty()?"Signed out":problem);account();})).setNegativeButton("Cancel",null).show());
        EditText name=field(box,"Your name",Roast.name(this),InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText goals=field(box,"What you want instead",prefs.getString("goals",Roast.GOALS),InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        button(box,"Save name and goals",v->{
            prefs.edit().putString("name",name.getText().toString().trim()).putString("goals",goals.getText().toString().trim()).apply();say("Saved");
        });
        TextView result=new TextView(this);
        button(box,"Test a roast",v->{
            Set<String> apps=Guard.chosen(prefs);
            if(!Usage.allowed(this)){say("Allow usage access first");return;}
            if(apps.isEmpty()){say("Choose an app first");return;}
            result.setText("Reading your screen time…");
            String app=apps.iterator().next();
            Facts[] seen={null};
            Roast.get(this,app,false,Guard.used(prefs,app),prefs.getInt("stopStreak",0),f->seen[0]=f,
                (text,problem)->result.setText(text+"\n\n"+(problem.isEmpty()?"Written by AI":"Backup line. "+problem)+(seen[0]==null?"":"\n\nBased on\n"+seen[0].describe())));
        });
        result.setTextSize(16);result.setTextColor(0xff9be3cd);result.setPadding(0,24,0,24);box.addView(result);
        line(box,"Or use an OpenRouter key",18);
        line(box,"Used only while you are signed out of ChatGPT. It receives the same details.",14);
        EditText key=new EditText(this);key.setHint(prefs.contains("aiKey")?"Key saved. Enter a new one to replace it":"OpenRouter key");
        key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);box.addView(key);
        EditText routed=new EditText(this);routed.setHint(Roast.MODEL);routed.setContentDescription("OpenRouter model");
        routed.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        routed.setText(prefs.getString("aiModel",Roast.MODEL));box.addView(routed);
        button(box,"Save OpenRouter settings",v->{
            String m=routed.getText().toString().trim(),k=key.getText().toString().trim();
            prefs.edit().putString("aiModel",m.isEmpty()?Roast.MODEL:m).apply();
            if(!k.isEmpty()&&!Secret.save(prefs,"aiKey",k)){say("The key could not be stored");return;}
            key.setText("");if(prefs.contains("aiKey"))key.setHint("Key saved. Enter a new one to replace it");
            say("OpenRouter settings saved");
        });
        button(box,"Remove saved key",v->{Secret.save(prefs,"aiKey","");key.setHint("OpenRouter key");say("Key removed");});
    }
    EditText field(ViewGroup box,String label,String value,int type){
        TextView t=line(box,label,15);t.setPadding(0,24,0,0);
        EditText e=new EditText(this);e.setInputType(InputType.TYPE_CLASS_TEXT|type);e.setText(value);
        e.setId(View.generateViewId());t.setLabelFor(e.getId());box.addView(e);return e;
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
    void account(){
        boolean in=Chat.signedIn(prefs);
        if(!Chat.waiting)chat.setText(in?"Using ChatGPT plan\n"+prefs.getString("chatEmail",""):"Not signed in to ChatGPT");
        signIn.setVisibility(in?View.GONE:View.VISIBLE);
        signOut.setVisibility(in?View.VISIBLE:View.GONE);
        model.setVisibility(in?View.VISIBLE:View.GONE);model.setText("Model: "+Chat.modelName(prefs));
    }
    void models(){
        try{
            org.json.JSONArray all=new org.json.JSONArray(prefs.getString("chatModels","[]"));
            String[] names=new String[all.length()];
            for(int i=0;i<names.length;i++)names[i]=all.getJSONObject(i).getString("name");
            new AlertDialog.Builder(this).setTitle("Smaller models answer faster").setItems(names,(d,i)->{
                prefs.edit().putString("chatModel",all.optJSONObject(i).toString()).apply();account();
            }).show();
        }catch(org.json.JSONException damaged){say("Sign in again to load the models");}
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
        on.setChecked(wanted);account();
        state.setText((!Guard.ready(Present.this)?"Needs permission":wanted&&Guard.running?"Shield on":"Shield off")
            +"\n"+prefs.getInt("xp",0)+" XP   ·   stopped on time "+prefs.getInt("stopStreak",0)+" in a row"
            +(!prefs.contains("aiLast")?"":prefs.getString("aiLast","").isEmpty()?"\nLast roast written by AI":"\nLast roast was a backup line. "+prefs.getString("aiLast","")));
        handler.postDelayed(this,1000);
    }};
    public void onResume(){super.onResume();fill();if(!Guard.running)Guard.start(this);update.run();}
    public void onPause(){handler.removeCallbacks(update);super.onPause();}
}
