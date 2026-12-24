package local.screenbreak.fresh;
/** Shield rules. No Android classes, so the tests can run them directly. */
final class Gate {
    static final int OPEN=0, ASK=1, CAPPED=2, LOCKED=3;
    static final int WARN=30;
    /** from and to are minutes after midnight. The range may cross midnight. */
    static boolean within(int minute,int from,int to){
        return from<to?minute>=from&&minute<to:from>to&&(minute>=from||minute<to);
    }
    /** A window ending later than now plus its own length means the clock moved, so it is void. */
    static boolean live(long now,long until,int minutes){
        return until>now&&until-now<=minutes*60000L;
    }
    static int decide(long now,long until,int minutes,int opens,int cap,boolean locked){
        if(locked)return LOCKED;
        if(live(now,until,minutes))return OPEN;
        return cap>0&&opens>=cap?CAPPED:ASK;
    }
    static int secondsLeft(long now,long until){return (int)Math.max(0,(until-now+999)/1000);}

    /** Fewest columns, so the largest dots, that fit total square cells into the space. */
    static int columns(int total,int width,int height,float largest){
        int c=Math.max(1,(int)Math.ceil(width/largest));
        while(c<total&&Math.ceil(total/(double)c)*(width/(double)c)>height)c++;
        return c;
    }

    int xp,streak;
    Gate(int xp,int streak){this.xp=xp;this.streak=streak;}
    void stop(boolean timeUp){xp+=timeUp?10:5;if(timeUp)streak++;}
    void proceed(boolean timeUp){if(timeUp)streak=0;}
}
