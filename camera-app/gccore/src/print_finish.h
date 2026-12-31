#pragma once
#include "date_imprint.h"
#include <cstdlib>

namespace gccore::detail {
// Roll development and alternate prints. Four 2-bit levels (leak, drift, dust, scratch),
// border and frame number bits, then six frame bits and a 15-bit seed.
struct PrintFinish {
    unsigned bits;
    int width,height,channels;
    static unsigned mix(unsigned x) {
        x^=x>>16; x*=0x7feb352du; x^=x>>15; x*=0x846ca68bu; return x^(x>>16);
    }
    void row(uint8_t* data,int y,int orientation) const {
        const unsigned seed=mix(bits>>10);
        const int leak=bits&3, drift=(bits>>2)&3, dust=(bits>>4)&3, scratch=(bits>>6)&3;
        const int gain=256+drift*(int(seed%13)-6);
        const int shortEdge=std::min(width,height);
        const int border=std::max(1,shortEdge/48);
        const int span=std::max(1,width/4);
        const int line=mix(seed)%width;
        const int frame=(bits>>10)&63;
        char label[9]={char('0'+frame/10),char('0'+frame%10),'0','0','0','0','0','0',0};
        DateImprint mark(label,orientation,width,height);
        mark.scale=std::max(1,border/10);
        const int displayH=orientation>=5?width:height;
        // Border/number-only rolls need no per-pixel transform in the interior.
        // In projected coordinates the glyph occupies 12 by 7 cells.
        const int left=border, top=displayH-border+mark.scale;
        int first=0,last=0;
        if(bits&512) {
            int u,v;
            mark.display(0,y,u,v);
            const bool vertical=orientation>=5;
            const int constant=vertical?u:v;
            const int low=vertical?left:top;
            if(constant>=low && constant<low+(vertical?12:7)*mark.scale) {
                const int start=vertical?top:left;
                const int end=start+(vertical?7:12)*mark.scale;
                const bool reverse=orientation==2 || orientation==3 || orientation==7 || orientation==8;
                first=std::clamp(reverse?width-end:start,0,width);
                last=std::clamp(reverse?width-start:end,0,width);
            }
        }
        const bool stripe=scratch && seed%4==0;
        if(!leak && gain==256 && !dust && !stripe) {
            if(bits&256) {
                if(y<border || y>=height-border) std::memset(data,15,width*channels);
                else {
                    std::memset(data,15,border*channels);
                    std::memset(data+(width-border)*channels,15,border*channels);
                }
            }
            for(int x=first;x<last;++x) {
                int u,v;mark.display(x,y,u,v);
                if(!mark.ink(u-left,v-top))continue;
                auto* pixel=data+x*channels;
                if(channels==1)pixel[0]=215;
                else {pixel[0]=240;pixel[1]=183;pixel[2]=91;}
            }
            return;
        }
        for(int x=0;x<width;++x) {
            int edge=(seed&1)?x:width-1-x;
            int flare=(leak && edge<span)?leak*(span-edge)*128/span:0;
            flare=flare*flare/1280;
            const bool scratchHere=stripe && std::abs(x-line)<=shortEdge/3000;
            const bool speck=dust && mix(seed+unsigned(x/2)+unsigned(y/2)*65536u)%100000u<unsigned(dust);
            const bool rim=(bits&256) && std::min(std::min(x,width-1-x),std::min(y,height-1-y))<border;
            bool ink=false;
            if(x>=first && x<last) {
                int u,v;mark.display(x,y,u,v);
                u-=border; v-=displayH-border+mark.scale;
                ink=u<12*mark.scale && mark.ink(u,v);
            }
            for(int c=0;c<channels;++c) {
                int a=data[x*channels+c]*gain/256;
                a+=(channels==1?flare/2:flare>>(2*c));
                if(scratchHere) a+=scratch*16;
                if(speck) a=225;
                if(rim) a=15;
                if(ink) a=channels==1?215:(c==0?240:c==1?183:91);
                data[x*channels+c]=uint8_t(std::min(255,a));
            }
        }
    }
};
}
