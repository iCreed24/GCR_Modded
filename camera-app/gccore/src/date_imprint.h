#pragma once
#include <algorithm>
#include <cstdint>
#include <cstring>

namespace gccore::detail {
// Five by seven pixel font, enlarged proportional to image size. RGB stamps
// are amber; monochrome stamps are light gray. Draw in displayed EXIF space.
struct DateImprint {
    const char* text;
    int orientation,w,h,scale,x0,y0;
    static constexpr int units=47; // 8 glyphs, one blank column between each
    static bool valid(const char* s,int o) {
        if(!s || std::strlen(s)!=8 || o<1 || o>8) return false;
        for(int i=0;i<8;++i)
            if(i==2 || i==5 ? s[i]!='.' : s[i]<'0' || s[i]>'9') return false;
        return true;
    }
    DateImprint(const char* s,int o,int width,int height):text(s),orientation(o),w(width),h(height) {
        const int dw=o>=5?h:w,dh=o>=5?w:h;
        scale=std::max(1,std::min(dw,dh)/250);
        // Tiny images cannot fit a legible imprint; report render failure.
        const int margin=std::max(2,std::min(dw,dh)/35);
        x0=dw-margin-units*scale;
        y0=dh-margin-7*scale;
    }
    bool fits() const {return x0>=1 && y0>=1;}
    void display(int x,int y,int& u,int& v) const {
        switch(orientation) {
            case 2:u=w-1-x;v=y;break;
            case 3:u=w-1-x;v=h-1-y;break;
            case 4:u=x;v=h-1-y;break;
            case 5:u=y;v=x;break;
            case 6:u=h-1-y;v=x;break;
            case 7:u=h-1-y;v=w-1-x;break;
            case 8:u=y;v=w-1-x;break;
            default:u=x;v=y;break;
        }
    }
    bool ink(int u,int v) const {
        static constexpr uint8_t font[11][7]={
            {14,17,19,21,25,17,14}, {4,12,4,4,4,4,14},
            {14,17,1,2,4,8,31}, {30,1,1,14,1,1,30},
            {2,6,10,18,31,2,2}, {31,16,16,30,1,1,30},
            {14,16,16,30,17,17,14}, {31,1,2,4,8,8,8},
            {14,17,17,14,17,17,14}, {14,17,17,15,1,1,14},
            {0,0,0,0,0,6,6}
        };
        if(u<0 || v<0 || u>=units*scale || v>=7*scale) return false;
        const int gx=u/scale,gy=v/scale;
        if(gx%6==5) return false;
        const char ch=text[gx/6];
        return (font[ch=='.'?10:ch-'0'][gy] & (1<<(4-gx%6)))!=0;
    }
    // Map only the row segment intersecting the stamp, including a small shadow.
    // No allocation, no full-frame loop, and no libjpeg state mutation.
    void row(uint8_t* pixels,int y,bool mono) const {
        const int shadow=std::max(1,scale/4);
        int u0,v0,u1,v1;display(0,y,u0,v0);display(w-1,y,u1,v1);
        const bool horizontal=u0!=u1;
        const int fixed=horizontal?v0:u0;
        const int lower=horizontal?y0:x0;
        const int upper=lower+(horizontal?7:units)*scale+shadow;
        if(fixed<lower || fixed>=upper)return;
        const int start=horizontal?x0:y0;
        const int end=start+(horizontal?units:7)*scale+shadow-1;
        const int a=horizontal?u0:v0,b=horizontal?u1:v1;
        const int left=std::max(0,a<b?start-a:a-end);
        const int right=std::min(w-1,a<b?end-a:a-start);
        for(int x=left;x<=right;++x) {
            int u,v;display(x,y,u,v);u-=x0;v-=y0;
            bool lit=ink(u,v);
            bool dark=!lit && ink(u-shadow,v-shadow);
            if(!lit && !dark)continue;
            auto* p=pixels+x*(mono?1:3);
            if(dark) {for(int c=0;c<(mono?1:3);++c)p[c]=p[c]/3;continue;}
            if(mono)p[0]=240;
            else {p[0]=255;p[1]=150;p[2]=52;}
        }
    }
};
}
