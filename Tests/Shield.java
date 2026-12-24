package local.screenbreak.fresh;
import java.util.*;
public class Shield {
    public static void main(String[] args){
        long now=1_000_000_000L,min=60000;
        assert Gate.decide(now,0,10,0,5,false)==Gate.ASK;
        assert Gate.decide(now,now+10*min,10,1,5,false)==Gate.OPEN;
        assert Gate.decide(now,now,10,1,5,false)==Gate.ASK;
        assert Gate.decide(now,now+11*min,10,1,5,false)==Gate.ASK:"clock moved back";
        assert Gate.decide(now,0,10,5,5,false)==Gate.CAPPED;
        assert Gate.decide(now,now+min,10,5,5,false)==Gate.OPEN:"the last window still runs";
        assert Gate.decide(now,0,10,99,0,false)==Gate.ASK:"zero means no cap";
        assert Gate.decide(now,now+min,10,1,5,true)==Gate.LOCKED;
        assert Gate.within(23*60,22*60,7*60)&&Gate.within(60,22*60,7*60)&&!Gate.within(7*60,22*60,7*60);
        assert Gate.within(9*60,9*60,17*60)&&!Gate.within(17*60,9*60,17*60)&&!Gate.within(5,5,5);
        assert Gate.secondsLeft(now,now+29001)==30&&Gate.secondsLeft(now,now-5)==0;
        Gate g=new Gate(0,0);
        g.stop(true);g.stop(true);g.stop(false);assert g.xp==25&&g.streak==2;
        g.proceed(false);assert g.streak==2;
        g.proceed(true);assert g.xp==25&&g.streak==0;
        System.out.println("Shield rules passed");
        Random r=new Random(7);
        int previous=-1;
        boolean[] seen=new boolean[Puzzle.KINDS];
        for(int i=0;i<5000;i++){
            Puzzle p=Puzzle.next(r,previous);
            assert p.kind!=previous;
            previous=p.kind;seen[p.kind]=true;
            List<String> tiles=Arrays.asList(p.tiles);
            assert new HashSet<>(tiles).size()==tiles.size():"duplicate tile";
            assert tiles.containsAll(Arrays.asList(p.answer));
            assert !p.tap("nope")&&p.at==0;
            for(String s:p.answer){assert !p.solved();assert p.tap(s);}
            assert p.solved()&&!p.tap(p.answer[0]);
        }
        for(boolean s:seen)assert s;
        for(int i=0;i<500;i++){
            Puzzle p=Puzzle.make(r,Puzzle.MATH);
            String[] t=p.prompt.split(" ");
            int v=Integer.parseInt(t[0])*Integer.parseInt(t[2])+Integer.parseInt(t[4]);
            assert String.join("",p.answer).equals(String.valueOf(v));
        }
        for(int n=1;n<=1440;n++){
            int c=Gate.columns(n,900,600,95);
            double cell=900.0/c;
            assert Math.ceil(n/(double)c)*cell<=600.001&&cell<=95:"dots overflow at "+n;
        }
        System.out.println("Challenges and dot layout passed");
        Tally t=new Tally();
        t.event(1,"a",0);t.event(2,"a",60000);t.event(1,"a",60000);t.event(2,"a",120000);
        assert t.opens("a")==1&&t.minutes("a")==2:"moving inside an app is one open";
        t.event(1,"home",120000);t.event(1,"a",180000);t.event(16,"android",240000);t.event(2,"a",250000);
        assert t.opens("a")==2&&t.minutes("a")==3&&t.minutes("home")==1;
        t.event(1,"a",600000);t.close(660000);
        assert t.opens("a")==3&&t.minutes("a")==4;
        assert t.total(Collections.singleton("home"))==4;
        System.out.println("Screen time tally passed");
    }
}
