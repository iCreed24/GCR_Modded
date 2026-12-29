#include "gccore/film.h"
#include <algorithm>

namespace gccore {
namespace {
inline uint8_t clip(int x) { return static_cast<uint8_t>(std::clamp(x, 0, 255)); }
inline int luma(int r, int g, int b) { return (54*r + 183*g + 19*b + 128) >> 8; }
}

bool validFilm(int style) { return style >= 1 && style <= 4; }

void filmPixel(int style, uint8_t& r, uint8_t& g, uint8_t& b) {
    const int red = r, green = g, blue = b;
    const int y = luma(red, green, blue);
    switch (style) {
        case 1: { // Classic B&W: a slight red filter, open shadows.
            const int v = (90*red + 148*green + 18*blue + 128) >> 8;
            r = g = b = clip(8 + (v*239 + 127)/255);
            break;
        }
        case 2: { // Contrast B&W: stronger separation with a yellow filter.
            const int v = (112*red + 128*green + 16*blue + 128) >> 8;
            r = g = b = clip(128 + (v-128)*135/100);
            break;
        }
        case 3: { // Pastel negative: reduced chroma, subtle warm highlights.
            const int lift = 12 + y*4/255;
            r = clip(lift + (y*28 + red*72)*89/10000 + y*6/255);
            g = clip(lift + (y*24 + green*76)*89/10000);
            b = clip(lift + (y*32 + blue*68)*89/10000 - y*5/255);
            break;
        }
        case 4: { // Cinema soft: teal shadows, warm highlights, softer white.
            const int shadow = (255-y)*(255-y)/255;
            const int high = y*y/255;
            r = clip(10 + (y*20 + red*80)*91/10000 - shadow*10/255 + high*12/255);
            g = clip(10 + (y*20 + green*80)*91/10000 + shadow*7/255);
            b = clip(10 + (y*20 + blue*80)*91/10000 + shadow*13/255 - high*7/255);
            break;
        }
        default: break;
    }
}

bool filmPreview(const uint8_t* nv21, size_t size, int w, int h, int style, uint32_t* output, size_t count) {
    if (!nv21 || !output || !validFilm(style) || w < 2 || h < 2 || w > 4096 || h > 4096 || w%2 || h%2) return false;
    const size_t pixels = static_cast<size_t>(w)*h;
    if (size < pixels*3/2 || count < pixels/4) return false;
    for (int y = 0; y < h; y += 2) {
        for (int x = 0; x < w; x += 2) {
            const size_t uv = pixels + static_cast<size_t>(y/2)*w + x;
            // Android NV21, BT.601 limited-range assumption; validate against device JPEG.
            const int c = std::max(0, static_cast<int>(nv21[static_cast<size_t>(y)*w+x])-16);
            const int v = static_cast<int>(nv21[uv])-128;
            const int u = static_cast<int>(nv21[uv+1])-128;
            uint8_t r = clip((298*c+409*v+128)/256);
            uint8_t g = clip((298*c-100*u-208*v+128)/256);
            uint8_t b = clip((298*c+516*u+128)/256);
            filmPixel(style, r, g, b);
            *output++ = 0xff000000u | (static_cast<uint32_t>(r)<<16) | (static_cast<uint32_t>(g)<<8) | b;
        }
    }
    return true;
}
}
