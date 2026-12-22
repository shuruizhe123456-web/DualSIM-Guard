package com.leekleak.trafficlight.guard;

/** Only compare consecutive readings on a confirmed cellular connection. */
public final class UsageSession {
    private int subscription = -1;
    private long calibration, started, lastRx, lastTx;
    private String connection;
    private boolean primed;
    private String note = "";

    public void end() { subscription = -1; connection=null; primed=false; }
    public String note(){return note;}
    public boolean confirming(){return subscription>=0 && !primed && System.currentTimeMillis()-started<4000;}
    public long startTime(){return started;}
    public boolean matches(int id,long base){
        return subscription==id && calibration==base;
    }

    public long sample(int id,long base,long time,String network,long rx,long tx){
        note="";
        if(network==null||rx<0||tx<0){
            end(); note="等待读数";return 0;
        }
        if(!matches(id,base)||!network.equals(connection)){
            subscription=id;calibration=base;started=time;connection=network;
            lastRx=rx;lastTx=tx;primed=false;
            note="新连接基线";
            return 0;
        }
        // The very first read can still belong to the previous modem interface.
        if(!primed){
            lastRx=rx;lastTx=tx;primed=rx>0||tx>0;
            note="确认基线";return 0;
        }
        if(rx<lastRx||tx<lastTx){
            note="忽略回退读数";return 0;
        }
        long delta=(rx-lastRx)+(tx-lastTx);
        lastRx=rx;lastTx=tx;
        if(delta<0){note="计数溢出";return 0;}
        return delta;
    }
}
