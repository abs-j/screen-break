package local.screenbreak.fresh;
import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.RSAPublicKeySpec;
import java.util.*;
/** The parts of sign-in that need no Android classes, so the tests can run them. */
final class Oauth {
    static final String PATH="/auth/callback";
    static String token(int bytes){
        byte[] b=new byte[bytes];new SecureRandom().nextBytes(b);return encode(b);
    }
    static String encode(byte[] b){return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
    static byte[] decode(String s){return Base64.getUrlDecoder().decode(s);}
    static String challenge(String verifier) throws GeneralSecurityException {
        return encode(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
    }
    static String form(String... pairs){
        StringBuilder s=new StringBuilder();
        try{
            for(int i=0;i<pairs.length;i+=2)s.append(i>0?"&":"").append(pairs[i]).append('=').append(URLEncoder.encode(pairs[i+1],"UTF-8"));
        }catch(UnsupportedEncodingException impossible){throw new IllegalStateException(impossible);}
        return s.toString();
    }
    static Map<String,String> query(String s) throws UnsupportedEncodingException {
        Map<String,String> out=new HashMap<>();
        for(String part:s.split("&")){
            int i=part.indexOf('=');
            if(i>0)out.put(URLDecoder.decode(part.substring(0,i),"UTF-8"),URLDecoder.decode(part.substring(i+1),"UTF-8"));
        }
        return out;
    }
    /** Checks an RS256 signature. The caller still has to check the claims. */
    static boolean signed(String jwt,String n,String e) throws GeneralSecurityException {
        String[] p=jwt.split("\\.");
        if(p.length!=3)return false;
        PublicKey key=KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(new BigInteger(1,decode(n)),new BigInteger(1,decode(e))));
        Signature s=Signature.getInstance("SHA256withRSA");
        s.initVerify(key);s.update((p[0]+"."+p[1]).getBytes(StandardCharsets.US_ASCII));
        return s.verify(decode(p[2]));
    }
    static ServerSocket listen() throws IOException {
        InetAddress here=InetAddress.getByAddress(new byte[]{127,0,0,1});
        try{return new ServerSocket(1455,4,here);}catch(BindException busy){return new ServerSocket(0,4,here);}
    }
    /** Waits for the browser to come back with our state. Anything else that connects is turned away. */
    static Map<String,String> receive(ServerSocket server,String state,long ms) throws IOException {
        long end=System.nanoTime()+ms*1000000;
        while(true){
            long left=(end-System.nanoTime())/1000000;
            if(left<=0)throw new SocketTimeoutException();
            server.setSoTimeout((int)left);
            try(Socket s=server.accept()){
                s.setSoTimeout(3000);
                String line=new BufferedReader(new InputStreamReader(s.getInputStream(),StandardCharsets.US_ASCII)).readLine();
                String[] parts=line==null?new String[0]:line.split(" ");
                boolean ours=parts.length>1&&parts[0].equals("GET")&&parts[1].startsWith(PATH+"?");
                Map<String,String> q=ours?query(parts[1].substring(PATH.length()+1)):new HashMap<>();
                ours=ours&&state.equals(q.get("state"));
                String body="<!doctype html><meta name=viewport content='width=device-width'><title>ScreenBreak</title><body style='background:#2b2a6b;color:#e8e6ff;font:500 22px sans-serif;padding:60px 26px'>"
                    +(!ours?"This page is not part of a sign-in.":q.containsKey("code")?"Almost done. Go back to ScreenBreak to finish.":"Sign-in was cancelled. You can go back to ScreenBreak.");
                byte[] b=body.getBytes(StandardCharsets.UTF_8);
                OutputStream out=s.getOutputStream();
                out.write(("HTTP/1.1 "+(ours?"200 OK":"404 Not Found")+"\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nContent-Length: "+b.length+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                out.write(b);out.flush();
                if(ours)return q;
            }catch(SocketTimeoutException slow){/* The loop checks whether time is up. */}
            catch(IllegalArgumentException malformed){/* Not our browser. */}
        }
    }
}
