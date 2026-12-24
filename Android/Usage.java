package local.screenbreak.fresh;
import android.app.AppOpsManager;
import android.app.usage.*;
import android.content.*;
import android.content.pm.*;
import android.os.Process;
import java.time.*;
import java.util.*;
final class Usage {
    static boolean allowed(Context c){
        return c.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;
    }
    static Tally tally(Context c,long from,long to){
        Tally t=new Tally();
        UsageEvents events=c.getSystemService(UsageStatsManager.class).queryEvents(from,to);
        UsageEvents.Event e=new UsageEvents.Event();
        while(events!=null&&events.getNextEvent(e))t.event(e.getEventType(),e.getPackageName(),e.getTimeStamp());
        t.close(to);
        return t;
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
    /** Numbers for one shield screen. Only the shielded app is named, never anything else on the phone. */
    static final class Facts {
        String app;
        int today,opens,yesterdayByNow,yesterday,phone,continues,streak;
        boolean timeUp;
        String describe(){
            return "App: "+app+"\nMoment: "+(timeUp?"their timed window just ran out and they are deciding whether to keep going":"they just tried to open it")
                +"\nLocal time: "+LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("h:mm a",Locale.ENGLISH))
                +"\nMinutes in "+app+" today: "+today+"\nTimes opened today: "+opens
                +"\nMinutes in "+app+" by this time yesterday: "+yesterdayByNow+"\nMinutes in "+app+" all of yesterday: "+yesterday
                +"\nMinutes on the phone today, all apps: "+phone+"\nTimed windows already used today: "+continues
                +"\nTimes in a row they stopped when time ran out: "+streak;
        }
    }
    static Facts facts(Context c,String app,boolean timeUp,int continues,int streak){
        Facts f=new Facts();
        f.app=label(c,app);f.timeUp=timeUp;f.continues=continues;f.streak=streak;
        long now=System.currentTimeMillis();
        LocalDate day=LocalDate.now();
        ZoneId zone=ZoneId.systemDefault();
        long midnight=day.atStartOfDay(zone).toInstant().toEpochMilli(),before=day.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        Tally t=tally(c,midnight,now);
        f.today=t.minutes(app);f.opens=Math.max(1,t.opens(app));f.phone=t.total(homes(c));
        f.yesterday=tally(c,before,midnight).minutes(app);
        f.yesterdayByNow=tally(c,before,before+(now-midnight)).minutes(app);
        return f;
    }
}
