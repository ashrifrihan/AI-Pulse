package lk.aipulse;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import java.util.ArrayList;

final class HistoryChart extends View {
    private final ArrayList<History.Point> points; private final int color,days; private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    HistoryChart(Context c,ArrayList<History.Point> pts,int tint,int range){super(c);points=pts;color=tint;days=range;setContentDescription("Remaining quota chart, "+pts.size()+" recorded observations, last "+range+" days");}
    float dp(float n){return n*getResources().getDisplayMetrics().density;}
    @Override protected void onDraw(Canvas c){super.onDraw(c);float x=dp(42),right=getWidth()-dp(12),top=dp(15),bottom=getHeight()-dp(28);if(right<=x||bottom<=top)return;
        p.setTextSize(dp(11));p.setStrokeWidth(dp(1));for(int v=0;v<=100;v+=25){float y=bottom-(bottom-top)*v/100f;p.setColor(0xff414650);c.drawLine(x,y,right,y,p);p.setColor(0xffaab4c4);c.drawText(v+"%",dp(3),y+dp(4),p);}
        long end=System.currentTimeMillis()/1000,start=end-days*History.DAY;p.setColor(0xffaab4c4);c.drawText(days+"d ago",x,bottom+dp(18),p);c.drawText("Now",right-p.measureText("Now"),bottom+dp(18),p);
        p.setColor(color);p.setStrokeWidth(dp(2));History.Point prev=null;float px=0,py=0;for(History.Point a:points){float ax=x+(right-x)*Math.max(0,Math.min(1,(a.time-start)/(float)(end-start))),ay=bottom-(bottom-top)*a.left/100f;
            if(prev!=null&&a.time-prev.time<=1800&&a.reset==prev.reset)c.drawLine(px,py,ax,ay,p);c.drawCircle(ax,ay,dp(2.5f),p);prev=a;px=ax;py=ay;}
    }
}
