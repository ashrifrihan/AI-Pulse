package lk.aipulse;
import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.net.URL;
import java.net.HttpURLConnection;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import android.text.format.DateFormat;

final class Store {
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("pulse",Context.MODE_PRIVATE);}
    static JSONObject data(Context c){try{return new JSONObject(prefs(c).getString("data","{}"));}catch(Exception e){return new JSONObject();}}
    static boolean configured(Context c){return !prefs(c).getString("url","").isEmpty()&&!prefs(c).getString("token","").isEmpty();}
    static String endpoint(String value) throws Exception {
        URL u = new URL(value.trim());
        if(!"https".equalsIgnoreCase(u.getProtocol())||u.getHost().isEmpty()||u.getUserInfo()!=null||u.getQuery()!=null||u.getRef()!=null) throw new Exception("Enter a private HTTPS URL without credentials or query.");
        return u.toString().replaceAll("/+$","");
    }
    static void fetch(Context c) throws Exception {
        SharedPreferences p=prefs(c);
        String base=endpoint(p.getString("url","")); String token=p.getString("token","");
        HttpURLConnection conn=(HttpURLConnection)new URL(base+"/usage").openConnection();
        try {
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(8000);conn.setReadTimeout(12000);
            conn.setRequestProperty("Authorization","Bearer "+token);conn.setRequestProperty("Accept","application/json");
            int code=conn.getResponseCode(); if(code!=200)throw new Exception("Companion returned HTTP "+code);
            ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=conn.getInputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>65536)throw new Exception("Response too large");}}
            JSONObject result=new JSONObject(out.toString(StandardCharsets.UTF_8.name()));
            if(result.optInt("schema")!=1 && result.optInt("schema")!=2)throw new Exception("Unsupported companion response");
            // Avoid writing results from a previous connection after settings change.
            synchronized(Store.class){if(base.equals(p.getString("url",""))&&token.equals(p.getString("token",""))){p.edit().putString("data",result.toString()).putLong("last_sync",System.currentTimeMillis()).remove("error").apply();History.record(c);}}
        }finally{conn.disconnect();}
    }
    static java.util.ArrayList<JSONObject> accounts(Context c){
        JSONObject d=data(c);java.util.ArrayList<JSONObject> list=new java.util.ArrayList<>();org.json.JSONArray a=d.optJSONArray("accounts");
        if(a!=null){for(int i=0;i<a.length()&&i<60;i++){JSONObject x=a.optJSONObject(i);if(x!=null && ("claude".equals(x.optString("provider"))||"codex".equals(x.optString("provider"))))list.add(x);}}
        else for(String key:new String[]{"claude","codex"}){JSONObject x=d.optJSONObject(key);if(x!=null)try{x.put("provider",key).put("id",key+"-default").put("label",key.equals("claude")?"Claude":"Codex");list.add(x);}catch(Exception ignored){}}
        return list;
    }
    static String id(JSONObject a){return a.optString("id","");}
    static String name(JSONObject a){return "claude".equals(a.optString("provider"))?"Claude":"Codex";}
    static String alias(JSONObject a){return a.optString("label",name(a));}
    static String email(Context c,JSONObject a){return prefs(c).getString("google_"+id(a),"");}
    static String reportedEmail(JSONObject a){String e=a.optString("email","");return "codex".equals(a.optString("provider"))&&e.length()<=254&&android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()?e:"";}
    static String display(Context c,JSONObject a){String reported=reportedEmail(a);if(!reported.isEmpty())return reported;String email=email(c,a);return email.isEmpty()?alias(a):email;}
    static boolean fresh(JSONObject a){if(a==null)return false;long t=a.optLong("observed_at",0),now=System.currentTimeMillis()/1000;return t>0&&t<=now+60&&now-t<=1800&&!a.has("error");}
    static boolean windowFresh(JSONObject a,JSONObject w){return fresh(a)&&w!=null&&(w.optLong("reset",0)==0||w.optLong("reset",0)>System.currentTimeMillis()/1000);}
    static JSONObject window(JSONObject provider,String key){return provider==null?null:provider.optJSONObject(key);}
    static int left(JSONObject w){if(w==null||w.isNull("used"))return -1;double v=w.optDouble("used",Double.NaN);return !Double.isFinite(v)||v<0||v>100?-1:Math.max(0,Math.min(100,(int)Math.round(100-v)));}
    static String reset(JSONObject w){long t=w==null?0:w.optLong("reset",0);if(t<=0)return "Reset unknown";long s=t-System.currentTimeMillis()/1000;if(s<=0)return "Reset due - sync";long m=(s+59)/60;return "Reset in "+(m>=1440?(m/1440)+"d ":"")+(m%1440>=60?((m%1440)/60)+"h ":"")+(m%60)+"m";}
    static String status(Context c,JSONObject provider){if(provider==null)return "Not connected";String auth=provider.optString("auth_state","");String prefix="signed_in".equals(auth)?"CLI last reported signed in | ":"signed_out".equals(auth)?"CLI last reported signed out | ":"other_auth".equals(auth)?"Other CLI auth | ":"unknown".equals(auth)?"CLI login unknown | ":"";long t=provider.optLong("observed_at",0);if(t<=0)return prefix+provider.optString("error","Awaiting usage");long age=Math.max(0,System.currentTimeMillis()/1000-t);return prefix+(age>1800?"Stale | ":"")+"Observed "+(age<60?"just now":age/60+"m ago")+(provider.has("error")?" | source unavailable":"");}
    static String summary(Context c){SharedPreferences p=prefs(c);if(!configured(c))return "Open AI Pulse to connect";long t=p.getLong("last_sync",0);if(p.contains("error"))return "Sync failed | cached data";return t==0?"Waiting for first sync":"Synced "+DateFormat.getTimeFormat(c).format(new Date(t));}
}
