package com.leekleak.trafficlight.guard;

import android.os.*;
import android.content.*;
import java.lang.reflect.*;
import java.util.concurrent.Executor;
import java.util.regex.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Shizuku user service. Subscriber lookup adapted from Traffic Light
 * TrafficLightShizukuService (GPL-3.0). No caller-supplied shell strings. */
public class Bridge extends Binder {
    public static final int ID=1, CHANGE=2, OFF=3, HOT=4, START=5, DATA=6;
    private static final String TOKEN="com.leekleak.trafficlight.guard.Bridge";
    public Bridge(){}
    private static Object service(String name,String type)throws Exception{
        IBinder b=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,name);
        return Class.forName("com.android.internal.telephony."+type+"$Stub").getMethod("asInterface",IBinder.class).invoke(null,b);
    }
    private String subscriber(int sub)throws Exception{
        Object s=service("iphonesubinfo","IPhoneSubInfo");
        for(Method m:s.getClass().getMethods())if(m.getName().equals("getSubscriberIdForSubscriber")){
            m.setAccessible(true);
            if(m.getParameterCount()==3)return (String)m.invoke(s,sub,"com.android.shell",null);
            if(m.getParameterCount()==2)return (String)m.invoke(s,sub,"com.android.shell");
        }
        return null;
    }
    private static void change(int sub)throws Exception{
        Object s=service("isub","ISub");
        Method m=s.getClass().getMethod("setDefaultDataSubId",int.class);
        m.setAccessible(true); m.invoke(s,sub);
    }
    private Context shell()throws Exception{
        Class<?> at=Class.forName("android.app.ActivityThread");
        Object thread=at.getMethod("currentActivityThread").invoke(null);
        if(thread==null)thread=at.getMethod("systemMain").invoke(null);
        Context base=(Context)at.getMethod("getSystemContext").invoke(thread);
        return base.createPackageContext("com.android.shell",0);
    }
    private String wifi(boolean start)throws Exception{
        Context ctx=shell();
        Object wifi=ctx.getSystemService("wifi");
        int state=(int)wifi.getClass().getMethod("getWifiApState").invoke(wifi);
        if(!start||state!=11)return ""+state;
        if(Build.VERSION.SDK_INT<30){
            IBinder b=(IBinder)Class.forName("android.os.ServiceManager")
                .getMethod("getService",String.class).invoke(null,"connectivity");
            Object cm=Class.forName("android.net.IConnectivityManager$Stub")
                .getMethod("asInterface",IBinder.class).invoke(null,b);
            Method m=cm.getClass().getMethod("startTethering",int.class,
                ResultReceiver.class,boolean.class,String.class);
            m.setAccessible(true);
            m.invoke(cm,0,new ResultReceiver(null),false,"com.android.shell");
            return "requested";
        }
        Object t=ctx.getSystemService("tethering");
        Class<?> callback=Class.forName("android.net.TetheringManager$StartTetheringCallback");
        Object cb=Proxy.newProxyInstance(callback.getClassLoader(),new Class<?>[]{callback},(o,m,a)->{
            if(m.getName().equals("hashCode"))return System.identityHashCode(o);
            if(m.getName().equals("equals"))return o==a[0];
            return null;
        });
        Class<?> builder=Class.forName("android.net.TetheringManager$TetheringRequest$Builder");
        Object req=builder.getMethod("build").invoke(builder.getConstructor(int.class).newInstance(0));
        t.getClass().getMethod("startTethering",req.getClass(),Executor.class,callback).invoke(t,req,(Executor)Runnable::run,cb);
        return "requested";
    }
    @Override protected boolean onTransact(int code,Parcel in,Parcel out,int flags)throws RemoteException{
        if(code==16777114){System.exit(0);return true;}
        if(code<ID||code>DATA)return super.onTransact(code,in,out,flags);
        in.enforceInterface(TOKEN);
        int n=in.readInt();
        String result=null;
        try {
            switch(code){
                case ID:result=subscriber(n);break;
                case CHANGE: if(n>=0){change(n);result="ok";}break;
                case OFF:
                    java.lang.Process p=new ProcessBuilder("/system/bin/svc","data","disable").start();
                    if(p.waitFor(4,java.util.concurrent.TimeUnit.SECONDS)&&p.exitValue()==0)result="ok";
                    break;
                case HOT:case START: result=wifi(code==START);break;
                case DATA:result=android.provider.Settings.Global.getString(shell().getContentResolver(),"mobile_data");break;
            }
        }catch(Exception ignored){}
        out.writeNoException();out.writeString(result);return true;
    }
    public static String call(IBinder remote,int code,int n){
        if(remote==null)return null;
        Parcel a=Parcel.obtain(),b=Parcel.obtain();
        try{
            a.writeInterfaceToken(TOKEN);a.writeInt(n);
            if(!remote.transact(code,a,b,0))return null;
            b.readException();return b.readString();
        }catch(Exception e){return null;}finally{a.recycle();b.recycle();}
    }
}
