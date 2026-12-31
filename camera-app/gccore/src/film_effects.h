#pragma once
#include "film_fast.h"
#include <array>
#include <cstdint>
#include <algorithm>
#include <cstdlib>

namespace gccore::detail {
inline bool spatialEffects(const FilmRecipe& r) { return r.halation || r.bloom || r.softness; }
inline bool hasEffects(const FilmRecipe& r) { return spatialEffects(r) || r.vignette || (r.organic && r.grain); }
inline FilmRecipe baseGrade(FilmRecipe r) { if(r.organic) r.grain=0; return r; }

// Fixed bounded workspace, independent of capture pixel count (max 192^2
// grid, plus coordinates for 8192 pixels per axis). Analysis is immutable
// after finish(), so JPEG grade workers can share it without locks.
class FilmEffects {
    static constexpr int EDGE=192, CELLS=EDGE*EDGE, MAX=8192;
    using Plane=std::array<uint8_t,CELLS>;
    struct Coord { uint16_t index=0, fraction=0, radial=0; };
    FilmRecipe recipe;
    bool mono;
    const bool select;
    const int coarseWeight;
    Plane bright{}, halo{}, bloom{}, red{}, green{}, blue{}, scratch{};
    std::array<Coord,MAX> xs{},ys{};
    std::array<uint8_t,256> amplitude{};
    static void axis(Coord* dst,int n,int grid) {
        for(int x=0;x<n;++x) {
            const int v=std::clamp(((2*x+1)*grid*128)/n-128,0,(grid-1)*256);
            const int t=std::abs(((2*x+1)*256)/n-256);
            dst[x]={static_cast<uint16_t>(v/256),static_cast<uint16_t>(v%256),static_cast<uint16_t>((t*t+128)/256)};
        }
    }
    void blur(Plane& p,int radius) {
        const int span=radius*2+1;
        for(int y=0;y<gh;++y) {
            int sum=0;
            for(int k=-radius;k<=radius;++k) sum+=p[y*gw+std::clamp(k,0,gw-1)];
            for(int x=0;x<gw;++x) {
                scratch[y*gw+x]=static_cast<uint8_t>((sum+span/2)/span);
                sum+=p[y*gw+std::min(gw-1,x+radius+1)]-p[y*gw+std::max(0,x-radius)];
            }
        }
        for(int x=0;x<gw;++x) {
            int sum=0;
            for(int k=-radius;k<=radius;++k) sum+=scratch[std::clamp(k,0,gh-1)*gw+x];
            for(int y=0;y<gh;++y) {
                p[y*gw+x]=static_cast<uint8_t>((sum+span/2)/span);
                sum+=scratch[std::min(gh-1,y+radius+1)*gw+x]-scratch[std::max(0,y-radius)*gw+x];
            }
        }
    }
    int interpolate(const Plane& p,const Coord& x,const Coord& y) const {
        const int x2=std::min(gw-1,int(x.index)+1),y2=std::min(gh-1,int(y.index)+1);
        const int a=(p[y.index*gw+x.index]*(256-x.fraction)+p[y.index*gw+x2]*x.fraction+128)>>8;
        const int b=(p[y2*gw+x.index]*(256-x.fraction)+p[y2*gw+x2]*x.fraction+128)>>8;
        return (a*(256-y.fraction)+b*y.fraction+128)>>8;
    }
    static uint32_t hash(uint32_t x,uint32_t y) {
        uint32_t h=x*0x9e3779b1u ^ y*0x85ebca6bu;
        h^=h>>16; h*=0x7feb352du; h^=h>>15;
        return h;
    }
public:
    int gw,gh;
    FilmEffects(const FilmRecipe& r,int w,int h,bool m) : recipe(r),mono(m),select(selectBase(r.base)),
        coarseWeight(r.base==104 ? 3 : r.base==101 ? 2 : 1) {
        const int longest=std::max(w,h);
        const int edge=std::min(EDGE,longest);
        gw=std::max(1,w*edge/longest); gh=std::max(1,h*edge/longest);
        axis(xs.data(),w,gw); axis(ys.data(),h,gh);
        for(int i=0;i<256;++i) {
            // Midtone-weighted noise, weaker at both extremes.
            if (select) {
                // Smooth bell, bounded highlights and shadows. 500T has larger clusters.
                const int strength = r.base==102 ? 5 : r.base==103 ? 6 : r.base==101 ? 7 : 8;
                amplitude[i]=static_cast<uint8_t>((r.grain*strength*i*(255-i)+8128)/16256);
                continue;
            }
            amplitude[i]=static_cast<uint8_t>(r.grain*(24+std::min(i,255-i))/24);
        }
    }
    int sampleX(int gx,int sourceWidth) const { return ((2*gx+1)*sourceWidth)/(2*gw); }
    int sampleY(int gy,int sourceHeight) const { return ((2*gy+1)*sourceHeight)/(2*gh); }
    void sample(int x,int y,uint8_t r,uint8_t g,uint8_t b,const RecipeTransform& grade) {
        const int i=y*gw+x;
        // Exposure-derived luminance, not a red-only color threshold.
        if(recipe.halation || recipe.bloom) {
            if (select) {
                // Start gently near the brightest sources, before the LUT shoulder.
                const int t=clip((luma(r,g,b)-192)*255/63);
                bright[i]=clip((t*t*(765-2*t)+32512)/65025);
            } else bright[i]=clip((luma(r,g,b)-184)*255/71);
        }
        if(recipe.softness) {
            grade.dispatch([&](auto base,auto) { grade.pixel<decltype(base)::value,false>(r,g,b,0,0); });
            red[i]=r; green[i]=g; blue[i]=b;
        }
    }
    void finish() {
        if(recipe.halation) { halo=bright; blur(halo,2); blur(halo,2); }
        if(recipe.bloom) { bloom=bright; blur(bloom,4); blur(bloom,4); }
        if(recipe.softness) { blur(red,1); blur(green,1); blur(blue,1); }
    }
    void pixel(uint8_t& r,uint8_t& g,uint8_t& b,int x,int y) const {
        const auto& cx=xs[x]; const auto& cy=ys[y];
        if(recipe.softness) {
            // Subtle low-frequency diffusion, not optical deconvolution.
            const int a=recipe.softness*4;
            r=clip((r*(256-a)+interpolate(red,cx,cy)*a+128)>>8);
            g=clip((g*(256-a)+interpolate(green,cx,cy)*a+128)>>8);
            b=clip((b*(256-a)+interpolate(blue,cx,cy)*a+128)>>8);
        }
        if(recipe.halation || recipe.bloom) {
            // Fade scatter on already bright surfaces. Keep old recipes bit-exact.
            const int room=select ? std::clamp(210-luma(r,g,b),0,150) : 255-luma(r,g,b);
            const int h=recipe.halation ? (interpolate(halo,cx,cy)*recipe.halation*room)>>11 : 0;
            const int k=recipe.bloom ? (interpolate(bloom,cx,cy)*recipe.bloom*room)>>11 : 0;
            if(mono) r=g=b=clip(r+k+h/2);
            else {
                r=clip(r+k+h); g=clip(g+k+h/4); b=clip(b+k+h/12);
            }
        }
        if(recipe.vignette) {
            const int edge=std::max(0,int(cx.radial)+int(cy.radial)-128);
            const int scale=256-(edge*recipe.vignette/24); // <= 25% corner darkening
            r=clip((r*scale+128)>>8); g=clip((g*scale+128)>>8); b=clip((b*scale+128)>>8);
        }
        if(recipe.organic && recipe.grain) {
            // Two spatial scales, same noise for all channels. Preview uses its
            // own pixel coordinates, so grain is a visible approximation, not
            // an exact downsample of the final capture.
            const int fine=int(hash(x,y)&255);
            const int coarse=int(hash(x/2+19,y/2+7)&255);
            const int amp=amplitude[luma(r,g,b)];
            int v;
            if (select) {
                // Offset coarse lattices so grain doesn't divide into uniform 2x2 blocks.
                const int offset=int(hash((x+1)/2+71,(y+1)/2+37)&255);
                const int n=(8-2*coarseWeight)*fine + coarseWeight*(coarse+offset)-1020;
                v=(n*amp + (n<0 ? -512 : 512))/1024;
            } else v=(fine+coarse-256)*amp/256;
            r=clip(r+v); g=clip(g+v); b=clip(b+v);
        }
        if(mono) g=b=r;
    }
};
}
