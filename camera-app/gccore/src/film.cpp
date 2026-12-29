#include "gccore/film.h"
#include "film_fast.h"

namespace gccore {
using detail::clip;
using detail::filmPixelFast;
bool validFilm(int style) { return style >= 1 && style <= 4; }
void filmPixel(int style, uint8_t& r, uint8_t& g, uint8_t& b) {
    switch (style) {
        case 1: filmPixelFast<1>(r,g,b); break;
        case 2: filmPixelFast<2>(r,g,b); break;
        case 3: filmPixelFast<3>(r,g,b); break;
        case 4: filmPixelFast<4>(r,g,b); break;
        default: break;
    }
}

template<int Style> static void previewFast(const uint8_t* nv21, int w, int h, uint32_t* output) {
    const size_t pixels = static_cast<size_t>(w)*h;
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
            filmPixelFast<Style>(r, g, b);
            *output++ = 0xff000000u | (static_cast<uint32_t>(r)<<16) | (static_cast<uint32_t>(g)<<8) | b;
        }
    }
}
bool filmPreview(const uint8_t* nv21, size_t size, int w, int h, int style, uint32_t* output, size_t count) {
    if (!nv21 || !output || !validFilm(style) || w < 2 || h < 2 || w > 4096 || h > 4096 || w%2 || h%2) return false;
    const size_t pixels = static_cast<size_t>(w)*h;
    if (size < pixels*3/2 || count < pixels/4) return false;
    switch (style) {
        case 1: previewFast<1>(nv21,w,h,output); break;
        case 2: previewFast<2>(nv21,w,h,output); break;
        case 3: previewFast<3>(nv21,w,h,output); break;
        case 4: previewFast<4>(nv21,w,h,output); break;
        default: return false;
    }
    return true;
}
}
