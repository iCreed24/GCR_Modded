import com.simoneluconi.gccamera.storage.RollDevelopmentPolicy;
import static com.simoneluconi.gccamera.storage.RollDevelopmentPolicy.Stop.*;

public class RollDevelopmentPolicyTest {
    private static int checks;
    private static void expect(boolean pause, int battery, int thermal, RollDevelopmentPolicy.Stop expected) {
        if (RollDevelopmentPolicy.stop(pause,battery,thermal)!=expected)
            throw new AssertionError("pause="+pause+" battery="+battery+" thermal="+thermal+" expected="+expected);
        checks++;
    }
    public static void main(String[] args) {
        expect(false,100,0,NONE);
        expect(false,11,0,NONE);
        expect(false,10,0,LOW_BATTERY);
        expect(false,5,0,LOW_BATTERY);
        expect(false,0,-1,LOW_BATTERY);
        expect(false,-1,-1,NONE);
        expect(false,-1,2,NONE);
        expect(false,100,2,NONE);
        expect(false,100,3,THERMAL);
        expect(false,100,6,THERMAL);
        expect(false,10,4,LOW_BATTERY);
        expect(true,80,0,USER);
        expect(true,5,6,USER);
        System.out.println(checks+" roll development power/pause decisions passed");
    }
}
