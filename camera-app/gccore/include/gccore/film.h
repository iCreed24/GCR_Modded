#pragma once
#include <cstddef>
#include <cstdint>

namespace gccore {
// Original fixed-point transforms in display-referred RGB; stable style IDs match FilmSimulation.
struct FilmRecipe {
    int base=0, contrast=0, saturation=0, warmth=0, tint=0, shadows=0, highlights=0, grain=0;
};
bool validFilm(int style);
bool validRecipe(const FilmRecipe& recipe);
void filmPixel(int style, uint8_t& r, uint8_t& g, uint8_t& b);
// Sample every other pixel (width and height even). Output ARGB pixels for Android.
bool filmPreview(const uint8_t* nv21, size_t size, int w, int h, int style, uint32_t* output, size_t count, const FilmRecipe* recipe = nullptr);
// Optional success-only stage timings (microseconds). They include libjpeg
// setup/finish but exclude JNI byte-array transfer and MediaStore operations.
struct FilmTimings { uint64_t decodeUs=0, gradeUs=0, encodeUs=0; };
// Stream a full-size JPEG through one RGB scanline. Caller owns *out with free().
bool filmJpeg(const uint8_t* input, size_t size, int style, int quality, unsigned char** out, unsigned long* outSize, const FilmRecipe* recipe = nullptr, FilmTimings* timings = nullptr);
}
