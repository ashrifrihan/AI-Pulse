package lk.aipulse;
import android.app.*;
import android.content.*;
import android.os.Build;
import org.json.JSONObject;
final class Alerts {
 static void check(Context c){
  if(!Store.prefs(c).getBoolean("alerts",false))return;
  if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
  NotificationManager m=c.getSystemService(NotificationManager.class);m.createNotificationChannel(new NotificationChannel("limits","Usage limits",NotificationManager.IMPORTANCE_DEFAULT));
  int near=0;for(JSONObject a:Store.accounts(c)){for(String key:new String[]{"session","weekly"}){JSONObject w=Store.window(a,key);int left=Store.left(w);if(!Store.windowFresh(a,w)||left<0||left>20)continue;String signature="alert_"+a.optString("id",Store.name(a))+"_"+key;long reset=w.optLong("reset",0);if(reset<=0)continue;int threshold=left==0?3:left<=10?2:1;String value=reset+":"+threshold;if(!value.equals(Store.prefs(c).getString(signature,""))){Store.prefs(c).edit().putString(signature,value).apply();near++;}}}
  if(near>0){PendingIntent open=PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);m.notify(71,new Notification.Builder(c,"limits").setSmallIcon(R.drawable.ic_pulse).setContentTitle("AI Pulse usage warning").setContentText(near+" usage windows have 20% or less remaining.").setContentIntent(open).setAutoCancel(true).build());}
 }
}
