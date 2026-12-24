package local.screenbreak.fresh;
import java.util.*;
/** Turns foreground events into time and opens per app. */
final class Tally {
    static final int RESUMED=1, PAUSED=2, SCREEN_OFF=16;
    static final class App {long ms,left=-1,gap=-1;int opens;}
    final Map<String,App> apps=new HashMap<>();
    private String front,recent;
    private long since;
    void event(int type,String name,long time){
        if(type==RESUMED){
            close(time);
            App a=apps.get(name);
            if(a==null)apps.put(name,a=new App());
            if(!name.equals(recent)){a.opens++;a.gap=a.left<0?-1:time-a.left;}
            front=recent=name;since=time;
        }else if(type==PAUSED&&name.equals(front))close(time);
        else if(type==SCREEN_OFF){close(time);recent=null;}
    }
    void close(long time){
        if(front!=null){App a=apps.get(front);a.ms+=Math.max(0,time-since);a.left=time;}
        front=null;
    }
    int minutes(String name){App a=apps.get(name);return a==null?0:(int)(a.ms/60000);}
    int opens(String name){App a=apps.get(name);return a==null?0:a.opens;}
    /** Minutes away before the latest open, or -1 if there was no earlier one. */
    int gap(String name){App a=apps.get(name);return a==null||a.gap<0?-1:(int)(a.gap/60000);}
    int total(Set<String> ignored){
        long ms=0;
        for(Map.Entry<String,App> e:apps.entrySet())if(!ignored.contains(e.getKey()))ms+=e.getValue().ms;
        return (int)(ms/60000);
    }
}
