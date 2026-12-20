package local.screenbreak.fresh;
import android.content.SharedPreferences;
import java.time.LocalDate;
import java.time.LocalTime;
final class History {
    static void check(SharedPreferences p){
        long day=LocalDate.now().toEpochDay();
        if(day!=p.getLong("day",-1))
            p.edit().putLong("day",day).putInt("taken",0).putInt("passed",0).apply();
    }
    static void snooze(SharedPreferences p){
        check(p);
        save(p,"snoozed");
    }
    private static void save(SharedPreferences p,String kind){
        long day=LocalDate.now().toEpochDay();
        String key=kind+day;
        SharedPreferences.Editor edit=p.edit().putInt(key,p.getInt(key,0)+1);
        for(String old:p.getAll().keySet()){
            if(old.matches("(taken|passed|snoozed)[0-9]+") && Long.parseLong(old.replaceAll("[a-z]",""))<day-29) edit.remove(old);
        }
        edit.apply();
    }
    static void record(SharedPreferences p,boolean done){
        check(p);
        String key=done?"taken":"passed";
        save(p,key);
        p.edit().putInt(key,p.getInt(key,0)+1).putInt("run",done?p.getInt("run",0)+1:0).apply();
    }
    static String summary(SharedPreferences p){
        check(p);
        return "Today   "+p.getInt("taken",0)+" done   ·   "+p.getInt("passed",0)+" skipped\n"+p.getInt("run",0)+" breaks in a row";
    }
    static String tip(SharedPreferences p,int index){
        check(p);
        int hour=LocalTime.now().getHour();
        String[][] tips={
            {"Look toward a distant tree.","Let your gaze drift past the screen.","Look at the far side of the room."},
            {"Start gently with a slow breath.","Unclench your jaw as you exhale.","Let the day go with each exhale."},
            {"Reach up gently and sip some water.","Take a few steps and refill your glass.","Roll your shoulders and sip water."}};
        String[] alternate={"Blink slowly, then look far away.","Drop your shoulders as you breathe.","Stand tall, stretch and take a sip."};
        return (p.getInt("taken",0)+p.getInt("passed",0))%2==0?tips[index][hour<12?0:hour<18?1:2]:alternate[index];
    }
}
