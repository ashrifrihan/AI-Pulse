package lk.aipulse;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;

public class SyncJob extends JobService {
    private static final ExecutorService pool=Executors.newSingleThreadExecutor();
    private final ConcurrentHashMap<Integer,Future<?>> tasks=new ConcurrentHashMap<>();
    static final String UPDATED="lk.aipulse.UPDATED";
    static void schedule(Context c){JobScheduler s=c.getSystemService(JobScheduler.class);if(s.getPendingJob(501)==null)s.schedule(new JobInfo.Builder(501,new ComponentName(c,SyncJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(15*60*1000L).setPersisted(true).build());}
    static void now(Context c){c.getSystemService(JobScheduler.class).schedule(new JobInfo.Builder(502,new ComponentName(c,SyncJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setOverrideDeadline(0).build());}
    @Override public boolean onStartJob(JobParameters p){if(!Store.configured(this)){PulseWidget.updateAll(this);return false;}
        Future<?> f=pool.submit(()->{try{Store.fetch(this);Alerts.check(this);}catch(Exception e){Store.prefs(this).edit().putString("error",e.getMessage()==null?"Connection failed":e.getMessage()).apply();}finally{PulseWidget.updateAll(this);sendBroadcast(new Intent(UPDATED).setPackage(getPackageName()));jobFinished(p,false);}});tasks.put(p.getJobId(),f);return true;}
    @Override public boolean onStopJob(JobParameters p){Future<?> f=tasks.remove(p.getJobId());if(f!=null)f.cancel(true);return false;}
}
