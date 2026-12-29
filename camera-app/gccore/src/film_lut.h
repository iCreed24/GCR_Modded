#pragma once
#include "gccore/film.h"
#include <algorithm>
#include <array>
#include <cstdint>
#if defined(__ARM_NEON) && !defined(GC_LUT_FORCE_SCALAR)
#include <arm_neon.h>
#endif

namespace gccore::detail {
constexpr int LUT_EDGE=13;
constexpr int LUT_VALUES=LUT_EDGE*LUT_EDGE*LUT_EDGE*3;
constexpr int LUT_FIRST=5, LUT_LAST=10;
constexpr bool monoBase(int base) { return base==1 || base==2 || base==9 || base==10; }
const uint8_t* filmLutData(int base);
constexpr int LUT_NODES=LUT_EDGE*LUT_EDGE*LUT_EDGE;
// 16-bit lanes contain unsigned 8-bit knots. Four weighted vertices with
// weights summing to 256 never overflow a lane, even after rounding.
struct PackedFilmLut {
    alignas(8) uint64_t color[LUT_NODES]{};
    uint8_t gray[LUT_NODES]{};
};
const PackedFilmLut* filmPackedLutData(int base);
inline void packFilmLut(const uint8_t* src,PackedFilmLut& dst) {
    for(int i=0;i<LUT_NODES;++i) {
        dst.color[i]=uint64_t(src[3*i]) | (uint64_t(src[3*i+1])<<16) | (uint64_t(src[3*i+2])<<32);
        dst.gray[i]=src[3*i];
    }
}

// Coordinates in .cube order: R fastest, then G, then B. Weights sum
// to 256. Tetrahedral interpolation needs only four neighbouring knots.
struct LutCoord { int index, fraction; };
constexpr auto lutCoordinates() {
    std::array<LutCoord,256> coords{};
    for (int v=0; v<256; ++v) {
        const int scaled=(v*(LUT_EDGE-1)*256+127)/255;
        const int i=scaled/256 < LUT_EDGE-1 ? scaled/256 : LUT_EDGE-2;
        coords[v]={i,scaled-i*256};
    }
    return coords;
}
inline constexpr auto lutCoords=lutCoordinates();
template<bool Mono> inline void lutPixel(const uint8_t* table,uint8_t& r,uint8_t& g,uint8_t& b) {
    const auto cr=lutCoords[r], cg=lutCoords[g], cb=lutCoords[b];
    const auto* p=table+3*(cr.index+LUT_EDGE*(cg.index+LUT_EDGE*cb.index));
    int a=cr.fraction, d=cg.fraction, c=cb.fraction;
    int sa=3, sd=3*LUT_EDGE, sc=3*LUT_EDGE*LUT_EDGE;
    // Descending fractional coordinates identify the containing tetrahedron.
    if (a<d) { std::swap(a,d); std::swap(sa,sd); }
    if (d<c) { std::swap(d,c); std::swap(sd,sc); }
    if (a<d) { std::swap(a,d); std::swap(sa,sd); }
    const auto* q=p+sa;
    const auto* t=q+sd;
    const auto* u=t+sc;
    auto channel=[&](int i) {
        return static_cast<uint8_t>((p[i]*(256-a)+q[i]*(a-d)+t[i]*(d-c)+u[i]*c+128)>>8);
    };
    r=channel(0);
    if constexpr (Mono) g=b=r;
    else { g=channel(1); b=channel(2); }
}
// Axis offsets are precomputed: no per-pixel index multiplications.
template<int Stride> constexpr auto lutAxis() {
    auto a=lutCoordinates();
    for(auto& v:a) v.index*=Stride;
    return a;
}
inline constexpr auto lutR=lutAxis<1>(), lutG=lutAxis<LUT_EDGE>(), lutB=lutAxis<LUT_EDGE*LUT_EDGE>();
struct TetraWeights { int first,second,a,d,c; };
inline TetraWeights tetraWeightsBranchless(int r,int g,int b) {
    constexpr int R=1,G=LUT_EDGE,B=LUT_EDGE*LUT_EDGE;
    // Three comparisons encode all six possible axis orders. The table
    // eliminates unpredictable branches on textured/colorful scenes.
    constexpr int first[8]={B,B,G,0,0,R,G,R};
    constexpr int second[8]={B+G,B+R,G+B,0,0,R+B,G+R,R+G};
    const int order=(r>=g) | ((g>=b)<<1) | ((r>=b)<<2);
    const int a=std::max(std::max(r,g),b),c=std::min(std::min(r,g),b);
    return {first[order],second[order],a,r+g+b-a-c,c};
}
inline TetraWeights tetraWeights(int r,int g,int b) {
    constexpr int R=1,G=LUT_EDGE,B=LUT_EDGE*LUT_EDGE;
    if(r>=g) {
        if(g>=b) return {R,R+G,r,g,b};
        if(r>=b) return {R,R+B,r,b,g};
        return {B,B+R,b,r,g};
    }
    if(r>=b) return {G,G+R,g,r,b};
    if(g>=b) return {G,G+B,g,b,r};
    return {B,B+G,b,g,r};
}
template<bool Mono,bool Preview=false> inline void packedLutPixel(const PackedFilmLut& table,uint8_t& r,uint8_t& g,uint8_t& b) {
    const auto cr=lutR[r],cg=lutG[g],cb=lutB[b];
    const int offset=cr.index+cg.index+cb.index;
    // Preview input has noisy colors; JPEG scanlines usually have
    // local continuity. The two equivalent order selectors favor each.
    const auto t=Preview ? tetraWeightsBranchless(cr.fraction,cg.fraction,cb.fraction)
                         : tetraWeights(cr.fraction,cg.fraction,cb.fraction);
    constexpr int last=1+LUT_EDGE+LUT_EDGE*LUT_EDGE;
    const int w0=256-t.a,w1=t.a-t.d,w2=t.d-t.c,w3=t.c;
    if constexpr (Mono) {
        const auto* p=table.gray+offset;
        r=g=b=static_cast<uint8_t>((p[0]*w0+p[t.first]*w1+p[t.second]*w2+p[last]*w3+128)>>8);
    } else {
        const auto* p=table.color+offset;
#if defined(__ARM_NEON) && !defined(GC_LUT_FORCE_SCALAR)
        // ARMv7 NEON: four unsigned 16-bit lanes; integer-only, exactly
        // the same rounding as the scalar kernel. Unaligned accesses are
        // avoided by the 8-byte knot array and whole-node offsets.
        auto load=[](const uint64_t* v){return vreinterpret_u16_u64(vld1_u64(v));};
        uint16x4_t v=vmul_n_u16(load(p),static_cast<uint16_t>(w0));
        v=vmla_n_u16(v,load(p+t.first),static_cast<uint16_t>(w1));
        v=vmla_n_u16(v,load(p+t.second),static_cast<uint16_t>(w2));
        v=vmla_n_u16(v,load(p+last),static_cast<uint16_t>(w3));
        v=vshr_n_u16(vadd_u16(v,vdup_n_u16(128)),8);
        r=vget_lane_u16(v,0); g=vget_lane_u16(v,1); b=vget_lane_u16(v,2);
#elif UINTPTR_MAX >= UINT64_MAX && !defined(GC_LUT_TEST_32BIT)
        const uint64_t v=p[0]*w0+p[t.first]*w1+p[t.second]*w2+p[last]*w3+0x008000800080ULL;
        r=static_cast<uint8_t>(v>>8);g=static_cast<uint8_t>(v>>24);b=static_cast<uint8_t>(v>>40);
#else
        // 32-bit non-NEON fallback: two RG lanes plus one B lane.
        const auto p0=p[0],p1=p[t.first],p2=p[t.second],p3=p[last];
        const uint32_t rg=uint32_t(p0)*w0+uint32_t(p1)*w1+uint32_t(p2)*w2+uint32_t(p3)*w3+0x00800080u;
        const uint32_t blue=uint32_t(p0>>32)*w0+uint32_t(p1>>32)*w1+uint32_t(p2>>32)*w2+uint32_t(p3>>32)*w3+128;
        r=static_cast<uint8_t>(rg>>8);g=static_cast<uint8_t>(rg>>24);b=static_cast<uint8_t>(blue>>8);
#endif
    }
}

}
