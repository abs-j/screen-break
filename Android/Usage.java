package local.screenbreak.fresh;
import android.app.AppOpsManager;
import android.app.usage.*;
import android.content.*;
import android.content.pm.*;
import android.os.Process;
import java.time.*;
import java.util.*;
final class Usage {
    private static final Map<LocalDate,Tally> past=new HashMap<>();
    static boolean allowed(Context c){
        return c.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;
    }
    private static Tally tally(Context c,long from,long to){
        Tally t=new Tally();
        UsageEvents events=c.getSystemService(UsageStatsManager.class).queryEvents(from,to);
        UsageEvents.Event e=new UsageEvents.Event();
        while(events!=null&&events.getNextEvent(e))t.event(e.getEventType(),e.getPackageName(),e.getTimeStamp());
        t.close(to);
        return t;
    }
    private static long start(LocalDate day){return day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();}
    /** Finished days never change, so each is read once. */
    private static synchronized Tally finished(Context c,LocalDate day){
        Tally t=past.get(day);
        if(t==null){
            t=tally(c,start(day),start(day.plusDays(1)));
            past.keySet().removeIf(d->d.isBefore(day.minusDays(8)));
            past.put(day,t);
        }
        return t;
    }
    static void warm(Context c){
        try{for(int i=1;i<=7;i++)finished(c,LocalDate.now().minusDays(i));}
        catch(RuntimeException unavailable){/* Read again when a roast needs it. */}
    }
    static String label(Context c,String app){
        PackageManager m=c.getPackageManager();
        try{return m.getApplicationLabel(m.getApplicationInfo(app,0)).toString();}
        catch(PackageManager.NameNotFoundException e){return app;}
    }
    static Set<String> homes(Context c){
        Set<String> out=new HashSet<>(Collections.singleton("com.android.systemui"));
        for(ResolveInfo i:c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0))
            out.add(i.activityInfo.packageName);
        return out;
    }
    /** The quick part, enough to draw the shield. */
    static Facts today(Context c,String app,boolean timeUp,int continues,int streak){
        SharedPreferences prefs=c.getSharedPreferences("local",0);
        Facts f=new Facts();
        f.app=label(c,app);f.timeUp=timeUp;f.continues=continues;f.streak=streak;
        f.now=ZonedDateTime.now();f.window=Guard.read(prefs,0);
        f.name=Roast.name(c);f.goals=prefs.getString("goals",Roast.GOALS);
        long now=System.currentTimeMillis();
        LocalDate day=LocalDate.now();
        long before=start(day.minusDays(1));
        Tally t=tally(c,start(day),now);
        f.today=t.minutes(app);f.opens=Math.max(1,t.opens(app));f.phone=t.total(homes(c));f.gap=t.gap(app);
        f.yesterdayByNow=tally(c,before,before+(now-start(day))).minutes(app);
        for(String s:Guard.chosen(prefs))if(!s.equals(app))f.others.put(label(c,s),new int[]{t.minutes(s),0});
        return f;
    }
    /** Adds the last seven full days. Only shielded apps are ever named. */
    static void week(Context c,Facts f,String app){
        Set<String> homes=homes(c);
        for(int i=1;i<=7;i++){
            LocalDate day=f.now.toLocalDate().minusDays(i);
            Tally t=finished(c,day);
            if(t.apps.isEmpty())continue;
            f.week.add(new Facts.Day(day,t.minutes(app),t.opens(app),t.total(homes)));
            for(String s:Guard.chosen(c.getSharedPreferences("local",0))){
                int[] n=f.others.get(label(c,s));
                if(n!=null&&!s.equals(app))n[1]+=t.minutes(s);
            }
        }
    }
}
