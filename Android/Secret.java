package local.screenbreak.fresh;
import android.content.SharedPreferences;
import android.security.keystore.*;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
/** Keeps the ChatGPT sign-in and OpenRouter key encrypted with a key that never leaves the phone's keystore. */
final class Secret {
    private static SecretKey key() throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(store.getKey("roast",null)==null){
            KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder("roast",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            g.generateKey();
        }
        return (SecretKey)store.getKey("roast",null);
    }
    static boolean save(SharedPreferences p,String slot,String text){
        if(text.isEmpty()){p.edit().remove(slot).apply();return true;}
        try{
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());
            byte[] body=c.doFinal(text.getBytes(StandardCharsets.UTF_8));
            p.edit().putString(slot,Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(body,Base64.NO_WRAP)).apply();
            return true;
        }catch(Exception e){return false;}
    }
    static String read(SharedPreferences p,String slot){
        String[] s=p.getString(slot,"").split(":");
        if(s.length!=2)return "";
        try{
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(s[0],Base64.NO_WRAP)));
            return new String(c.doFinal(Base64.decode(s[1],Base64.NO_WRAP)),StandardCharsets.UTF_8);
        }catch(Exception e){return "";}
    }
}
