import com.leekleak.trafficlight.guard.Policy;
import com.leekleak.trafficlight.guard.UsageSession;
import static com.leekleak.trafficlight.guard.Policy.*;
import java.time.*;
public class PolicyCheck {
    static int count;
    static void check(boolean ok){count++;if(!ok)throw new AssertionError("case "+count);}
    public static void main(String[] args){
        switchRegression();
        check(validPlan(0,0,0));
        check(!validPlan(0,1,0));
        check(!validPlan(0,0,1));
        check(validPlan(GB,0,0));
        check(!validPlan(GB,GB,GB));
        check(decide(0,0,GB,100*MB)==Action.SWITCH);
        check(decide(0,0,0,0)==Action.STOP);
        check(decide(100*MB,100*MB,0,0)==Action.STOP);
        check(decide(101,100,0,100)==Action.KEEP);
        check(decide(100,100,101,100)==Action.SWITCH);
        check(decide(100,100,100,100)==Action.STOP);
        check(decide(0,100,-1,0)==Action.STOP);
        check(decide(0,0,100,150)==Action.STOP);
        check(remaining("0",GB,GB)==0);
        check(remaining("1.25",GB,2*GB)==1250*MB);
        check(remaining("100",MB,GB)==100*MB);
        check(remaining(" 0,5 ",GB,GB)==500*MB);
        check(remaining("999.99",MB,GB)==999990000L);
        check(remaining("1000",MB,GB)==GB);
        for(String bad:new String[]{"","-1","2.5","abc","0.0000000001","1e2","1.2.3"}){
            boolean rejected=false;
            try{remaining(bad,GB,GB);}catch(IllegalArgumentException|ArithmeticException ex){rejected=true;}
            check(rejected);
        }
        LocalDate a=LocalDate.of(2026,1,31);
        check(next(a,0,a)==LocalDate.of(2026,2,28).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());
        check(next(a,0,LocalDate.of(2026,2,28))==LocalDate.of(2026,3,31).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());
        check(next(a,7,a.plusDays(9))==a.plusDays(14).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());
        check(next(a,1,a)==a.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());
        System.out.println(count+" checks passed");
    }
    static void switchRegression(){
        UsageSession s=new UsageSession();
        long a=110*MB,b=5*GB,margin=100*MB;
        String first="iface:10:rmnet0",second="iface:20:rmnet1";
        check(s.sample(1,100,1000,first,12*GB,GB)==0);
        check(s.sample(1,100,1400,first,12*GB,GB)==0);
        a-=s.sample(1,100,3400,first,12*GB+10*MB,GB);
        check(a==margin && decide(a,margin,b,margin)==Action.SWITCH);
        s.end();
        // beta4 takes the larger of the global delta and the system summary.
        long oldDelta=Math.max(60*GB-12*GB,9*GB);
        check(Math.max(0,b-oldDelta)==0);
        b-=s.sample(2,100,4000,second,12*GB,GB);
        b-=s.sample(2,100,4400,second,60*GB,GB);
        check(b==5*GB && decide(b,margin,a,margin)==Action.KEEP);
        b-=s.sample(2,100,6400,second,60*GB+4*MB,GB+MB);
        check(b==5*GB-5*MB);
        check(s.sample(2,100,8400,second,0,0)==0);
        check(s.sample(2,100,10400,second,2*GB,MB)==0);
        check(s.sample(2,100,12400,second,60*GB+4*MB,GB+MB)==0);
        check(s.sample(2,100,14400,second,60*GB+6*MB,GB+MB)==2*MB);
        check(s.sample(2,100,16400,"iface:30:rmnet1",90*GB,3*GB)==0);
        check(s.sample(2,100,16800,"iface:30:rmnet1",90*GB,3*GB)==0);
        check(s.sample(2,100,18800,"iface:30:rmnet1",90*GB+MB,3*GB)==MB);
        check(s.sample(2,101,20800,second,120*GB,4*GB)==0);
        check(s.sample(2,101,21200,second,120*GB,4*GB)==0);
        check(s.sample(2,101,23200,second,120*GB+MB,4*GB)==MB);
        check(s.sample(1,100,25200,first,125*GB,8*GB)==0);
        check(s.sample(1,100,25600,first,125*GB,8*GB)==0);
        check(s.sample(1,100,27600,first,125*GB+10*MB,8*GB)==10*MB);
        check(s.sample(1,100,29600,null,-1,-1)==0);
        check(!s.matches(1,100));
        check(s.sample(1,100,31600,"mobile:40:a",0,0)==0);
        check(s.sample(1,100,32000,"mobile:40:a",0,0)==0);
        check(s.sample(1,100,32400,"mobile:40:a",90*GB,GB)==0);
        long real=s.sample(1,100,34400,"mobile:40:a",90*GB+10*MB,GB);
        check(real==10*MB && decide(110*MB-real,margin,0,0)==Action.STOP);
    }
}
