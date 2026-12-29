import com.simoneluconi.gccamera.ui.widget.FilmWindGesture;

/** Host checks for the actual gesture classifier used by NegativeTabView. */
public class FilmWindGestureTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
    public static void main(String[] args) {
        var g = new FilmWindGesture();
        for (int q = 0; q < 4; q++) {
            float x = new float[]{72,0,-72,0}[q];
            float y = new float[]{0,72,0,-72}[q];
            g.start(10,10,q,160,1);
            check(Math.abs(g.progress(10+x*.5f,10+y*.5f)-.5f)<.001f,"half stroke "+q);
            check(g.finish(10+x,10+y),"rightward release "+q);
            check(!g.finish(10+x,10+y),"cannot wind twice "+q);
            g.start(10,10,q,160,1);
            check(!g.finish(10-x,10-y),"wrong direction "+q);
            g.start(10,10,q,160,1);
            check(!g.finish(10-y,10+x),"cross axis "+q);
        }
        g.start(10,10,0,160,1);
        check(!g.finish(10,10),"tap not wind");
        g.start(0,0,0,160,1);
        check(!g.finish(45,0),"short stroke");
        g.start(0,0,0,160,1);
        check(g.progress(85,0)==1f,"full progress");
        check(!g.finish(20,0),"reversed before release");
        g.start(0,0,0,160,1);
        g.progress(80,0);
        g.cancel();
        check(!g.finish(80,0),"cancel never winds");
        g.start(0,0,0,160,1);
        g.progress(0,40);
        check(!g.finish(80,0),"cross axis cannot recover");
        g.start(0,0,1,42,1);
        check(g.finish(0,26),"narrow portrait stroke");
        g.start(0,0,0,320,2);
        check(!g.finish(100,0),"density-scaled short stroke");
        g.start(0,0,0,320,2);
        check(g.finish(144,0),"density-scaled full stroke");
        g.start(0,0,0,160,1);
        check(g.finish(72,10),"slight perpendicular drift tolerated");
        System.out.println(checks+" film wind gesture decisions passed");
    }
}
