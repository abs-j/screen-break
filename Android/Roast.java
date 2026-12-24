package local.screenbreak.fresh;
import android.content.*;
import android.os.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
final class Roast {
    static final String MODEL="anthropic/claude-haiku-5.5";
    static final long WAIT=6000;
    private static final String SYSTEM="You write one short roast shown while someone waits to open an app they are trying to use less. They asked for this to hold them accountable. "
        +"Be sharp, funny and specific, like a friend who has seen the data. Use at least one exact number from the data and never invent or miscalculate one. "
        +"Roast the habit and the choice in front of them, never their looks, health, relationships, money or worth. "
        +"If the numbers are low or better than yesterday, tease them but admit it. "
        +"At most 30 words, one or two sentences, plain text. No hashtags, emoji, quotation marks or em dashes. Reply with the roast only.";
    private static final ExecutorService pool=Executors.newCachedThreadPool();
    private static final Random random=new Random();
    private static final Deque<String> recent=new ArrayDeque<>();
    interface Done {void text(String roast,String problem);}
    interface Numbers {void ready(Usage.Facts facts);}
    /** Calls back once on the main thread, within WAIT, with an AI roast or one built from the same numbers. */
    static void get(Context c,String app,boolean timeUp,int continues,int streak,Numbers numbers,Done done){
        Handler main=new Handler(Looper.getMainLooper());
        SharedPreferences prefs=c.getSharedPreferences("local",0);
        boolean[] sent={false};
        Usage.Facts[] known={null};
        Runnable late=()->{if(!sent[0]){sent[0]=true;done.text(local(known[0]),"OpenRouter took too long");}};
        main.postDelayed(late,WAIT);
        pool.execute(()->{
            String text=null,problem="";
            Usage.Facts facts=null;
            try{
                facts=Usage.facts(c,app,timeUp,continues,streak);
                Usage.Facts ready=facts;
                main.post(()->{known[0]=ready;if(numbers!=null)numbers.ready(ready);});
                String key=Secret.read(prefs);
                if(key.isEmpty())problem="No OpenRouter key saved";
                else text=ask(key,prefs.getString("aiModel",MODEL),facts.describe());
            }catch(Exception e){problem=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
            String result=text==null?local(facts):text,why=problem;
            main.post(()->{
                if(sent[0])return;
                sent[0]=true;main.removeCallbacks(late);done.text(result,why);
            });
        });
    }
    private static String ask(String key,String model,String facts) throws Exception {
        String avoid;
        synchronized(recent){avoid=recent.isEmpty()?"":"\n\nTake a different angle from these recent ones:\n"+String.join("\n",recent);}
        JSONObject body=new JSONObject().put("model",model).put("max_tokens",200)
            .put("reasoning",new JSONObject().put("enabled",false))
            .put("messages",new JSONArray()
                .put(new JSONObject().put("role","system").put("content",SYSTEM))
                .put(new JSONObject().put("role","user").put("content",facts+avoid)));
        HttpURLConnection c=(HttpURLConnection)new URL("https://openrouter.ai/api/v1/chat/completions").openConnection();
        try{
            c.setConnectTimeout(3000);c.setReadTimeout(6000);c.setDoOutput(true);
            c.setRequestProperty("Authorization","Bearer "+key);
            c.setRequestProperty("Content-Type","application/json");
            try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            int code=c.getResponseCode();
            if(code!=200)throw new IOException(code==401?"OpenRouter rejected the key":code==402?"OpenRouter is out of credit":"OpenRouter error "+code);
            StringBuilder s=new StringBuilder();
            try(BufferedReader in=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){
                for(String line;(line=in.readLine())!=null;)s.append(line);
            }
            JSONObject root=new JSONObject(s.toString());
            JSONArray choices=root.optJSONArray("choices");
            JSONObject message=choices==null||choices.length()==0?null:choices.getJSONObject(0).optJSONObject("message");
            String text=message==null||message.isNull("content")?"":message.optString("content").trim().replace("\u2014",", ").replaceAll("\\s+"," ");
            if(text.isEmpty())throw new IOException("The model sent no roast");
            if(text.length()>260)text=text.substring(0,text.lastIndexOf(' ',260))+"…";
            synchronized(recent){recent.addLast(text);if(recent.size()>3)recent.removeFirst();}
            return text;
        }finally{c.disconnect();}
    }
    static String many(int n,String unit){return n+" "+unit+(n==1?"":"s");}
    static String local(Usage.Facts f){
        if(f==null)return "You know exactly how long you have been on this phone. So does it.";
        List<String> s=new ArrayList<>();
        if(f.timeUp){
            s.add("Window "+Math.max(1,f.continues)+" of "+f.app+" today is done. Name one thing you saw that you will remember tomorrow.");
            s.add(many(f.today,"minute")+" of "+f.app+" today. The feed has no ending, so you will have to be the ending.");
            if(f.streak>1)s.add("You have walked away "+f.streak+" times in a row. Throwing that out for more "+f.app+" would be a bold trade.");
        }else{
            if(f.opens>1)s.add("Open number "+f.opens+" of "+f.app+" today. It did not get better since number "+(f.opens-1)+".");
            else s.add("First "+f.app+" open of the day. You could also make it the last.");
            if(f.today>0)s.add("You already gave "+f.app+" "+many(f.today,"minute")+" today. It has not said thank you once.");
            if(f.today>f.yesterdayByNow&&f.yesterdayByNow>0)s.add("By this time yesterday: "+many(f.yesterdayByNow,"minute")+" of "+f.app+". Today: "+f.today+". Wrong direction, great commitment.");
            if(f.yesterday>=20)s.add("Yesterday "+f.app+" took "+many(f.yesterday,"minute")+". Quick, tell me what you got for it.");
        }
        if(f.phone>=60)s.add(f.phone/60+"h "+f.phone%60+"m on this phone today and you still think "+f.app+" is the missing piece.");
        return s.get(random.nextInt(s.size()));
    }
}
