#pragma once
#include <cstddef>
#include <cstdint>

namespace gccore {
// Original fixed-point transforms in display-referred RGB; stable style IDs match FilmSimulation.
struct FilmRecipe {
    int base=0, contrast=0, saturation=0, warmth=0, tint=0, shadows=0, highlights=0, grain=0;
    int organic=0, halation=0, bloom=0, softness=0, vignette=0;
};
// Immutable 13^3 RGB tables, loaded once from the independently licensed APK asset.
bool installFilmLuts(const uint8_t* data, size_t size);
const char* filmLutKernel();
bool validFilm(int style);
bool validRecipe(const FilmRecipe& recipe);
void filmPixel(int style, uint8_t& r, uint8_t& g, uint8_t& b);
// Sample every first, second or third pixel (even input dimensions, divisible by step). Output ARGB.
bool filmPreview(const uint8_t* nv21, size_t size, int w, int h, int style, uint32_t* output, size_t count, const FilmRecipe* recipe = nullptr, int step = 2);
// Optional success-only stage timings (microseconds). They include libjpeg
// setup/finish but exclude JNI byte-array transfer and MediaStore operations.
struct FilmTimings { uint64_t decodeUs=0, gradeUs=0, encodeUs=0, thumbUs=0; int workers=0; };
constexpr int FILM_THUMB_EDGE=320;
// Optional caller-owned ARGB buffer for thumbnail sampled before JPEG encoding.
// Dimensions are populated only on successful render.
struct FilmThumbnail {
    uint32_t* pixels=nullptr;
    size_t capacity=0;
    int width=0, height=0;
};
// Stream a full-size JPEG through a bounded row stripe. Caller owns *out with free().
bool filmJpeg(const uint8_t* input, size_t size, int style, int quality, unsigned char** out, unsigned long* outSize, const FilmRecipe* recipe = nullptr, FilmTimings* timings = nullptr, FilmThumbnail* thumbnail = nullptr, bool parallel = true, const char* dateImprint = nullptr, int orientation = 1, unsigned finish = 0);
}
