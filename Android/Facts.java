package local.screenbreak.fresh;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
/** What a roast is based on. No Android classes, so the tests can run it. */
final class Facts {
    static final class Day {
        final LocalDate date;final int app,opens,phone;
        Day(LocalDate date,int app,int opens,int phone){this.date=date;this.app=app;this.opens=opens;this.phone=phone;}
    }
    String app,name="",goals="";
    ZonedDateTime now;
    int today,opens,yesterdayByNow,phone,continues,streak,window;
    /** Minutes between the last visit and this one, or -1 if this is the first today. */
    int gap=-1;
    boolean timeUp;
    /** Full days before today, newest first. Days Android no longer remembers are left out. */
    List<Day> week=new ArrayList<>();
    /** The other shielded apps: minutes today and minutes over the full days in week. */
    Map<String,int[]> others=new TreeMap<>();

    static String many(int n,String unit){return n+" "+unit+(n==1?"":"s");}
    static String span(int minutes){
        return minutes<60?many(minutes,"minute"):minutes/60+"h "+minutes%60+"m";
    }
    String clock(){return now.format(DateTimeFormatter.ofPattern("h:mm a",Locale.ENGLISH)).toLowerCase(Locale.ENGLISH);}
    int weekApp(){int n=0;for(Day d:week)n+=d.app;return n;}
    int weekPhone(){int n=0;for(Day d:week)n+=d.phone;return n;}
    int average(int total){return week.isEmpty()?0:Math.round(total/(float)week.size());}
    String describe(){
        StringBuilder s=new StringBuilder();
        if(!name.isEmpty())s.append("Name: ").append(name).append('\n');
        if(!goals.isEmpty())s.append("Their goals, in their words: ").append(goals).append('\n');
        s.append("Right now: ").append(clock()).append(", ").append(now.format(DateTimeFormatter.ofPattern("EEEE d MMMM",Locale.ENGLISH)))
            .append("\nApp: ").append(app).append("\nMoment: ")
            .append(timeUp?"their "+window+"-minute window just ran out and they are deciding whether to keep going":"they just opened it and are waiting to get in")
            .append("\n\nToday so far\n").append(app).append(": ").append(span(today)).append(", opened ").append(many(opens,"time"));
        if(gap>=0&&!timeUp)s.append("\nLast left ").append(app).append(": ").append(gap==0?"under a minute":span(gap)).append(" ago");
        s.append("\nWhole phone: ").append(span(phone)).append("\n").append(app).append(" by this time yesterday: ").append(span(yesterdayByNow))
            .append("\nTimed windows used today: ").append(continues)
            .append("\nCurrent streak of stopping when a window ended, over recent days: ").append(streak);
        for(Map.Entry<String,int[]> e:others.entrySet())s.append("\nAlso today, ").append(e.getKey()).append(": ").append(span(e.getValue()[0]));
        if(!week.isEmpty()){
            s.append("\n\nThe last ").append(many(week.size(),"full day"));
            for(Day d:week)s.append("\n").append(d.date.format(DateTimeFormatter.ofPattern("EEEE",Locale.ENGLISH))).append(": ").append(app).append(" ").append(span(d.app))
                .append(" in ").append(many(d.opens,"open")).append(", whole phone ").append(span(d.phone));
            s.append("\nTotal ").append(app).append(": ").append(span(weekApp())).append(", daily average ").append(span(average(weekApp())))
                .append("\nTotal phone: ").append(span(weekPhone())).append(", daily average ").append(span(average(weekPhone())));
            for(Map.Entry<String,int[]> e:others.entrySet())s.append("\nTotal ").append(e.getKey()).append(": ").append(span(e.getValue()[1]));
        }
        return s.toString();
    }
    /** Backup lines for when the AI cannot answer. */
    List<String> backups(){
        String you=name.isEmpty()?"":name+", ";
        List<String> s=new ArrayList<>();
        s.add(sentence(you+"it is "+clock()+" and you are at open number "+opens+" of "+app+"."));
        if(today>0)s.add(sentence(you+span(today)+" of "+app+" today. Name one thing from it you will remember tomorrow."));
        if(gap>=0&&gap<30&&!timeUp)s.add(sentence(you+"you left "+app+(gap==0?" under a minute":" "+many(gap,"minute"))+" ago. What did you think happened in there?"));
        if(yesterdayByNow>0&&today>yesterdayByNow)s.add(span(yesterdayByNow)+" by this time yesterday, "+span(today)+" today. Wrong direction, great commitment.");
        if(weekApp()>=60)s.add(sentence(you+app+" took "+span(weekApp())+" over your last "+many(week.size(),"day")+". Quick, what did you get for it?"));
        if(!week.isEmpty()&&today>average(weekApp()))s.add("Your daily average for "+app+" is "+span(average(weekApp()))+". It is "+clock()+" and you are already past it.");
        if(timeUp&&streak>1)s.add("You have walked away "+streak+" times in a row. Bold thing to throw out for more "+app+".");
        if(phone>=60)s.add(span(phone)+" on this phone by "+clock()+" and "+app+" is still the missing piece, apparently.");
        return s;
    }
    private static String sentence(String s){return Character.toUpperCase(s.charAt(0))+s.substring(1);}
}
