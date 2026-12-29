#include "../src/date_imprint.h"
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
