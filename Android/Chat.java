package local.screenbreak.fresh;
import android.content.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
/** Sign in with ChatGPT and requests that use the owner's plan. See developers.openai.com/siwc/token-sharing-open-source. */
final class Chat {
    private static final String ISSUER="https://auth.openai.com",TOKENS=ISSUER+"/api/accounts/oauth/token",API="https://api.openai.com/v1",
        USE="chatgpt.tokens.use.direct",SCOPE="openid profile email offline_access resource.invoke "+USE,SLOT="chatgpt";
    static final String AGAIN="Sign in to ChatGPT again";
    /** True while the browser is open, so Guard keeps this process awake for the reply. */
    static volatile boolean waiting;
    private static ServerSocket server;
    interface Done {void result(String problem);}

    static boolean signedIn(SharedPreferences p){return p.contains("chatEmail");}
    private static JSONObject load(SharedPreferences p) throws JSONException {
        String s=Secret.read(p,SLOT);return s.isEmpty()?new JSONObject():new JSONObject(s);
    }
    private static void store(SharedPreferences p,JSONObject o) throws IOException {
        if(!Secret.save(p,SLOT,o.toString()))throw new IOException("The sign-in could not be stored");
    }
    static void signIn(Context c,Done done){
        SharedPreferences p=c.getSharedPreferences("local",0);
        Handler main=new Handler(Looper.getMainLooper());
        cancel();
        new Thread(()->{
            String problem="";
            ServerSocket mine=null;
            try{
                JSONObject saved=load(p);
                if(!saved.has("host")){saved.put("host","urn:uuid:"+UUID.randomUUID());store(p,saved);}
                mine=server=Oauth.listen();
                waiting=true;
                c.startForegroundService(new Intent(c,Guard.class).setAction("signin"));
                String state=Oauth.token(24),nonce=Oauth.token(24),verifier=Oauth.token(48),known=saved.optString("client");
                String back="http://127.0.0.1:"+mine.getLocalPort()+Oauth.PATH;
                List<String> q=new ArrayList<>(Arrays.asList("client_id",known.isEmpty()?"dynamic_agent_client":known,"ext_agent_host_id",saved.getString("host"),
                    "response_type","code","redirect_uri",back,"scope",SCOPE,"resource",API,"state",state,"nonce",nonce,
                    "code_challenge_method","S256","code_challenge",Oauth.challenge(verifier)));
                if(known.isEmpty())q.addAll(Arrays.asList("agent_name_hint","ScreenBreak"));
                else if(saved.has("email"))q.addAll(Arrays.asList("login_hint",saved.getString("email")));
                String url=ISSUER+"/api/accounts/authorize?"+Oauth.form(q.toArray(new String[0]));
                main.post(()->browse(c,url));
                Map<String,String> reply=Oauth.receive(mine,state,300000);
                if(reply.containsKey("error"))throw new IOException(reply.get("error").equals("access_denied")?"Sign-in was cancelled":"ChatGPT sign-in failed: "+reply.get("error"));
                if(reply.containsKey("iss")&&!ISSUER.equals(reply.get("iss")))throw new IOException("The sign-in reply was not from OpenAI");
                String client=reply.getOrDefault("client_id",known);
                if(client.isEmpty()||client.equals("dynamic_agent_client")||!reply.containsKey("code"))throw new IOException("ChatGPT did not finish the sign-in");
                if(!known.isEmpty()&&!client.equals(known))throw new IOException("ChatGPT returned a different registration");
                JSONObject t=post(TOKENS,Oauth.form("grant_type","authorization_code","client_id",client,"code",reply.get("code"),"code_verifier",verifier,"redirect_uri",back,"resource",API));
                JSONObject who=verify(t.getString("id_token"),client,nonce);
                if(saved.has("sub")&&!saved.getString("sub").equals(who.getString("sub")))throw new IOException("That is a different ChatGPT account. Sign out and forget the old one first");
                if(!Arrays.asList(t.optString("scope").split(" ")).contains(USE))throw new IOException("ChatGPT plan use was not allowed. Sign in again and allow it");
                saved.put("client",client).put("sub",who.getString("sub")).put("email",who.optString("email","your account"));
                keep(saved,t);store(p,saved);
                p.edit().putString("chatEmail",saved.getString("email")).remove("chatModel").apply();
                models(p,saved.getString("access"));
            }catch(SocketTimeoutException e){problem="Sign-in timed out";}
            catch(UnknownHostException e){problem="No connection to ChatGPT";}
            catch(SocketException e){problem=mine!=null&&mine.isClosed()?null:"No connection to ChatGPT";}
            catch(Exception e){problem=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
            finally{
                if(mine!=null)try{mine.close();}catch(IOException ignored){}
                if(server==mine){server=null;waiting=false;}
            }
            String result=problem;
            if(result!=null)main.post(()->done.result(result));
        }).start();
    }
    static void cancel(){
        ServerSocket s=server;
        if(s!=null)try{s.close();}catch(IOException ignored){}
    }
    /** OpenAI asks for the browser even when the ChatGPT app is installed. */
    private static void browse(Context c,String url){
        Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        i.setSelector(new Intent(Intent.ACTION_VIEW,Uri.fromParts("http","",null)).addCategory(Intent.CATEGORY_BROWSABLE));
        try{c.startActivity(i);}
        catch(ActivityNotFoundException e){
            i.setSelector(null);
            try{c.startActivity(i);}catch(ActivityNotFoundException none){cancel();android.widget.Toast.makeText(c,"No browser found to sign in with",android.widget.Toast.LENGTH_LONG).show();}
        }
    }
    private static JSONObject verify(String jwt,String client,String nonce) throws Exception {
        String[] parts=jwt.split("\\.");
        JSONObject head=new JSONObject(new String(Oauth.decode(parts[0]),StandardCharsets.UTF_8)),body=new JSONObject(new String(Oauth.decode(parts[1]),StandardCharsets.UTF_8));
        boolean good=false;
        JSONArray keys=new JSONObject(read(open(ISSUER+"/.well-known/jwks.json",null))).getJSONArray("keys");
        for(int i=0;i<keys.length();i++){
            JSONObject k=keys.getJSONObject(i);
            if("RS256".equals(head.optString("alg"))&&"RSA".equals(k.optString("kty"))&&k.optString("kid").equals(head.optString("kid")))good=Oauth.signed(jwt,k.getString("n"),k.getString("e"));
        }
        Object aud=body.get("aud");
        boolean ours=client.equals(aud);
        if(aud instanceof JSONArray)for(int i=0;i<((JSONArray)aud).length();i++)ours|=client.equals(((JSONArray)aud).get(i));
        if(!good||!ours||!ISSUER.equals(body.optString("iss"))||!nonce.equals(body.optString("nonce"))||body.getLong("exp")<System.currentTimeMillis()/1000-60)
            throw new IOException("ChatGPT's identity check failed");
        return body;
    }
    private static void keep(JSONObject saved,JSONObject t) throws JSONException {
        saved.put("access",t.getString("access_token")).put("expires",System.currentTimeMillis()+t.optLong("expires_in",3600)*1000);
        if(!t.optString("refresh_token").isEmpty())saved.put("refresh",t.getString("refresh_token"));
    }
    /** One refresh at a time, because each refresh token works once. */
    private static synchronized String access(SharedPreferences p) throws Exception {
        JSONObject saved=load(p);
        if(!saved.has("access")){p.edit().remove("chatEmail").apply();throw new IOException(AGAIN);}
        if(saved.getLong("expires")-System.currentTimeMillis()>120000)return saved.getString("access");
        try{keep(saved,post(TOKENS,Oauth.form("grant_type","refresh_token","client_id",saved.getString("client"),"refresh_token",saved.optString("refresh"),"resource",API)));}
        catch(Refused e){
            if(Arrays.asList("invalid_grant","invalid_refresh_token","token_expired","refresh_token_expired","refresh_token_invalidated","refresh_token_reused").contains(e.code)){forget(p,saved);throw new IOException(AGAIN);}
            throw e;
        }
        store(p,saved);
        return saved.getString("access");
    }
    private static void forget(SharedPreferences p,JSONObject saved) throws IOException {
        saved.remove("access");saved.remove("refresh");saved.remove("expires");
        store(p,saved);p.edit().remove("chatEmail").apply();
    }
    /** Clears this phone straight away, then ends the session at OpenAI. */
    static void signOut(Context c,boolean everything,Done done){
        SharedPreferences p=c.getSharedPreferences("local",0);
        Handler main=new Handler(Looper.getMainLooper());
        new Thread(()->{
            String problem="";
            synchronized(Chat.class){
                try{
                    JSONObject saved=load(p);
                    String refresh=saved.optString("refresh"),client=saved.optString("client");
                    if(everything){for(String k:new String[]{"client","sub","email"})saved.remove(k);}
                    forget(p,saved);
                    if(!refresh.isEmpty())post(ISSUER+"/api/accounts/oauth/revoke",Oauth.form("token",refresh,"token_type_hint","refresh_token","client_id",client));
                }catch(Exception e){problem="Signed out here, but OpenAI did not confirm. You can disconnect ScreenBreak in ChatGPT settings.";}
            }
            String result=problem;
            main.post(()->done.result(result));
        }).start();
    }
    /** Saves the models this plan offers and picks the newest Sol, which wrote the best roasts, unless the owner has chosen. */
    private static void models(SharedPreferences p,String access) throws Exception {
        JSONArray all=new JSONObject(read(open(API+"/models",access))).getJSONArray("models"),shown=new JSONArray();
        int pick=0;
        boolean found=false;
        for(int i=0;i<all.length();i++){
            JSONObject m=all.getJSONObject(i);
            if(!"list".equals(m.optString("visibility")))continue;
            String slug=m.getString("slug"),effort="";
            JSONArray levels=m.optJSONArray("supported_reasoning_levels");
            for(String want:new String[]{"low","minimal","none"})for(int j=0;levels!=null&&j<levels.length();j++){
                JSONObject level=levels.optJSONObject(j);
                if(want.equals(level==null?levels.optString(j):level.optString("effort")))effort=want;
            }
            if(!found&&slug.endsWith("-sol")){found=true;pick=shown.length();}
            shown.put(new JSONObject().put("slug",slug).put("name",m.optString("display_name",slug)).put("effort",effort));
        }
        if(shown.length()==0)throw new IOException("Your ChatGPT plan offers no models here");
        p.edit().putString("chatModels",shown.toString()).putString("chatModel",shown.getJSONObject(pick).toString()).apply();
    }
    static String modelName(SharedPreferences p){
        try{return new JSONObject(p.getString("chatModel","{}")).optString("name","chosen on first use");}catch(JSONException e){return "chosen on first use";}
    }
    static String ask(SharedPreferences p,String system,String content) throws Exception {
        String access=access(p);
        if(!p.contains("chatModel"))models(p,access);
        JSONObject model=new JSONObject(p.getString("chatModel","{}"));
        JSONObject body=new JSONObject().put("model",model.getString("slug")).put("instructions",system).put("store",false).put("stream",true)
            .put("input",new JSONArray().put(new JSONObject().put("role","user").put("content",content)));
        if(!model.optString("effort").isEmpty())body.put("reasoning",new JSONObject().put("effort",model.getString("effort")));
        HttpURLConnection c=open(API+"/responses",access);
        try{
            send(c,"application/json",body.toString());
            int code=c.getResponseCode();
            if(code!=200){
                Refused e=refusal(c,code);
                if(code==400||code==404)p.edit().remove("chatModel").apply();
                throw code==401?new IOException(AGAIN):new IOException(explain(e.code,code));
            }
            StringBuilder text=new StringBuilder();
            try(BufferedReader in=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){
                for(String line;(line=in.readLine())!=null;){
                    if(!line.startsWith("data:")||line.contains("[DONE]"))continue;
                    JSONObject e=new JSONObject(line.substring(5));
                    String type=e.optString("type");
                    if(type.equals("response.output_text.delta"))text.append(e.optString("delta"));
                    else if(type.equals("response.completed"))return text.toString();
                    else if(type.equals("response.failed")||type.equals("error")){
                        JSONObject r=e.optJSONObject("response"),x=(r==null?e:r).optJSONObject("error");
                        throw new IOException(explain(x==null?e.optString("code"):x.optString("code"),0));
                    }else if(type.equals("response.incomplete"))break;
                }
            }
            throw new IOException("ChatGPT stopped partway");
        }finally{c.disconnect();}
    }
    private static String explain(String code,int status){
        if(code.equals("subscription_sharing_usage_limit_exceeded"))return "ChatGPT usage limit reached. Check Usage in ChatGPT settings";
        if(code.equals("subscription_sharing_user_not_eligible"))return "This ChatGPT plan cannot be used in other apps";
        if(code.startsWith("chatpass_v2"))return AGAIN;
        return "ChatGPT error "+(code.isEmpty()?status:code);
    }
    private static final class Refused extends IOException {
        final String code;
        Refused(String code,int status){super("ChatGPT error "+(code.isEmpty()?status:code));this.code=code;}
    }
    private static Refused refusal(HttpURLConnection c,int status){
        String code="";
        try{
            InputStream in=c.getErrorStream();
            JSONObject o=new JSONObject(in==null?"{}":read(in));
            JSONObject e=o.optJSONObject("error");
            code=e==null?o.optString("error"):e.isNull("code")?"":e.optString("code");
        }catch(IOException | JSONException unreadable){/* The status is all there is. */}
        return new Refused(code,status);
    }
    private static HttpURLConnection open(String url,String access) throws IOException {
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setConnectTimeout(5000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(false);
        if(access!=null)c.setRequestProperty("Authorization","Bearer "+access);
        return c;
    }
    private static void send(HttpURLConnection c,String type,String body) throws IOException {
        c.setDoOutput(true);c.setRequestProperty("Content-Type",type);
        try(OutputStream out=c.getOutputStream()){out.write(body.getBytes(StandardCharsets.UTF_8));}
    }
    private static String read(HttpURLConnection c) throws IOException {
        try{
            int code=c.getResponseCode();
            if(code!=200)throw refusal(c,code);
            return read(c.getInputStream());
        }finally{c.disconnect();}
    }
    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] b=new byte[8192];
        for(int n;(n=in.read(b))>0;)out.write(b,0,n);
        return new String(out.toByteArray(),StandardCharsets.UTF_8);
    }
    private static JSONObject post(String url,String form) throws IOException,JSONException {
        HttpURLConnection c=open(url,null);
        send(c,"application/x-www-form-urlencoded",form);
        String s=read(c);
        return s.trim().isEmpty()?new JSONObject():new JSONObject(s);
    }
}
