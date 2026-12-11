package lk.aipulse;
import android.content.Context;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import org.json.JSONObject;
import java.util.ArrayList;

final class History extends SQLiteOpenHelper {
    static final long DAY=86400L, RETENTION=30*DAY;
    History(Context c){super(c.getApplicationContext(),"usage-history.db",null,1);}
    @Override public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE samples (account TEXT NOT NULL, kind TEXT NOT NULL, observed INTEGER NOT NULL, remaining INTEGER NOT NULL, resets INTEGER NOT NULL, PRIMARY KEY(account,kind,observed))");}
    @Override public void onUpgrade(SQLiteDatabase db,int old,int next){throw new IllegalStateException("Unexpected history schema");}
    static final class Point {final long time,reset; final int left; Point(long t,int l,long r){time=t;left=l;reset=r;}}
    static void record(Context c){long now=System.currentTimeMillis()/1000;try(History h=new History(c)){SQLiteDatabase db=h.getWritableDatabase();db.beginTransaction();try{
        db.delete("samples","observed < ?",new String[]{Long.toString(now-RETENTION)});
        for(JSONObject a:Store.accounts(c)){String id=Store.id(a);long t=a.optLong("observed_at",0);if(id.isEmpty()||t<=0||t<now-RETENTION||t>now+60||a.has("error"))continue;
            for(String k:new String[]{"session","weekly"}){JSONObject w=Store.window(a,k);int left=Store.left(w);if(left<0)continue;long reset=w.optLong("reset",0);if(reset>0&&reset<=t)continue;ContentValues v=new ContentValues();v.put("account",id);v.put("kind",k);v.put("observed",t);v.put("remaining",left);v.put("resets",reset);db.insertWithOnConflict("samples",null,v,SQLiteDatabase.CONFLICT_IGNORE);}}
        db.setTransactionSuccessful();}finally{db.endTransaction();}}}
    static ArrayList<Point> read(Context c,String id,String kind,int days){ArrayList<Point> out=new ArrayList<>();long now=System.currentTimeMillis()/1000;try(History h=new History(c);Cursor r=h.getReadableDatabase().query("samples",new String[]{"observed","remaining","resets"},"account=? AND kind=? AND observed>=? AND observed<=?",new String[]{id,kind,Long.toString(now-days*DAY),Long.toString(now+60)},null,null,"observed ASC")){while(r.moveToNext())out.add(new Point(r.getLong(0),r.getInt(1),r.getLong(2)));}return out;}
    static void clear(Context c){try(History h=new History(c)){h.getWritableDatabase().delete("samples",null,null);}}
}
