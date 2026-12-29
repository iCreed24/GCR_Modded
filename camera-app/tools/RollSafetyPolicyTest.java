import com.simoneluconi.gccamera.storage.RollSafetyPolicy;
import static com.simoneluconi.gccamera.storage.RollSafetyPolicy.Candidate.*;
import static com.simoneluconi.gccamera.storage.RollSafetyPolicy.Recovery.*;
import static com.simoneluconi.gccamera.storage.RollSafetyPolicy.Publication.*;

public class RollSafetyPolicyTest {
    static void expect(Object actual,Object expected) {
        if(!actual.equals(expected))throw new AssertionError(actual+" != "+expected);
    }
    public static void main(String[] args) {
        expect(RollSafetyPolicy.recovery(false,ABSENT,ABSENT),RollSafetyPolicy.Recovery.BLOCK);
        expect(RollSafetyPolicy.recovery(false,COMPLETE,COMPLETE),RollSafetyPolicy.Recovery.BLOCK);
        expect(RollSafetyPolicy.recovery(true,COMPLETE,INVALID),COMMIT_FINAL);
        expect(RollSafetyPolicy.recovery(true,INVALID,COMPLETE),RollSafetyPolicy.Recovery.BLOCK);
        expect(RollSafetyPolicy.recovery(true,ABSENT,COMPLETE),PROMOTE_PART);
        expect(RollSafetyPolicy.recovery(true,ABSENT,INVALID),QUARANTINE_PART);
        expect(RollSafetyPolicy.recovery(true,ABSENT,ABSENT),RELEASE_EMPTY);
        expect(RollSafetyPolicy.publication(false,false,true,false),ADOPT);
        expect(RollSafetyPolicy.publication(false,true,false,true),RollSafetyPolicy.Publication.BLOCK);
        expect(RollSafetyPolicy.publication(true,true,true,false),PUBLISH_PENDING);
        expect(RollSafetyPolicy.publication(true,false,true,true),RollSafetyPolicy.Publication.BLOCK);
        expect(RollSafetyPolicy.publication(true,true,false,true),RETRY_PENDING);
        expect(RollSafetyPolicy.publication(true,true,false,false),RollSafetyPolicy.Publication.BLOCK);
        expect(RollSafetyPolicy.requiredCaptureBytes(4L*1024*1024,8L*1024*1024),16L*1024*1024);
        expect(RollSafetyPolicy.requiredCaptureBytes(Long.MAX_VALUE,8L*1024*1024),40L*1024*1024);
        expect(RollSafetyPolicy.requiredCaptureBytes(-1,8L*1024*1024),16L*1024*1024);
        System.out.println("16 roll safety decisions passed");
    }
}
