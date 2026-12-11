package lk.aipulse;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;
import java.util.ArrayList;
public class WidgetRows extends RemoteViewsService {
    @Override public RemoteViewsFactory onGetViewFactory(Intent intent){boolean compact=intent.getBooleanExtra("compact",true);return new RemoteViewsFactory(){
        ArrayList<RemoteViews> items=new ArrayList<>();
        public void onCreate(){} public void onDataSetChanged(){items=PulseWidget.rows(WidgetRows.this,compact);} public void onDestroy(){items.clear();}
        public int getCount(){return items.size();} public RemoteViews getViewAt(int pos){return pos>=0&&pos<items.size()?items.get(pos):null;}
        public RemoteViews getLoadingView(){return null;} public int getViewTypeCount(){return 1;} public long getItemId(int pos){return pos;} public boolean hasStableIds(){return false;}
    };}
}
