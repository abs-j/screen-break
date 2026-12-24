package local.screenbreak.fresh;
import java.util.*;
public class Shield {
    public static void main(String[] args) throws Exception {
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
        Tally v=new Tally();
        v.event(1,"a",0);assert v.gap("a")==-1;
        v.event(1,"home",60000);v.event(1,"a",300000);assert v.gap("a")==4:"four minutes away";
        Facts f=new Facts();
        f.app="Instagram";f.name="Sam";f.goals="Read more.";f.window=10;
        f.now=java.time.ZonedDateTime.of(2026,1,7,11,12,0,0,java.time.ZoneId.of("UTC"));
        f.today=47;f.opens=14;f.gap=4;f.phone=190;f.yesterdayByNow=31;
        f.others.put("Reddit",new int[]{12,90});
        assert !f.describe().contains("full day"):"no week without data";
        f.week.add(new Facts.Day(f.now.toLocalDate().minusDays(1),70,20,300));
        f.week.add(new Facts.Day(f.now.toLocalDate().minusDays(2),50,11,200));
        String d=f.describe();
        for(String s:new String[]{"Name: Sam","Read more.","11:12 am, Wednesday 7 January","47 minutes, opened 14 times","4 minutes ago","Whole phone: 3h 10m",
            "The last 2 full days","Tuesday: Instagram 1h 10m in 20 opens, whole phone 5h 0m","Total Instagram: 2h 0m, daily average 1h 0m","Total Reddit: 1h 30m"})assert d.contains(s):s+" missing from\n"+d;
        f.timeUp=true;assert f.describe().contains("10-minute window just ran out")&&!f.describe().contains("ago");
        for(String s:f.backups())assert Character.isUpperCase(s.charAt(0))||Character.isDigit(s.charAt(0)):s;
        System.out.println("Roast context passed");
        assert Oauth.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk").equals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"):"RFC 7636 example";
        java.security.KeyPairGenerator pairs=java.security.KeyPairGenerator.getInstance("RSA");pairs.initialize(2048);
        java.security.KeyPair pair=pairs.generateKeyPair();
        String signing=Oauth.encode("{}".getBytes())+"."+Oauth.encode("{\"a\":1}".getBytes());
        java.security.Signature sig=java.security.Signature.getInstance("SHA256withRSA");
        sig.initSign(pair.getPrivate());sig.update(signing.getBytes());
        java.security.interfaces.RSAPublicKey pub=(java.security.interfaces.RSAPublicKey)pair.getPublic();
        String n=Oauth.encode(pub.getModulus().toByteArray()),e=Oauth.encode(pub.getPublicExponent().toByteArray()),jwt=signing+"."+Oauth.encode(sig.sign());
        assert Oauth.signed(jwt,n,e)&&!Oauth.signed(jwt.replaceFirst("\\.",".A"),n,e)&&!Oauth.signed("a.b",n,e);
        try(java.net.ServerSocket server=Oauth.listen()){
            String at="http://127.0.0.1:"+server.getLocalPort();
            int[] codes=new int[3];
            Thread browser=new Thread(()->{
                String[] paths={"/favicon.ico","/auth/callback?code=bad&state=wrong","/auth/callback?code=a%2Bb&state=right&client_id=oaiapp_1"};
                for(int k=0;k<3;k++)try{codes[k]=((java.net.HttpURLConnection)new java.net.URL(at+paths[k]).openConnection()).getResponseCode();}catch(java.io.IOException x){codes[k]=-1;}
            });
            browser.start();
            Map<String,String> got=Oauth.receive(server,"right",5000);browser.join();
            assert got.get("code").equals("a+b")&&got.get("client_id").equals("oaiapp_1");
            assert codes[0]==404&&codes[1]==404&&codes[2]==200:Arrays.toString(codes);
            try{Oauth.receive(server,"right",50);assert false;}catch(java.net.SocketTimeoutException expected){}
        }
        System.out.println("Sign-in checks passed");
    }
}
