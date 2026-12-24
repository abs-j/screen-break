package local.screenbreak.fresh;
import android.content.*;
import android.provider.Settings;
public class Boot extends BroadcastReceiver {
    public void onReceive(Context context,Intent intent){
        Guard.start(context);
        if(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
            && context.getSharedPreferences("local",0).getBoolean("boot",false)
            && Settings.canDrawOverlays(context)){
            try{context.startForegroundService(new Intent(context,Rest.class).setAction("run"));}
            catch(IllegalStateException | SecurityException unavailable){/* Resume from Home on restricted devices. */}
        }
    }
}
