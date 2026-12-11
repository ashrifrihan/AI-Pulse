package lk.aipulse;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;
import android.widget.*;
import org.json.JSONObject;
import java.net.URL;
import java.net.HttpURLConnection;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/** User-initiated device authorization via the private, explicitly enabled companion. */
final class ProviderLogin {
    private static final String VERIFY="https://auth.openai.com/codex/device";
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final MainActivity a;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private AlertDialog dialog; private TextView status,code; private Button start,copy,open,cancel;
    private boolean closed,busy; private String userCode="",base,token;
    private final Runnable poll=()->request("/codex/login",false);
    ProviderLogin(MainActivity a){this.a=a;}
    void show(){
        if(!Store.configured(a)){a.connect();return;}
        base=Store.prefs(a).getString("url","");token=Store.prefs(a).getString("token","");
        LinearLayout l=a.column();l.setPadding(a.dp(20),a.dp(12),a.dp(20),a.dp(12));
        l.addView(a.label("Connect your own ChatGPT account using the official Codex device flow. The paired computer handles authentication. Only approve a code you requested yourself. No password or provider token is stored by AI Pulse.",14,0xffaab4c4,false));
        status=a.label("Checking companion...",15,0xfff1f4f9,true);l.addView(status);code=a.label("",26,0xff78dbb5,true);code.setTextIsSelectable(true);l.addView(code);
        start=a.button("Start Codex sign-in",()->request("/codex/login/start",true));l.addView(start);
        copy=a.button("Copy my device code",()->{if(!userCode.isEmpty()){ClipboardManager cm=(ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);cm.setPrimaryClip(ClipData.newPlainText("Codex device code",userCode));}});l.addView(copy);
        open=a.button("Open official authorization page",()->{if(!userCode.isEmpty())a.openOfficial(VERIFY);});l.addView(open);
        cancel=a.button("Cancel pending sign-in",()->request("/codex/login/cancel",true));l.addView(cancel);
        ScrollView scroll=new ScrollView(a);scroll.addView(l);dialog=new AlertDialog.Builder(a).setTitle("Codex account connection").setView(scroll).setPositiveButton("Close",null).create();
        dialog.setOnDismissListener(d->{closed=true;handler.removeCallbacks(poll);userCode="";});dialog.show();dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);controls(false,false,false);request("/codex/login",false);
    }
    private void controls(boolean mayStart,boolean pending,boolean active){start.setEnabled(mayStart&&!busy);copy.setEnabled(pending&&!busy);open.setEnabled(pending&&!busy);cancel.setEnabled(active&&!busy);}
    private void request(String path,boolean post){
        if(closed||busy)return;handler.removeCallbacks(poll);busy=true;controls(false,false,false);
        IO.execute(()->{JSONObject value=null;try{value=call(base,token,path,post);}catch(Exception ignored){}final JSONObject response=value;handler.post(()->{busy=false;if(closed||a.isDestroyed()||!dialog.isShowing())return;if(!base.equals(Store.prefs(a).getString("url",""))||!token.equals(Store.prefs(a).getString("token",""))){dialog.dismiss();return;}render(response);});});
    }
    private void render(JSONObject data){
        userCode="";code.setText("");String state=data==null?"unavailable":data.optString("state","error");boolean mayStart=false,pending=false,active=false;
        switch(state){
            case "idle":status.setText("Ready. Start when you want to connect your own account.");mayStart=true;break;
            case "disabled":status.setText("Sign-in is disabled on the computer. Start the companion with --allow-codex-login to enable it.");break;
            case "starting":status.setText("Preparing the official device authorization...");active=true;break;
            case "pending":String v=data.optString("user_code","");if(VERIFY.equals(data.optString("verification_url"))&&v.matches("[A-Z0-9-]{4,32}")){userCode=v;code.setText(v);status.setText("Enter this code on the official page. Waiting for your approval...");pending=true;active=true;}else{status.setText("Invalid authorization response. Cancel and try again.");active=true;}break;
            case "connected":case "already_connected":status.setText("ChatGPT login detected on the paired computer. Refreshing your usage...");SyncJob.now(a);mayStart=true;break;
            case "other_auth":status.setText("Codex is using another authentication method. AI Pulse will not replace it. Manage authentication on your computer.");break;
            case "cancelled":case "expired":status.setText("Sign-in ended. Start again if needed.");mayStart=true;break;
            case "unavailable":status.setText("Companion unavailable or outdated. Use version 4 and check the connection.");mayStart=true;break;
            default:status.setText("Sign-in failed. Check the Codex CLI and device authorization setting on your account.");mayStart=true;
        }
        controls(mayStart,pending,active);if(active)handler.postDelayed(poll,2500);
    }
    private static JSONObject call(String base,String token,String path,boolean post) throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(Store.endpoint(base)+path).openConnection();
        try{c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(12000);c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Accept","application/json");if(post){c.setRequestMethod("POST");c.setDoOutput(true);c.setFixedLengthStreamingMode(0);c.getOutputStream().close();}if(c.getResponseCode()!=200)throw new Exception("Connection failed");ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] b=new byte[1024];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>8192)throw new Exception("Response too large");}}return new JSONObject(out.toString(StandardCharsets.UTF_8.name()));}finally{c.disconnect();}
    }
}
