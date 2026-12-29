#pragma once
#include "gccore/film.h"
#include <algorithm>
#include <cstdint>

namespace gccore::detail {
inline uint8_t clip(int x) { return static_cast<uint8_t>(std::clamp(x, 0, 255)); }
inline int luma(int r, int g, int b) { return (54*r + 183*g + 19*b + 128) >> 8; }
template<int Style> inline void filmPixelFast(uint8_t& r, uint8_t& g, uint8_t& b) {
    const int red = r, green = g, blue = b;
    if constexpr (Style == 1) { // Classic B&W: a slight red filter, open shadows.
        const int v = (90*red + 148*green + 18*blue + 128) >> 8;
        r = g = b = clip(8 + (v*239 + 127)/255);
    } else if constexpr (Style == 2) { // Contrast B&W: stronger separation with a yellow filter.
        const int v = (112*red + 128*green + 16*blue + 128) >> 8;
        r = g = b = clip(128 + (v-128)*135/100);
    } else if constexpr (Style == 3) { // Pastel negative: reduced chroma, subtle warm highlights.
        const int y = luma(red, green, blue);
        const int lift = 12 + y*4/255;
        r = clip(lift + (y*28 + red*72)*89/10000 + y*6/255);
        g = clip(lift + (y*24 + green*76)*89/10000);
        b = clip(lift + (y*32 + blue*68)*89/10000 - y*5/255);
    } else if constexpr (Style == 4) { // Cinema soft: teal shadows, warm highlights, softer white.
        const int y = luma(red, green, blue);
        const int shadow = (255-y)*(255-y)/255;
        const int high = y*y/255;
        r = clip(10 + (y*20 + red*80)*91/10000 - shadow*10/255 + high*12/255);
        g = clip(10 + (y*20 + green*80)*91/10000 + shadow*7/255);
        b = clip(10 + (y*20 + blue*80)*91/10000 + shadow*13/255 - high*7/255);
    }
}

// Custom looks reuse the established base transform, then apply a small fixed-point grade.
// All parameters are validated before construction; no allocations or floating point per pixel.
struct RecipeTransform {
    FilmRecipe recipe;
    uint8_t tone[256]{};
    int chroma;
    bool mono;
    explicit RecipeTransform(const FilmRecipe& r) : recipe(r), chroma(256 + 64*r.saturation),
        mono(r.base == 1 || r.base == 2) {
        for (int v=0; v<256; ++v) {
            const int lo=255-v;
            // Independent smooth highlight/shadow lifts and a midpoint contrast pivot.
            const int shadow = r.shadows*6*lo*lo/(255*255);
            const int high = r.highlights*6*v*v/(255*255);
            tone[v] = clip(128 + (v-128)*(256+32*r.contrast)/256 + shadow + high);
        }
    }
    inline void pixel(uint8_t& r, uint8_t& g, uint8_t& b, uint32_t x, uint32_t y) const {
        switch (recipe.base) {
            case 1: filmPixelFast<1>(r,g,b); break;
            case 2: filmPixelFast<2>(r,g,b); break;
            case 3: filmPixelFast<3>(r,g,b); break;
            case 4: filmPixelFast<4>(r,g,b); break;
        }
        int n=0;
        if (recipe.grain) {
            // Stable position-based noise: no temporal flickering or RNG state.
            uint32_t h=x*0x9e3779b1u ^ y*0x85ebca6bu;
            h ^= h>>16; h *= 0x7feb352du; h ^= h>>15;
            n=(static_cast<int>(h&255u)-128)*recipe.grain/32;
        }
        if (mono) { r=g=b=clip(tone[r]+n); return; }
        const int l=luma(r,g,b);
        const int red=l+(static_cast<int>(r)-l)*chroma/256;
        const int green=l+(static_cast<int>(g)-l)*chroma/256;
        const int blue=l+(static_cast<int>(b)-l)*chroma/256;
        r=clip(tone[clip(red+recipe.warmth*5+recipe.tint*2)]+n);
        g=clip(tone[clip(green-recipe.tint*4)]+n);
        b=clip(tone[clip(blue-recipe.warmth*5+recipe.tint*2)]+n);
    }
};
}
