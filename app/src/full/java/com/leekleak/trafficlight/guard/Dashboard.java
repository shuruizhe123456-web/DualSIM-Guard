package com.leekleak.trafficlight.guard;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import android.text.InputType;
import android.net.Uri;
import android.Manifest;
import java.time.*;
import java.util.*;
import rikka.shizuku.Shizuku;
import static com.leekleak.trafficlight.guard.Policy.*;

public class Dashboard extends Activity {
    final Handler h=new Handler(Looper.getMainLooper());
    LinearLayout body;
    TextView summary,history;
    final Map<Card,TextView> balances=new LinkedHashMap<>();
    int ink=0xff163637,green=0xff056d62;
    int dp(int x){return (int)(x*getResources().getDisplayMetrics().density);}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(16),dp(14),dp(16),dp(14));return l;}
    GradientDrawable shape(int color){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(17));return g;}
    TextView label(LinearLayout l,String title,int size,int color){
        TextView v=new TextView(this);v.setText(title);v.setTextColor(color);v.setTextSize(size);
        v.setPadding(0,dp(5),0,dp(5));if(size>=18)v.setTypeface(Typeface.DEFAULT_BOLD);l.addView(v);return v;
    }
    void button(LinearLayout l,String title,Runnable callback){
        Button v=new Button(this);v.setAllCaps(false);v.setText(title);v.setTextColor(Color.WHITE);v.setBackground(shape(green));
        v.setOnClickListener(x->{try{callback.run();}catch(Exception e){toast("请检查授权或系统支持情况");}});
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(46));lp.topMargin=dp(8);l.addView(v,lp);
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    EditText field(LinearLayout l,String name,String value,boolean num){
        label(l,name,13,green);
        EditText v=new EditText(this);v.setSingleLine();v.setText(value);v.setTextColor(ink);
        if(num)v.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        l.addView(v);return v;
    }
    String val(EditText v){return v.getText().toString().trim();}
    long qty(EditText v,long scale){
        long n=new java.math.BigDecimal(val(v)).multiply(java.math.BigDecimal.valueOf(scale)).longValueExact();
        if(n<0||n>100000*GB)throw new IllegalArgumentException();return n;
    }
    String units(long bytes,long unit){return java.math.BigDecimal.valueOf(bytes).divide(java.math.BigDecimal.valueOf(unit)).stripTrailingZeros().toPlainString();}
    void calibrate(Card c){
        LinearLayout l=column();l.setBackgroundColor(Color.WHITE);
        label(l,"当前估算 "+Card.format(c.left())+"   ·   总量 "+Card.format(c.get("cap")),14,ink);
        EditText value=field(l,"输入剩余流量","",true);
        RadioGroup group=new RadioGroup(this);
        group.setOrientation(RadioGroup.HORIZONTAL);
        for(String name:new String[]{"GB","MB"}){
            RadioButton b=new RadioButton(this);
            b.setId(View.generateViewId());b.setText(name);b.setTextColor(ink);
            group.addView(b,new RadioGroup.LayoutParams(0,-2,1));
        }
        l.addView(group);
        group.check(group.getChildAt(0).getId());
        label(l,"保存后从新余量继续扣减。若达到安全线，运行中的保护会尝试切卡或关闭移动数据。",14,ink);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(c.title+" · 手动校准").setView(l)
            .setPositiveButton("保存",null).setNegativeButton("取消",null).show();
        dialog.getButton(-1).setOnClickListener(v->{
            try{
                long unit=group.getCheckedRadioButtonId()==group.getChildAt(0).getId()?GB:MB;
                long bytes=remaining(val(value),unit,c.get("cap"));
                c.calibrate(bytes);
                dialog.dismiss();render();toast(c.title+" 剩余 "+Card.format(bytes));
            }catch(IllegalArgumentException|ArithmeticException bad){
                value.setError("请输入 0 至套餐总量之间的数值，请核对单位");
            }
        });
    }
    void edit(Card c){
        ScrollView sv=new ScrollView(this);LinearLayout l=column();sv.addView(l);l.setBackgroundColor(Color.WHITE);
        EditText cap=field(l,"套餐总量（GB）",units(c.get("cap"),GB),true);
        String original=units(c.left(),GB);
        EditText left=field(l,"当前剩余（GB）",original,true);
        EditText margin=field(l,"安全余量（MB）",units(c.margin(),MB),true);
        label(l,"三项都填 0 表示本卡没有可用流量，自动切卡时会跳过它。",14,ink);
        EditText date=field(l,"账期起始日或首次重置日 · YYYY-MM-DD",c.str("anchor").isEmpty()?LocalDate.now().withDayOfMonth(1).toString():c.str("anchor"),false);
        EditText days=field(l,"周期天数 · 0 每月，1 每天，其他按天",c.get("days")+"",true);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(c.title).setView(sv).setPositiveButton("保存",null).setNegativeButton("取消",null).show();
        d.getButton(-1).setOnClickListener(v->{
            try{
                long limit=qty(cap,GB),remain=qty(left,GB),reserve=qty(margin,MB),period=qty(days,1);
                if(!validPlan(limit,remain,reserve)){
                    if(remain>limit)left.setError("当前剩余不能大于套餐总量");
                    else margin.setError(limit==0?"套餐总量为 0 时，安全余量也请填 0":"安全余量须小于套餐总量");
                    return;
                }
                if(period>3660)throw new IllegalArgumentException();
                LocalDate anchor=LocalDate.parse(val(date));
                long now=System.currentTimeMillis();
                synchronized(Card.class){
                    SharedPreferences.Editor ed=c.p.edit();
                    if(!c.configured()||limit==0||c.get("cap")==0||!original.equals(val(left))){
                        ed.putLong("base",now).putLong("left",remain).remove("usage");
                    }else if(c.left()>limit)throw new IllegalArgumentException();
                    ed.putLong("cap",limit).putLong("margin",reserve)
                     .putLong("days",period).putString("anchor",anchor.toString())
                     .putLong("next",next(anchor,(int)period,LocalDate.now())).apply();
                }
                d.dismiss();render();
            }catch(Exception ex){toast("请检查套餐总量、剩余流量、安全余量和日期。");}
        });
    }
    public void onCreate(Bundle b){super.onCreate(b);}
    public void onResume(){super.onResume();render();h.post(update);}
    public void onPause(){h.removeCallbacks(update);super.onPause();}
    final Runnable update=new Runnable(){public void run(){
        summary.setText(Guard.status);history.setText(Guard.prefs(Dashboard.this).getString("event","暂无提醒"));
        for(Map.Entry<Card,TextView> e:balances.entrySet())e.getValue().setText(e.getKey().balance());
        h.postDelayed(this,1500);
    }};
    void render(){
        balances.clear();
        ScrollView sv=new ScrollView(this);sv.setBackgroundColor(0xffedf4f1);
        body=column();body.setPadding(dp(18),dp(40),dp(18),dp(48));sv.addView(body);setContentView(sv);
        label(body,"DUALSIM GUARD     /     BETA",13,green);
        label(body,"双卡流量守卫",30,ink);
        summary=label(body,Guard.status,16,green);
        history=label(body,Guard.prefs(this).getString("event","暂无提醒"),14,0xff9a4a14);
        for(Card c:Guard.cards(this)){
            LinearLayout l=column();l.setBackground(shape(Color.WHITE));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
            lp.topMargin=dp(12);body.addView(l,lp);
            label(l,c.title,15,green);balances.put(c,label(l,c.balance(),22,ink));
            if(c.get("cap")>0){
                String stamp=c.get("manualTime")==0?"":"   ·   上次校准 "+android.text.format.DateFormat.format("MM-dd HH:mm",c.get("manualTime"));
                label(l,"预留 "+units(c.margin(),MB)+" MB"+stamp,14,ink);
                button(l,"手动校准剩余流量",()->calibrate(c));
            }
            button(l,c.configured()?"套餐设置":"首次设置套餐和余量",()->edit(c));
        }
        if(balances.isEmpty())label(body,"请先授予电话权限以识别 SIM 卡。",15,ink);
        Switch hot=new Switch(this);hot.setText("热点守护");hot.setTextSize(18);hot.setTextColor(ink);
        hot.setPadding(0,dp(18),0,dp(8));hot.setChecked(Guard.prefs(this).getBoolean("hot",false));
        hot.setOnCheckedChangeListener((v,b)->Guard.prefs(this).edit().putBoolean("hot",b).apply());body.addView(hot);
        label(body,"请先手动开启热点。主动关闭前请关闭守护。手机重启后需重新启动 Shizuku 和监测。",14,ink);
        button(body,"开始监测和自动保护",()->{
            if(balances.isEmpty()||!Shizuku.pingBinder()||Shizuku.checkSelfPermission()!=0){toast("请先授权电话和 Shizuku");return;}
            for(Card c:balances.keySet())if(!c.configured()){toast("请先配置所有卡");return;}
            if(!getSystemService(NotificationManager.class).areNotificationsEnabled()){toast("请开启通知以接收失败提醒");return;}
            startForegroundService(new Intent(this,Guard.class));
        });
        button(body,"停止监测",()->stopService(new Intent(this,Guard.class)));
        button(body,"查看流量统计",()->startActivity(new Intent(this,com.leekleak.trafficlight.MainActivity.class)));
        label(body,"授权与诊断",20,ink);
        button(body,"查看切卡记录",()->{
            String text=Guard.prefs(this).getString("trace","暂无记录");
            TextView view=new TextView(this);view.setText(text);view.setTextIsSelectable(true);
            view.setPadding(dp(16),dp(12),dp(16),dp(12));
            ScrollView scroll=new ScrollView(this);scroll.addView(view);
            new AlertDialog.Builder(this).setTitle("本地记录 · 最新在上").setView(scroll)
                .setPositiveButton("关闭",null).setNeutralButton("复制记录",(dialog,which)->
                    getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("切卡记录",text))).show();
        });
        button(body,"电话和通知权限",()->requestPermissions(Build.VERSION.SDK_INT>=33?new String[]{Manifest.permission.READ_PHONE_STATE,Manifest.permission.POST_NOTIFICATIONS}:new String[]{Manifest.permission.READ_PHONE_STATE},10));
        button(body,"授权使用情况访问",()->startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        button(body,"连接 Shizuku",()->{
            if(!Shizuku.pingBinder())toast("请在 Shizuku 中启动服务");
            else if(Shizuku.checkSelfPermission()!=0)Shizuku.requestPermission(12199);else toast("已连接");
        });
        label(body,"测试版 · 本地估算可能延迟。首次请用小流量核对热点用量和切卡表现。",13,ink);
    }
    public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);render();}
}

