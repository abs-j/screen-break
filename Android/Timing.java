package local.screenbreak.fresh;
import android.content.SharedPreferences;

final class Timing {
    static final String[] keys={"session","lead","eyes","mind","move","snooze","extra","hold","idle"};
    static final String[] names={"Focus session","Advance warning","Rest your eyes","Take a breath","Move & hydrate","Snooze length","Extra after snooze","Hold to skip","Pause after inactivity"};
    static final int[] defaults={20,60,30,60,120,5,50,3,120};
    static final int[] min={1,1,5,5,5,1,0,1,10};
    static final int[] max={240,60,1800,1800,1800,60,200,15,1800};
    static final String[] units={"min","sec","sec","sec","sec","min","%","sec","sec"};
    static int read(SharedPreferences prefs,int i){
        return prefs.getInt(keys[i],defaults[i]);
    }
}
