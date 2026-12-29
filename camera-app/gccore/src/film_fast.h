#pragma once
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
}
