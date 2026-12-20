package local.screenbreak.fresh;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.*;
import android.net.Uri;
import android.os.Binder;
import java.time.LocalDate;

public final class Breaks extends ContentProvider {
    public boolean onCreate(){return true;}
    public Cursor query(Uri uri,String[] columns,String selection,String[] args,String order){
        Context context=getContext();
        byte[] digest=new byte[32];
        String hex="1c470cd80eb153ff82236fc6f6901156c22e929fba8a18dc911b644c654aec1d";
        for(int i=0;i<32;i++)digest[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);
        if(!"com.abs.lifejournal".equals(getCallingPackage()) ||
            !context.getPackageManager().hasSigningCertificate(Binder.getCallingUid(),digest,PackageManager.CERT_INPUT_SHA256))
            throw new SecurityException();
        SharedPreferences p=context.getSharedPreferences("local",0);
        MatrixCursor rows=new MatrixCursor(new String[]{"day","done","skipped","snoozed","streak"});
        if(p.getBoolean("journal",false)){
            long today=LocalDate.now().toEpochDay();
            for(long d=today;d>today-30;d--)
                rows.addRow(new Object[]{d,p.getInt("taken"+d,0),p.getInt("passed"+d,0),p.getInt("snoozed"+d,0),d==today?p.getInt("run",0):0});
        }
        return rows;
    }
    public String getType(Uri uri){return null;}
    public Uri insert(Uri uri,ContentValues v){throw new UnsupportedOperationException();}
    public int update(Uri uri,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    public int delete(Uri uri,String s,String[] a){throw new UnsupportedOperationException();}
}
