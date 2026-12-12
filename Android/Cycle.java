package local.screenbreak.fresh;
final class Cycle {
    double left=1200, duration;
    int index, misses;
    boolean resting, delayed;
    int session=1200, snooze=300, extra=50;
    int[] breaks={30,60,120};
    void configure(int minutes,int[] lengths,int snoozeMinutes,int percent){
        int updated=minutes*60;
        if(!resting&&!delayed&&session!=updated){grace=0;left=Math.max(0,left+updated-session);}
        session=updated;
        breaks=lengths;
        snooze=snoozeMinutes*60;
        extra=percent;
    }
    double length(){ return breaks[index]*(delayed?1+extra/100.0:1); }
    boolean warning(int lead){return !resting && left>0 && left<=lead;}
    Cycle preview(int lead){
        Cycle demo=new Cycle();
        demo.index=index;
        demo.left=lead;
        demo.snooze=snooze;
        demo.breaks=new int[]{5,5,5};
        return demo;
    }
    double grace;
    interface Recorder {void record(boolean done);}
    Recorder recorded;
    void restartSession(){
        left=session;
        grace=duration=0;
        resting=delayed=false;
    }
    void away(double seconds){
        if(seconds>=300&&!resting&&!delayed){left=session;grace=0;}
    }
    void advance(double seconds,boolean active,boolean busy){advance(seconds,active,busy,false);}
    void advance(double seconds,boolean active,boolean busy,boolean typing){
        if(busy || (!active && !resting)) return;
        left=Math.max(0,left-seconds);
        if(left==0&&!resting&&typing&&grace<90){grace+=seconds;return;}
        if(left==0){ if(resting) finish(true); else start(); }
    }
    void start(){
        if(resting)return;
        grace=0; resting=true;
        left=duration=length();
    }
    void postpone(){
        if(delayed)return;
        delayed=true;
        resting=false;
        left=snooze;
    }
    void finish(boolean done){
        if(!resting)return;
        if(recorded!=null)recorded.record(done);
        misses=done?0:misses+1;
        index=(index+1)%3;
        left=session;
        delayed=resting=false;
    }
}
