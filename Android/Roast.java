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
    static final String MODEL="anthropic/claude-haiku-5.5",GOALS="Reduce my screen time and live more meaningfully.";
    static final long WAIT=10000;
    private static final int REMEMBER=12;
    static final String SYSTEM="You write the one line someone reads while they wait to open an app they are trying to use less. They asked to be roasted so they stay accountable. "
        +"Sound like a sharp, funny friend who knows them, has seen the data and wants better for them.\n"
        +"Rules:\n"
        +"- Build it on one or two details from the data that say something true about this exact moment. Do not list statistics.\n"
        +"- Be aware of the time and day: what this hour is usually for and what they could be doing instead. Mention the clock only when it helps the joke.\n"
        +"- When you use a number, copy it exactly. Never calculate, estimate or invent one. Never invent facts about their life, plans or people.\n"
        +"- Roast the habit and the choice in front of them. Never their looks, health, relationships, money or worth.\n"
        +"- If they are doing better than usual, tease them but give them credit.\n"
        +"- Follow the angle you are given. Do not reuse the jokes, openings or sentence shapes of the recent roasts.\n"
        +"- One or two sentences, at most 32 words, plain text in everyday words. No hashtags, emoji, quotation marks or em dashes. Reply with the roast only.";
    private static final String[] ANGLES={
        "The time of day, and what this hour could be instead.",
        "The gap between their stated goals and what their thumb just did.",
        "How recently they were last here, or how often they come back.",
        "The pattern across the week: the worst day, the best day or the trend.",
        "Today against their usual day.",
        "What the week's total for this app could have been spent on.",
        "Deadpan mock praise, like an award or a performance review.",
        "A direct question they will not enjoy answering.",
        "The app itself, and how little is likely to have changed in there.",
        "The choice in the next ten seconds, and the version of them who closes it.",
        "Narrate the moment like a nature documentary or sports commentary.",
        "Their whole phone use today, with this app as the latest chapter."};
    private static final ExecutorService pool=Executors.newCachedThreadPool();
    private static final Random random=new Random();
    interface Done {void text(String roast,String problem);}
    interface Numbers {void ready(Facts facts);}
    static String name(Context c){
        SharedPreferences prefs=c.getSharedPreferences("local",0);
        if(prefs.contains("name"))return prefs.getString("name","");
        // A build can carry its owner's name without it being in the repository. See android.sh.
        try(BufferedReader in=new BufferedReader(new InputStreamReader(c.getAssets().open("name.txt"),StandardCharsets.UTF_8))){
            String s=in.readLine();return s==null?"":s.trim();
        }catch(IOException none){return "";}
    }
    /** Calls back once on the main thread, within WAIT, with an AI roast or a backup line and the reason. */
    static void get(Context c,String app,boolean timeUp,int continues,int streak,Numbers numbers,Done done){
        Handler main=new Handler(Looper.getMainLooper());
        SharedPreferences prefs=c.getSharedPreferences("local",0);
        boolean[] sent={false};
        Facts[] known={null};
        Runnable late=()->{if(!sent[0]){sent[0]=true;finish(prefs,done,null,known[0],"The AI took too long");}};
        main.postDelayed(late,WAIT);
        pool.execute(()->{
            String text=null,problem="";
            Facts[] read={null};
            try{
                Facts facts=read[0]=Usage.today(c,app,timeUp,continues,streak);
                main.post(()->{known[0]=facts;if(numbers!=null)numbers.ready(facts);});
                Usage.week(c,facts,app);
                String content=request(facts,angle(prefs),random.nextInt(5)<3,recent(prefs));
                String key=Secret.read(prefs,"aiKey");
                if(Chat.signedIn(prefs))text=tidy(Chat.ask(prefs,SYSTEM,content));
                else if(!key.isEmpty())text=tidy(ask(prefs,key,content));
                else problem=prefs.contains("chatgpt")?Chat.AGAIN:"Not signed in to ChatGPT";
            }catch(UnknownHostException e){problem="No internet connection";}
            catch(SocketTimeoutException e){problem="The AI took too long";}
            catch(Exception e){problem=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
            String result=text,why=problem;
            main.post(()->{
                if(sent[0])return;
                sent[0]=true;main.removeCallbacks(late);finish(prefs,done,result,read[0],why);
            });
        });
    }
    private static void finish(SharedPreferences prefs,Done done,String text,Facts facts,String problem){
        prefs.edit().putString("aiLast",problem).apply();
        List<String> recent=recent(prefs);
        if(text==null){
            List<String> lines=facts==null?new ArrayList<>(Collections.singleton("You know exactly how long you have been on this phone. So does it.")):facts.backups();
            Collections.shuffle(lines,random);
            text=lines.get(0);
            for(String s:lines)if(!recent.contains(s)){text=s;break;}
        }
        recent.add(text);
        while(recent.size()>REMEMBER)recent.remove(0);
        prefs.edit().putString("roasts",new JSONArray(recent).toString()).apply();
        done.text(text,problem);
    }
    private static List<String> recent(SharedPreferences prefs){
        List<String> out=new ArrayList<>();
        try{
            JSONArray a=new JSONArray(prefs.getString("roasts","[]"));
            for(int i=0;i<a.length();i++)out.add(a.getString(i));
        }catch(JSONException damaged){/* Start again. */}
        return out;
    }
    /** Every angle is used once, in random order, before any comes back. */
    private static String angle(SharedPreferences prefs){
        String left=prefs.getString("angles","");
        if(left.isEmpty()){
            List<String> all=new ArrayList<>();
            for(int i=0;i<ANGLES.length;i++)all.add(String.valueOf(i));
            Collections.shuffle(all,random);
            left=String.join(",",all);
        }
        String[] parts=left.split(",",2);
        prefs.edit().putString("angles",parts.length>1?parts[1]:"").apply();
        int i=Integer.parseInt(parts[0]);
        return ANGLES[i<ANGLES.length?i:0];
    }
    static String request(Facts facts,String angle,boolean named,List<String> recent){
        return facts.describe()+"\n\nAngle for this one: "+angle
            +(facts.name.isEmpty()?"":named?"\nUse their name.":"\nDo not use their name this time.")
            +(recent.isEmpty()?"":"\n\nRecent roasts, do not repeat:\n- "+String.join("\n- ",recent));
    }
    private static String tidy(String text) throws IOException {
        text=text.trim().replaceAll("\\s*\u2014\\s*",", ").replaceAll("\\s+"," ");
        if(text.length()>1&&text.startsWith("\"")&&text.endsWith("\""))text=text.substring(1,text.length()-1);
        if(text.isEmpty())throw new IOException("The model sent no roast");
        if(!text.matches(".*[.!?\u2026][\"')]?"))throw new IOException("The model sent half a roast");
        return text.length()>280?text.substring(0,text.lastIndexOf(' ',280))+"…":text;
    }
    private static String ask(SharedPreferences prefs,String key,String content) throws Exception {
        JSONObject body=new JSONObject().put("model",prefs.getString("aiModel",MODEL)).put("max_tokens",200)
            .put("reasoning",new JSONObject().put("enabled",false))
            .put("messages",new JSONArray()
                .put(new JSONObject().put("role","system").put("content",SYSTEM))
                .put(new JSONObject().put("role","user").put("content",content)));
        HttpURLConnection c=(HttpURLConnection)new URL("https://openrouter.ai/api/v1/chat/completions").openConnection();
        try{
            c.setConnectTimeout(3000);c.setReadTimeout(7000);c.setDoOutput(true);
            c.setRequestProperty("Authorization","Bearer "+key);
            c.setRequestProperty("Content-Type","application/json");
            try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            int code=c.getResponseCode();
            if(code!=200)throw new IOException(code==401?"OpenRouter rejected the key":code==402?"OpenRouter is out of credit"
                :code==404||code==400?"OpenRouter could not use that model":code==429?"OpenRouter is rate limiting":"OpenRouter error "+code);
            StringBuilder s=new StringBuilder();
            try(BufferedReader in=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){
                for(String line;(line=in.readLine())!=null;)s.append(line);
            }
            JSONArray choices=new JSONObject(s.toString()).optJSONArray("choices");
            JSONObject message=choices==null||choices.length()==0?null:choices.getJSONObject(0).optJSONObject("message");
            return message==null||message.isNull("content")?"":message.optString("content");
        }finally{c.disconnect();}
    }
}
