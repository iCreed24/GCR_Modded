// Repeatable host microbenchmark, not a measurement of GC200 performance.
#include "gccore/film.h"
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <vector>
#include <jpeglib.h>
using namespace gccore;
using Clock = std::chrono::steady_clock;
static double ms(Clock::time_point t) { return std::chrono::duration<double,std::milli>(Clock::now()-t).count(); }
int main() {
    std::vector<uint8_t> nv(960*720*3/2);
    std::vector<uint32_t> pix(960*720/4);
    uint32_t rng=42;
    auto next=[&](){rng=rng*1664525u+1013904223u;return uint8_t(rng>>24);};
    for(auto& v:nv) v=next();
    jpeg_compress_struct c{}; jpeg_error_mgr ce{}; c.err=jpeg_std_error(&ce);
    jpeg_create_compress(&c); unsigned char* input=nullptr; unsigned long size=0;
    jpeg_mem_dest(&c,&input,&size);
    c.image_width=4608;c.image_height=3456;c.input_components=3;c.in_color_space=JCS_RGB;
    jpeg_set_defaults(&c);jpeg_set_quality(&c,95,TRUE);jpeg_start_compress(&c,TRUE);
    std::vector<uint8_t> row(c.image_width*3);
    while(c.next_scanline<c.image_height){
        for(auto& v:row) v=next();
        JSAMPROW ptr=row.data(); jpeg_write_scanlines(&c,&ptr,1);
    }
    jpeg_finish_compress(&c);jpeg_destroy_compress(&c);
    for(int style=1;style<=4;++style){
        const auto a=Clock::now();
        for(int i=0;i<100;++i) if(!filmPreview(nv.data(),nv.size(),960,720,style,pix.data(),pix.size())) return 1;
        const double preview=ms(a)/100;
        const auto b=Clock::now();
        size_t bytes=0;
        for(int i=0;i<3;++i){
            unsigned char* out=nullptr; unsigned long len=0;
            if(!filmJpeg(input,size,style,95,&out,&len)) return 2;
            bytes=len;free(out);
        }
        std::printf("style=%d preview_ms=%.3f jpeg_ms=%.1f bytes=%zu\n",style,preview,ms(b)/3,bytes);
    }
    // Custom recipes with identical settings across all five base looks.
    for(int base=0;base<=4;++base){
        const FilmRecipe r{base,2,-2,1,1,2,-1,3};
        const auto a=Clock::now();
        for(int i=0;i<100;++i)
            if(!filmPreview(nv.data(),nv.size(),960,720,5,pix.data(),pix.size(),&r)) return 3;
        const double preview=ms(a)/100;
        uint32_t ph=0,jh=0;
        for(auto px:pix) ph=ph*31+px;
        const auto b=Clock::now();
        size_t bytes=0;
        for(int i=0;i<3;++i){
            unsigned char* out=nullptr; unsigned long len=0;
            if(!filmJpeg(input,size,5,95,&out,&len,&r)) return 4;
            bytes=len;
            if(!i) for(size_t j=0;j<len;++j) jh=jh*31+out[j];
            free(out);
        }
        std::printf("base=%d preview_ms=%.3f jpeg_ms=%.1f bytes=%zu previewhash=%08x jpeghash=%08x\n",
            base,preview,ms(b)/3,bytes,ph,jh);
    }
    // Realistic comparison of the serial fallback and two-worker grading
    // paths, including optional thumbnail collection and codec stage timings.
    const FilmRecipe recipe{0,2,-2,1,1,2,-1,4};
    std::vector<uint32_t> thumbPixels(FILM_THUMB_EDGE*FILM_THUMB_EDGE);
    FilmThumbnail thumb{thumbPixels.data(),thumbPixels.size()};
    for(int i=0;i<4;++i){
        FilmTimings t;
        unsigned char* out=nullptr; unsigned long len=0;
        const auto a=Clock::now();
        if(!filmJpeg(input,size,5,95,&out,&len,&recipe,&t,&thumb,i%2==1)) return 5;
        std::printf("workers=%d total_ms=%.1f decode=%.1f grade=%.1f encode=%.1f thumb=%.1f dims=%dx%d bytes=%lu\n",
            t.workers,ms(a),t.decodeUs/1000.,t.gradeUs/1000.,t.encodeUs/1000.,t.thumbUs/1000.,thumb.width,thumb.height,len);
        free(out);
    }
    for(int step : {2,3}) {
        std::vector<uint32_t> out(960*720/(step*step));
        const auto a=Clock::now();
        for(int i=0;i<100;++i)
            if(!filmPreview(nv.data(),nv.size(),960,720,5,out.data(),out.size(),&recipe,step)) return 6;
        std::printf("step=%d preview_ms=%.3f\n",step,ms(a)/100);
    }
    free(input);
}
