package com.leekleak.trafficlight.guard;
import android.app.*;
import android.content.*;
import android.net.*;
import android.os.*;
import android.telephony.*;
import java.util.*;
import java.util.concurrent.*;
import rikka.shizuku.Shizuku;

public class Guard extends Service {
    static volatile String status="监测未启动";
    static volatile boolean active;
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("guard",0);}
    static List<Card> cards(Context c){
        List<Card> list=new ArrayList<>();
        try{
            List<SubscriptionInfo> infos=c.getSystemService(SubscriptionManager.class).getActiveSubscriptionInfoList();
            if(infos!=null)for(SubscriptionInfo i:infos)if(i.getSimSlotIndex()>=0)list.add(new Card(c,i));
        }catch(SecurityException ignored){}
        return list;
    }
    static Notification notice(Context c,String text,boolean alert){
        String channel=alert?"events":"running";
        c.getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel(channel,alert?"流量保护提醒":"热点监测",alert?4:2));
        return new Notification.Builder(c,channel).setContentTitle(alert?"流量保护提醒":"双卡热点 · 运行中")
          .setSmallIcon(android.R.drawable.stat_notify_sync).setContentText(text)
          .setStyle(new Notification.BigTextStyle().bigText(text))
          .setContentIntent(PendingIntent.getActivity(c,0,new Intent(c,Dashboard.class),PendingIntent.FLAG_IMMUTABLE))
          .setOngoing(!alert).setAutoCancel(alert).build();
    }
    static void warn(Context c,String msg){
        prefs(c).edit().putString("event",msg).apply();
        c.getSystemService(NotificationManager.class).notify(802,notice(c,msg,true));
    }
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private volatile IBinder remote;
    private long bindTime,hotRetry,lastStats;
    private final UsageSession session=new UsageSession();
    private boolean armed,disabled;
    private boolean perSim;
    private String lastWarning="";
    private final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName name,IBinder b){remote=b;}
        public void onServiceDisconnected(ComponentName name){remote=null;}
    };
    private Shizuku.UserServiceArgs args;
    public IBinder onBind(Intent i){return null;}
    public void onCreate(){
        super.onCreate();
        active=true;startForeground(801,notice(this,"正在检查授权",false));
        worker.execute(this::poll);
    }
    private void poll(){
        long delay=2000;
        try{
            tick();
            if(session.confirming())delay=400;
        }catch(Exception e){
            session.end();
            problem("监测异常 · "+e.getClass().getSimpleName()+"，请检查权限");
        }
        if(!worker.isShutdown())worker.schedule(this::poll,delay,TimeUnit.MILLISECONDS);
    }
    public int onStartCommand(Intent i,int f,int id){return START_STICKY;}
    public void onDestroy(){
        active=false;worker.shutdownNow();
        try{if(args!=null)Shizuku.unbindUserService(args,connection,true);}catch(Exception ignored){}
        status="已停止监测";super.onDestroy();
    }
    void problem(String s){status=s;if(!s.equals(lastWarning)){warn(this,s);lastWarning=s;}}
    private String call(int cmd,int sub){return Bridge.call(remote,cmd,sub);}
    private boolean enabled(int id){
        return getSystemService(TelephonyManager.class).createForSubscriptionId(id).isDataEnabled();
    }
    private void stopData(String why){
        disabled=true;
        log(this,"请求关闭移动数据 · "+why);
        call(Bridge.OFF,0);
        boolean confirmed=false;
        try{
            Thread.sleep(800);
            int id=SubscriptionManager.getDefaultDataSubscriptionId();
            confirmed=id>=0&&!enabled(id);
        }catch(Exception ignored){}
        log(this,confirmed?"已确认关闭":"关闭未确认");
        problem(why+(confirmed?"，移动数据已关闭":"，未确认断网，请立即手动关闭移动数据"));
    }
    private void watchWifi(long now){
        if(!prefs(this).getBoolean("hot",false)){armed=false;hotRetry=0;return;}
        if(now<hotRetry)return;
        String s=call(Bridge.HOT,0);
        if("13".equals(s)){armed=true;return;}
        if(s==null){hotRetry=now+60000;warn(this,"无法读取热点状态，请检查热点");return;}
        if(armed&&"11".equals(s)&&!disabled){
            hotRetry=now+60000;
            String r=call(Bridge.START,0);
            if(!"requested".equals(r))warn(this,"热点恢复受限，请手动开启");
            else {try{Thread.sleep(2000);}catch(InterruptedException e){return;}
                if(!"13".equals(call(Bridge.HOT,0)))warn(this,"热点未恢复，请手动开启");}
        }
    }
    static synchronized void log(Context c,String line){
        String stamp=android.text.format.DateFormat.format("HH:mm:ss",System.currentTimeMillis()).toString();
        String lines=stamp+" "+line+"\n"+prefs(c).getString("trace","");
        prefs(c).edit().putString("trace",lines.substring(0,Math.min(lines.length(),4000))).apply();
    }
    private static final class Reading {
        final String key;
        final long rx,tx;
        Reading(String key,long rx,long tx){this.key=key;this.rx=rx;this.tx=tx;}
    }
    private Reading counters(int sub){
        try{return cellularReading(sub);}
        catch(RuntimeException unavailable){return null;}
    }
    private Reading cellularReading(int sub){
        ConnectivityManager cm=getSystemService(ConnectivityManager.class);
        Network match=null;
        for(Network n:cm.getAllNetworks()){
            NetworkCapabilities caps=cm.getNetworkCapabilities(n);
            if(caps==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                ||!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                ||!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN))continue;
            if(Build.VERSION.SDK_INT>=31&&!caps.getSubscriptionIds().isEmpty()
                &&!caps.getSubscriptionIds().contains(sub))continue;
            if(match!=null)return null;
            match=n;
        }
        if(match==null)return null;
        LinkProperties props=cm.getLinkProperties(match);
        if(props==null||props.getInterfaceName()==null)return null;
        String iface=props.getInterfaceName();
        String identity=match.getNetworkHandle()+":"+iface;
        if(Build.VERSION.SDK_INT>=31){
            long rx=TrafficStats.getRxBytes(iface),tx=TrafficStats.getTxBytes(iface);
            if(rx>0&&tx>0)return new Reading("iface:"+identity,rx,tx);
        }
        return new Reading("mobile:"+identity,TrafficStats.getMobileRxBytes(),TrafficStats.getMobileTxBytes());
    }
    private boolean isCurrent(int sub){
        return SubscriptionManager.getDefaultDataSubscriptionId()==sub &&
            (Build.VERSION.SDK_INT<30 || SubscriptionManager.getActiveDataSubscriptionId()==sub);
    }
    void tick()throws Exception{
        long now=System.currentTimeMillis();
        boolean authorized=Shizuku.pingBinder()&&Shizuku.checkSelfPermission()==0;
        if(authorized&&(remote==null||!remote.pingBinder())){
            if(now-bindTime>20000){
                bindTime=now;
                args=new Shizuku.UserServiceArgs(new ComponentName(this,Bridge.class))
                    .processNameSuffix("guard").version(1).daemon(false);
                Shizuku.bindUserService(args,connection);
            }
        }
        boolean ready=authorized&&remote!=null&&remote.pingBinder();
        List<Card> all=cards(this);
        int sub=SubscriptionManager.getDefaultDataSubscriptionId();
        Card current=null,other=null;
        for(Card c:all){
            if(c.id==sub)current=c;else other=c;
            if(c.get("cap")==0)continue;
            synchronized(Card.class){c.reset(now);}

        }
        if(current==null||!current.configured()){session.end();problem("当前卡未配置或无法识别，保护暂停");return;}
        boolean on=enabled(sub);
        disabled=!on;
        if(ready)watchWifi(now);
        if(!on){session.end();status="移动数据关闭 · 持续监测";return;}
        if(!isCurrent(sub)){session.end();status="等待上网卡稳定 · 暂停扣减";return;}
        long base=current.get("base");
        Reading r=counters(sub);
        now=System.currentTimeMillis();
        boolean fresh=!session.matches(sub,base);
        boolean refresh=fresh||now-lastStats>=15000;
        if(refresh)lastStats=now;
        boolean readable=r!=null&&r.rx>=0&&r.tx>=0;
        perSim=readable&&r.key.startsWith("iface:");
        if(!isCurrent(sub)||!enabled(sub)){session.end();return;}
        synchronized(Card.class){
            if(current.get("base")!=base){session.end();return;}
            long left=current.left();
            if(readable){
                long delta=session.sample(sub,base,now,r.key,r.rx,r.tx);
                long remaining=Math.max(0,left-delta);
                if(delta>0)current.p.edit().putLong("left",remaining).apply();
                if(!session.note().isEmpty()||remaining<=current.margin()||now-session.startTime()<15000||refresh){
                    log(this,"卡"+current.slot+" "+session.note()+" "+r.key+" 收/发 "+r.rx+"/"+r.tx+
                        " 扣 "+delta+" B 余 "+Card.format(left)+" → "+Card.format(remaining));
                }
            }else session.end();
        }
        if(!ready){
            if(!authorized||now-bindTime>6000)problem("Shizuku 不可用，仅估算流量，请手动检查并重新授权");
            return;
        }
        if(!readable && current.left()>current.margin()){problem("尚未识别蜂窝连接，暂停扣减，请检查联网状态");return;}
        status=current.title+" · "+current.balance()+"\n"+(armed?"热点守护中 · ":"")
            +(perSim?"蜂窝接口增量":"移动数据增量估算");
        if(refresh)getSystemService(NotificationManager.class).notify(801,notice(this,status,false));
        Policy.Action todo=Policy.decide(current.left(),current.margin(),
            other==null?-1:other.left(),other==null?0:other.margin());
        if(todo==Policy.Action.KEEP){lastWarning="";return;}
        if(!active||!isCurrent(sub)||current.get("base")!=base)return;
        session.end();
        log(this,"卡"+current.slot+" 到限，余 "+Card.format(current.left())+"，另一卡 "+(other==null?"未识别":Card.format(other.left()))+" · "+todo);
        if(todo==Policy.Action.STOP){stopData("没有可用备用卡");return;}
        try{
            if(!"ok".equals(call(Bridge.CHANGE,other.id))){stopData("切卡请求失败");return;}
            for(int i=0;i<20;i++){
                Thread.sleep(500);
                if(!active)return;
                if(SubscriptionManager.getDefaultDataSubscriptionId()==other.id&&enabled(other.id)
                    &&(Build.VERSION.SDK_INT<30||SubscriptionManager.getActiveDataSubscriptionId()==other.id)){
                    session.end();
                    Reading first=counters(other.id);
                    if(first!=null){
                        session.sample(other.id,other.get("base"),System.currentTimeMillis(),first.key,first.rx,first.tx);
                        log(this,"切卡初读 "+first.key+" 收/发 "+first.rx+"/"+first.tx);
                    }
                    log(this,"切至卡"+other.slot+"，保留余量 "+Card.format(other.left()));
                    lastStats=0;
                    warn(this,"已切换至 "+other.title);return;
                }
            }
        }catch(RuntimeException failed){
            stopData("无法确认切卡结果");return;
        }
        stopData("切卡未生效");
    }
}

