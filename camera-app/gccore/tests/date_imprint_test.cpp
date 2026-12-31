#include "../src/date_imprint.h"
#include "../src/print_finish.h"
#include <cassert>
#include <cstdio>
#include <vector>

using gccore::detail::DateImprint;
int main() {
    assert(DateImprint::valid("26.12.29",1));
    assert(!DateImprint::valid("2026.12.29",1));
    assert(!DateImprint::valid("AA.BB.CC",1));
    assert(!DateImprint::valid("26.12.29",9));
    assert(!DateImprint("26.12.29",1,32,32).fits());
    constexpr int W=800,H=600;
    // Validate all EXIF orientations by independently mapping displayed to raw
    // coordinates. No pixels outside the stamp (or shadow) may change.
    for(int orientation=1;orientation<=8;++orientation) {
        DateImprint stamp("26.12.29",orientation,W,H);
        assert(stamp.fits());
        for(bool mono:{false,true}) {
            const int channels=mono?1:3;
            std::vector<uint8_t> raw(W*H*channels,100);
            for(int y=0;y<H;++y)stamp.row(&raw[y*W*channels],y,mono);
            const int dw=orientation>=5?H:W,dh=orientation>=5?W:H;
            // The finish shortcut must keep its border and number in display space.
            gccore::detail::PrintFinish finish{(23u<<10)|768u,W,H,channels};
            std::vector<uint8_t> print(W*H*channels,100);
            for(int y=0;y<H;++y)finish.row(&print[y*W*channels],y,orientation);
            const int border=std::min(W,H)/48;
            DateImprint frame("23000000",orientation,W,H);
            frame.scale=std::max(1,border/10);
            int lit=0,dark=0;
            for(int v=0;v<dh;++v)for(int u=0;u<dw;++u) {
                int x=u,y=v;
                switch(orientation) {
                    case 2:x=W-1-u;break;
                    case 3:x=W-1-u;y=H-1-v;break;
                    case 4:y=H-1-v;break;
                    case 5:x=v;y=u;break;
                    case 6:x=v;y=H-1-u;break;
                    case 7:x=W-1-v;y=H-1-u;break;
                    case 8:x=W-1-v;y=u;break;
                }
                const bool rim=std::min({u,v,dw-1-u,dh-1-v})<border;
                const bool number=u-border<12*frame.scale && frame.ink(u-border,v-dh+border-frame.scale);
                for(int k=0;k<channels;k++) {
                    const int expected=number?(mono?215:(k==0?240:k==1?183:91)):(rim?15:100);
                    assert(print[(y*W+x)*channels+k]==expected);
                }
                int a=u-stamp.x0,b=v-stamp.y0,shadow=std::max(1,stamp.scale/4);
                bool ink=stamp.ink(a,b),shade=!ink && stamp.ink(a-shadow,b-shadow);
                const auto* p=&raw[(y*W+x)*channels];
                if(ink) {assert(p[0]==(mono?240:255));if(!mono)assert(p[1]==150 && p[2]==52);++lit;}
                else if(shade) {for(int c=0;c<channels;++c)assert(p[c]==33);++dark;}
                else {for(int c=0;c<channels;++c)assert(p[c]==100);}
            }
            assert(lit>0 && dark>0);
        }
    }
    puts("Date imprint: all 8 EXIF orientations, RGB/mono, bounds and invalid input passed");
}
