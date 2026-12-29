#include "gccore/film.h"
#include "film_fast.h"
#include <csetjmp>
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <new>
#include <jpeglib.h>
#include <jerror.h>

namespace gccore {
namespace {
using Clock=std::chrono::steady_clock;
inline void elapsed(uint64_t& total, Clock::time_point from) {
    total+=static_cast<uint64_t>(std::chrono::duration_cast<std::chrono::microseconds>(Clock::now()-from).count());
}
// Keep all mutable state in a heap object: no nontrivial stack objects are skipped by longjmp.
struct Job {
    jpeg_decompress_struct dec{};
    jpeg_compress_struct enc{};
    jpeg_error_mgr de{}, ee{};
    jmp_buf jump;
    unsigned char* data = nullptr;
    unsigned long size = 0;
    size_t capacity = 0;
    jpeg_destination_mgr dest{};
    FilmTimings timings{};
    Clock::time_point stamp{};
    static void start(j_compress_ptr c) {
        auto* j = static_cast<Job*>(c->client_data);
        j->capacity = 65536;
        j->data = static_cast<unsigned char*>(std::malloc(j->capacity));
        if (!j->data) fail(reinterpret_cast<j_common_ptr>(c));
        j->dest.next_output_byte = j->data;
        j->dest.free_in_buffer = j->capacity;
    }
    static boolean grow(j_compress_ptr c) {
        auto* j = static_cast<Job*>(c->client_data);
        if (j->capacity >= 32u*1024u*1024u) fail(reinterpret_cast<j_common_ptr>(c));
        auto* next = static_cast<unsigned char*>(std::realloc(j->data, j->capacity*2));
        if (!next) fail(reinterpret_cast<j_common_ptr>(c));
        j->data = next;
        j->dest.next_output_byte = next+j->capacity;
        j->dest.free_in_buffer = j->capacity;
        j->capacity *= 2;
        return TRUE;
    }
    static void finish(j_compress_ptr c) {
        auto* j = static_cast<Job*>(c->client_data);
        j->size = static_cast<unsigned long>(j->capacity-j->dest.free_in_buffer);
    }
    static void warning(j_common_ptr c, int level) {
        if (level < 0 && (c->err->msg_code == JWRN_JPEG_EOF || c->err->msg_code == JWRN_HIT_MARKER)) fail(c);
    }
    static void fail(j_common_ptr c) {
        longjmp(static_cast<Job*>(c->client_data)->jump, 1);
    }
    ~Job() {
        jpeg_destroy_decompress(&dec);
        jpeg_destroy_compress(&enc);
        std::free(data);
    }
};
}
bool filmJpeg(const uint8_t* input, size_t size, int style, int quality, unsigned char** out, unsigned long* outSize, const FilmRecipe* recipe, FilmTimings* timings) {
    if (timings) *timings={};
    if (!out || !outSize) return false;
    *out = nullptr; *outSize = 0;
    if (!input || !size || !validFilm(style) || quality < 1 || quality > 100 ||
        (style==5 && (!recipe || !validRecipe(*recipe)))) return false;
    const auto start=timings ? Clock::now() : Clock::time_point{};
    const detail::RecipeTransform transform = style==5 ? detail::RecipeTransform(*recipe) : detail::RecipeTransform();
    Job* const j = new (std::nothrow) Job;
    if (!j) return false;
    if (timings) elapsed(j->timings.gradeUs, start);
    j->dec.err = jpeg_std_error(&j->de); j->de.error_exit = Job::fail; j->de.emit_message = Job::warning; j->dec.client_data = j;
    j->enc.err = jpeg_std_error(&j->ee); j->ee.error_exit = Job::fail; j->enc.client_data = j;
    if (setjmp(j->jump)) { delete j; return false; }
    if (timings) j->stamp=Clock::now();
    jpeg_create_decompress(&j->dec);
    jpeg_mem_src(&j->dec, input, static_cast<unsigned long>(size));
    if (jpeg_read_header(&j->dec, TRUE) != JPEG_HEADER_OK ||
        j->dec.image_width > 8192 || j->dec.image_height > 8192 ||
        static_cast<uint64_t>(j->dec.image_width)*j->dec.image_height > 24000000 ||
        j->dec.progressive_mode || j->dec.num_components != 3) { delete j; return false; }
    j->dec.out_color_space = JCS_RGB;
    jpeg_start_decompress(&j->dec);
    if (timings) { elapsed(j->timings.decodeUs, j->stamp); j->stamp=Clock::now(); }
    jpeg_create_compress(&j->enc);
    j->dest.init_destination = Job::start;
    j->dest.empty_output_buffer = Job::grow;
    j->dest.term_destination = Job::finish;
    j->enc.dest = &j->dest;
    j->enc.image_width = j->dec.output_width;
    j->enc.image_height = j->dec.output_height;
    const bool mono = style <= 2 || (style==5 && transform.mono);
    // The RGB-to-monochrome weighting is unchanged. Encode only one channel for B&W:
    // libjpeg no longer computes/stores two near-zero chroma planes.
    j->enc.input_components = mono ? 1 : 3;
    j->enc.in_color_space = mono ? JCS_GRAYSCALE : JCS_RGB;
    jpeg_set_defaults(&j->enc);
    jpeg_set_quality(&j->enc, quality, TRUE);
    jpeg_start_compress(&j->enc, TRUE);
    if (timings) elapsed(j->timings.encodeUs, j->stamp);
    JSAMPARRAY row = (*j->dec.mem->alloc_sarray)(reinterpret_cast<j_common_ptr>(&j->dec), JPOOL_IMAGE, j->dec.output_width*3, 1);
    while (j->dec.output_scanline < j->dec.output_height) {
        if (timings) j->stamp=Clock::now();
        if (jpeg_read_scanlines(&j->dec, row, 1) != 1) { delete j; return false; }
        if (timings) { elapsed(j->timings.decodeUs, j->stamp); j->stamp=Clock::now(); }
        auto* rgb = row[0];
        const auto width = j->dec.output_width;
        if (style == 1) {
            for (JDIMENSION x=0; x<width; ++x) {
                auto r=rgb[3*x], g=rgb[3*x+1], b=rgb[3*x+2];
                detail::filmPixelFast<1>(r,g,b);
                rgb[x]=r;
            }
        } else if (style == 2) {
            for (JDIMENSION x=0; x<width; ++x) {
                auto r=rgb[3*x], g=rgb[3*x+1], b=rgb[3*x+2];
                detail::filmPixelFast<2>(r,g,b);
                rgb[x]=r;
            }
        } else if (style == 3) {
            for (JDIMENSION x=0; x<width; ++x)
                detail::filmPixelFast<3>(rgb[3*x],rgb[3*x+1],rgb[3*x+2]);
        } else if (style == 4) {
            for (JDIMENSION x=0; x<width; ++x)
                detail::filmPixelFast<4>(rgb[3*x],rgb[3*x+1],rgb[3*x+2]);
        } else {
            const auto y=j->dec.output_scanline-1;
            transform.dispatch([&](auto base, auto grain) {
                constexpr int Base=decltype(base)::value;
                constexpr bool Grain=decltype(grain)::value;
                for (JDIMENSION x=0; x<width; ++x) {
                    auto r=rgb[3*x], g=rgb[3*x+1], b=rgb[3*x+2];
                    transform.pixel<Base,Grain>(r,g,b,x,y);
                    if constexpr (Base==1 || Base==2) rgb[x]=r;
                    else { rgb[3*x]=r; rgb[3*x+1]=g; rgb[3*x+2]=b; }
                }
            });
        }
        if (timings) { elapsed(j->timings.gradeUs, j->stamp); j->stamp=Clock::now(); }
        if (jpeg_write_scanlines(&j->enc, row, 1) != 1) { delete j; return false; }
        if (timings) elapsed(j->timings.encodeUs, j->stamp);
    }
    if (timings) j->stamp=Clock::now();
    jpeg_finish_decompress(&j->dec);
    if (timings) { elapsed(j->timings.decodeUs, j->stamp); j->stamp=Clock::now(); }
    jpeg_finish_compress(&j->enc);
    if (timings) { elapsed(j->timings.encodeUs, j->stamp); *timings=j->timings; }
    *out = j->data; *outSize = j->size;
    j->data = nullptr;
    delete j;
    return true;
}
}
