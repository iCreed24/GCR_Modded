import com.simoneluconi.gccamera.ui.widget.FinderGeometry;
import java.util.Arrays;

public final class FinderGeometryTest {
    public static void main(String[] args) {
        int checks=0;
        for(int[] size:new int[][]{{960,720},{480,360},{901,677}}) {
            for(int strip:new int[]{0,28,56}) {
                for(int q=0;q<4;q++) {
                    int w=size[0], h=size[1];
                    int[] r=FinderGeometry.imageRect(w,h,strip,q);
                    int l=r[0],t=r[1],iw=r[2],ih=r[3];
                    require(iw*3==ih*4,"4:3 "+Arrays.toString(r));
                    require(l>=0 && t>=0 && l+iw<=w && t+ih<=h,"contained");
                    require(q!=0 || t+ih<=h-strip,"bottom");
                    require(q!=1 || l>=strip,"left");
                    require(q!=2 || t>=strip,"top");
                    require(q!=3 || l+iw<=w-strip,"right");
                    int aw=w-(q%2==1?strip:0), ah=h-(q%2==0?strip:0);
                    require(iw+4>aw || ih+3>ah,"maximal fit");
                    checks++;
                }
            }
        }
        System.out.println(checks+" finder geometry cases passed");
    }
    private static void require(boolean condition,String msg) {
        if(!condition) throw new AssertionError(msg);
    }
}
