package lk.aipulse;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.widget.RemoteViews;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashMap;

public class PulseWidget extends AppWidgetProvider {
    private static final String REFRESH="lk.aipulse.REFRESH";
    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){for(int id:ids)render(c,m,id);SyncJob.schedule(c);}
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options){render(c,m,id);}
    @Override public void onEnabled(Context c){SyncJob.schedule(c);SyncJob.now(c);}
    @Override public void onReceive(Context c,Intent i){super.onReceive(c,i);if(REFRESH.equals(i.getAction())){updateAll(c);SyncJob.now(c);}}
    static void updateAll(Context c){AppWidgetManager m=AppWidgetManager.getInstance(c);for(int id:m.getAppWidgetIds(new ComponentName(c,PulseWidget.class)))render(c,m,id);}
    static String quota(JSONObject a,String key){JSONObject w=Store.window(a,key);int left=Store.left(w);return left<0?"--":left+"%"+(Store.windowFresh(a,w)?"":"*");}
    static ArrayList<RemoteViews> rows(Context c,boolean compact){
        ArrayList<RemoteViews> rows=new ArrayList<>();int filter=Store.prefs(c).getInt("filter",0);boolean names=Store.prefs(c).getBoolean("widget_names",false);int claude=0,codex=0;
        for(JSONObject a:Store.accounts(c)){boolean isClaude=Store.name(a).equals("Claude");int index=isClaude?++claude:++codex;if((filter==1&&!isClaude)||(filter==2&&isClaude))continue;
            RemoteViews row=new RemoteViews(c.getPackageName(),compact?R.layout.widget_account_compact:R.layout.widget_account);String alias=Store.display(c,a);
            row.setTextViewText(R.id.account_name,names?alias:Store.name(a)+" "+index);row.setTextColor(R.id.account_name,isClaude?0xffe6a382:0xff78dbb5);
            row.setTextViewText(R.id.account_quota,quota(a,"session"));row.setTextViewText(R.id.account_provider,Store.name(a)+" | 5h remaining | 7d "+quota(a,"weekly")+("signed_out".equals(a.optString("auth_state"))?" | signed out":""));JSONObject w=Store.window(a,"session");row.setTextViewText(R.id.account_reset,Store.left(w)<0?"Waiting for usage":Store.reset(w));row.setProgressBar(R.id.account_bar,100,Math.max(0,Store.left(w)),false);rows.add(row);}
        return rows;
    }
    static RemoteViews layout(Context c,int id,boolean compact){
        RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.pulse_widget);ArrayList<RemoteViews> items=rows(c,compact);
        if(Build.VERSION.SDK_INT>=31){RemoteViews.RemoteCollectionItems.Builder b=new RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(false).setViewTypeCount(1);for(int i=0;i<items.size();i++)b.addItem(i,items.get(i));v.setRemoteAdapter(R.id.account_list,b.build());}
        else {Intent service=new Intent(c,WidgetRows.class).putExtra("compact",compact).setData(Uri.parse("aipulse://widget/"+id+"/"+compact));v.setRemoteAdapter(R.id.account_list,service);}
        v.setEmptyView(R.id.account_list,R.id.widget_empty);v.setTextViewText(R.id.widget_status,items.size()+" feeds | * stale/due");v.setTextViewText(R.id.widget_sync,Store.summary(c));
        v.setOnClickPendingIntent(R.id.open,PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));v.setOnClickPendingIntent(R.id.refresh,PendingIntent.getBroadcast(c,1,new Intent(c,PulseWidget.class).setAction(REFRESH),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));return v;
    }
    static void render(Context c,AppWidgetManager m,int id){
        if(Build.VERSION.SDK_INT>=31){HashMap<SizeF,RemoteViews> sizes=new HashMap<>();sizes.put(new SizeF(100,100),layout(c,id,true));sizes.put(new SizeF(260,100),layout(c,id,false));m.updateAppWidget(id,new RemoteViews(sizes));}
        else {int width=m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,250);m.updateAppWidget(id,layout(c,id,width<260));m.notifyAppWidgetViewDataChanged(id,R.id.account_list);}
    }
}
