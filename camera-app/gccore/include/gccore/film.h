#pragma once
#include <cstddef>
#include <cstdint>

namespace gccore {
// Original fixed-point transforms in display-referred RGB; stable style IDs match FilmSimulation.
bool validFilm(int style);
void filmPixel(int style, uint8_t& r, uint8_t& g, uint8_t& b);
// Sample every other pixel (width and height even). Output ARGB pixels for Android.
bool filmPreview(const uint8_t* nv21, size_t size, int w, int h, int style, uint32_t* output, size_t count);
// Stream a full-size JPEG through one RGB scanline. Caller owns *out with free().
bool filmJpeg(const uint8_t* input, size_t size, int style, int quality, unsigned char** out, unsigned long* outSize);
}
