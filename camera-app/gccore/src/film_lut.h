#pragma once
#include "gccore/film.h"
#include <algorithm>
#include <array>
#include <cstdint>

namespace gccore::detail {
constexpr int LUT_EDGE=13;
constexpr int LUT_VALUES=LUT_EDGE*LUT_EDGE*LUT_EDGE*3;
constexpr int LUT_FIRST=5, LUT_LAST=10;
constexpr bool monoBase(int base) { return base==1 || base==2 || base==9 || base==10; }
const uint8_t* filmLutData(int base);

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
}
