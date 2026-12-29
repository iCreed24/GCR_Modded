// Host-side portable core regression (no Android dependency).
#include "gccore/film.h"
#include "../src/film_fast.h"
#include <cassert>
#include <cstdio>
#include <cstring>
#include <cstdlib>
#include <vector>
#ifdef TEST_JPEG
#include <jpeglib.h>
#endif
using namespace gccore;

// Reference implementation from v1.3; keep the exact rounding and noise.
static void referenceRecipe(const FilmRecipe& a, uint8_t& r, uint8_t& g, uint8_t& b, uint32_t x, uint32_t y) {
    using detail::clip;
    filmPixel(a.base,r,g,b);
    auto tone=[&](int v) {
        const int lo=255-v;
        return clip(128+(v-128)*(256+32*a.contrast)/256+
            a.shadows*6*lo*lo/(255*255)+a.highlights*6*v*v/(255*255));
    };
    int n=0;
    if (a.grain) {
        uint32_t h=x*0x9e3779b1u^y*0x85ebca6bu;
        h^=h>>16; h*=0x7feb352du; h^=h>>15;
        n=(static_cast<int>(h&255u)-128)*a.grain/32;
    }
    if (a.base==1 || a.base==2) {r=g=b=clip(tone(r)+n); return;}
    const int l=detail::luma(r,g,b);
    const int c=256+64*a.saturation;
    r=clip(tone(clip(l+(r-l)*c/256+a.warmth*5+a.tint*2))+n);
    g=clip(tone(clip(l+(g-l)*c/256-a.tint*4))+n);
    b=clip(tone(clip(l+(b-l)*c/256-a.warmth*5+a.tint*2))+n);
}
static void checkRecipeParity() {
    uint32_t rng=12345;
    auto next=[&](){rng=rng*1664525u+1013904223u; return rng;};
    auto level=[&](){return static_cast<int>(next()%9)-4;};
    // Random and boundary recipes; 1M+ pixels, every base, grain level, and saturation.
    for (int base=0;base<=4;++base) for (int grain=0;grain<=4;++grain)
        for (int sat=-4;sat<=4;++sat) {
            const FilmRecipe a{base,level(),sat,level(),level(),level(),level(),grain};
            const detail::RecipeTransform lut(a);
            lut.dispatch([&](auto baseId,auto useGrain) {
                for (int i=0;i<5000;++i) {
                    uint8_t r=next()>>24,g=next()>>24,b=next()>>24;
                    if (i<8) { r=(i&1)?255:0;g=(i&2)?255:0;b=(i&4)?255:0; }
                    auto r0=r,g0=g,b0=b;
                    uint32_t x=next()%8192,y=next()%8192;
                    referenceRecipe(a,r0,g0,b0,x,y);
                    lut.pixel<decltype(baseId)::value,decltype(useGrain)::value>(r,g,b,x,y);
                    assert(r==r0 && g==g0 && b==b0);
                }
            });
        }
}
int main() {
    checkRecipeParity();
    assert(!validFilm(0) && validFilm(5) && !validFilm(6));
    for (int i=1; i<=4; ++i) {
        assert(validFilm(i));
        for (int x=0; x<256; ++x) {
            uint8_t r=x, g=255-x, b=x/2;
            filmPixel(i,r,g,b);
            if (i<=2) assert(r==g && g==b);
        }
    }
    uint8_t r=15,g=90,b=212;
    filmPixel(0,r,g,b); assert(r==15 && g==90 && b==212);
    uint8_t nv21[6]={128,128,128,128,128,128}; uint32_t pixel=0;
    assert(filmPreview(nv21,6,2,2,1,&pixel,1));
    const uint8_t gray=static_cast<uint8_t>(pixel);
    assert(pixel== (0xff000000u | (uint32_t(gray)<<16) | (uint32_t(gray)<<8) | gray));
    assert(!filmPreview(nv21,5,2,2,1,&pixel,1));
    assert(!filmPreview(nv21,6,3,2,1,&pixel,1));
    assert(!filmPreview(nv21,6,2,2,1,&pixel,0));
    FilmRecipe recipe;
    uint32_t neutral=0, edited=0;
    assert(validRecipe(recipe));
    assert(!filmPreview(nv21,6,2,2,5,&neutral,1)); // must provide settings
    assert(filmPreview(nv21,6,2,2,5,&neutral,1,&recipe));
    assert(neutral==0xff828282u);
    recipe.warmth=4;
    assert(filmPreview(nv21,6,2,2,5,&edited,1,&recipe));
    assert(((edited>>16)&255) > (edited&255));
    recipe={}; recipe.base=1;
    assert(filmPreview(nv21,6,2,2,5,&edited,1,&recipe) && edited==pixel);
    recipe.grain=4;
    assert(filmPreview(nv21,6,2,2,5,&edited,1,&recipe));
    uint32_t again=0;
    assert(filmPreview(nv21,6,2,2,5,&again,1,&recipe) && again==edited);
    assert(edited!=pixel && ((edited>>16)&255)==(edited&255));
    recipe.grain=5;
    assert(!validRecipe(recipe));
    assert(!filmPreview(nv21,6,2,2,5,&edited,1,&recipe));
    // Neutral custom (base 0) preserves all RGB channels, not just gray.
    uint8_t chromatic[6]={128,128,128,128,140,105};
    recipe={};
    assert(filmPreview(chromatic,6,2,2,5,&neutral,1,&recipe));
    recipe.saturation=-4;
    assert(filmPreview(chromatic,6,2,2,5,&edited,1,&recipe));
    assert(neutral!=edited && ((edited>>16)&255)==(edited&255));
    recipe={}; recipe.shadows=4; recipe.highlights=-4;
    uint8_t dark[6]={32,32,32,32,128,128}, bright[6]={220,220,220,220,128,128};
    FilmRecipe flat;
    assert(filmPreview(dark,6,2,2,5,&neutral,1,&flat));
    assert(filmPreview(dark,6,2,2,5,&edited,1,&recipe) && (edited&255)>(neutral&255));
    assert(filmPreview(bright,6,2,2,5,&neutral,1,&flat));
    assert(filmPreview(bright,6,2,2,5,&edited,1,&recipe) && (edited&255)<(neutral&255));
    // Adaptive 3:1 sampling uses the correct interleaved UV pair even at odd x/y.
    uint8_t sampleNv[54]{};
    std::fill(sampleNv,sampleNv+36,128);
    for (size_t i=36;i<54;i+=2) { sampleNv[i]=140; sampleNv[i+1]=105; }
    uint32_t halfPreview[9]{}, savePreview[4]{};
    assert(filmPreview(sampleNv,sizeof sampleNv,6,6,5,halfPreview,9,&flat,2));
    assert(filmPreview(sampleNv,sizeof sampleNv,6,6,5,savePreview,4,&flat,3));
    for (auto v:savePreview) assert(v==halfPreview[0]);
    assert(!filmPreview(sampleNv,sizeof sampleNv,6,6,5,savePreview,3,&flat,3));
    assert(!filmPreview(sampleNv,sizeof sampleNv,6,6,5,savePreview,4,&flat,1));
    assert(!filmPreview(nv21,sizeof nv21,2,2,5,savePreview,4,&flat,3));
#ifdef TEST_JPEG
    // Full-resolution noisy gradient, forcing compressed destination growth.
    jpeg_compress_struct c{}; jpeg_error_mgr ce{}; c.err=jpeg_std_error(&ce);
    jpeg_create_compress(&c);
    unsigned char* input=nullptr; unsigned long size=0;
    jpeg_mem_dest(&c,&input,&size);
    c.image_width=4608; c.image_height=3456; c.input_components=3; c.in_color_space=JCS_RGB;
    jpeg_set_defaults(&c); jpeg_set_quality(&c,95,TRUE); jpeg_start_compress(&c,TRUE);
    std::vector<uint8_t> rgb(c.image_width*3);
    uint32_t rng=42;
    while (c.next_scanline < c.image_height) {
        for(auto& v:rgb) { rng=rng*1664525u+1013904223u; v=static_cast<uint8_t>(rng>>24); }
        JSAMPROW row=rgb.data(); jpeg_write_scanlines(&c,&row,1);
    }
    jpeg_finish_compress(&c); jpeg_destroy_compress(&c);
    unsigned char* out=nullptr; unsigned long len=0;
    assert(filmJpeg(input,size,1,95,&out,&len) && len>65536);
    jpeg_decompress_struct d{}; jpeg_error_mgr de{}; d.err=jpeg_std_error(&de);
    jpeg_create_decompress(&d); jpeg_mem_src(&d,out,len); jpeg_read_header(&d,TRUE);
    assert(d.num_components == 1); // v1.2 writes a real grayscale JPEG
    d.out_color_space=JCS_RGB; jpeg_start_decompress(&d);
    assert(d.output_width==4608 && d.output_height==3456);
    while(d.output_scanline<d.output_height) {
        JSAMPROW row=rgb.data(); jpeg_read_scanlines(&d,&row,1);
        for(size_t x=0; x<rgb.size();x+=3) assert(rgb[x]==rgb[x+1] && rgb[x+1]==rgb[x+2]);
    }
    jpeg_finish_decompress(&d); jpeg_destroy_decompress(&d);
    free(out); out=nullptr;
    assert(filmJpeg(input,size,4,95,&out,&len));
    d={}; d.err=jpeg_std_error(&de); jpeg_create_decompress(&d);
    jpeg_mem_src(&d,out,len); jpeg_read_header(&d,TRUE);
    assert(d.num_components==3 && d.image_width==4608 && d.image_height==3456);
    jpeg_destroy_decompress(&d); free(out); out=nullptr;
    recipe={}; recipe.base=2; recipe.contrast=-2; recipe.grain=3;
    FilmTimings timing;
    std::vector<uint32_t> thumbbuf(FILM_THUMB_EDGE*FILM_THUMB_EDGE,0);
    FilmThumbnail thumb{thumbbuf.data(),thumbbuf.size()};
    assert(filmJpeg(input,size,5,95,&out,&len,&recipe,&timing,&thumb));
    assert(timing.workers==2 && thumb.width==320 && thumb.height==240);
    assert(timing.thumbUs>0);
    for(size_t i=0;i<static_cast<size_t>(thumb.width)*thumb.height;++i) {
        const auto v=thumbbuf[i];
        assert((v>>24)==255 && ((v>>16)&255)==(v&255) && ((v>>8)&255)==(v&255));
    }
    unsigned char* serial=nullptr; unsigned long serialLen=0;
    FilmTimings serialTiming;
    assert(filmJpeg(input,size,5,95,&serial,&serialLen,&recipe,&serialTiming,nullptr,false));
    assert(serialTiming.workers==1 && serialLen==len && !std::memcmp(serial,out,len));
    free(serial); serial=nullptr;
    assert(timing.decodeUs>0 && timing.gradeUs>0 && timing.encodeUs>0);
    d={}; d.err=jpeg_std_error(&de); jpeg_create_decompress(&d);
    jpeg_mem_src(&d,out,len); jpeg_read_header(&d,TRUE);
    assert(d.num_components==1 && d.image_width==4608 && d.image_height==3456);
    jpeg_destroy_decompress(&d); free(out); out=nullptr;
    recipe={}; recipe.warmth=3; recipe.saturation=-1; recipe.shadows=2; recipe.grain=4;
    std::fill(thumbbuf.begin(),thumbbuf.end(),0);
    assert(filmJpeg(input,size,5,95,&out,&len,&recipe,&timing,&thumb));
    assert(timing.workers==2 && thumb.width==320 && thumb.height==240);
    bool color=false;
    for(size_t i=0;i<static_cast<size_t>(thumb.width)*thumb.height;++i) {
        const auto v=thumbbuf[i]; assert((v>>24)==255);
        color|=((v>>16)&255)!=(v&255);
    }
    assert(color);
    // A tiny thumbnail buffer must not affect successful JPEG grading.
    FilmThumbnail undersized{thumbbuf.data(),1};
    assert(filmJpeg(input,size,5,95,&serial,&serialLen,&recipe,&serialTiming,&undersized,false));
    assert(undersized.width==0 && undersized.height==0);
    assert(serialTiming.workers==1 && serialLen==len && !std::memcmp(serial,out,len));
    free(serial); serial=nullptr;
    d={}; d.err=jpeg_std_error(&de); jpeg_create_decompress(&d);
    jpeg_mem_src(&d,out,len); jpeg_read_header(&d,TRUE);
    assert(d.num_components==3 && d.image_width==4608 && d.image_height==3456);
    jpeg_destroy_decompress(&d); free(out); out=nullptr;
    recipe.contrast=5;
    assert(!filmJpeg(input,size,5,95,&out,&len,&recipe,&timing));
    assert(timing.decodeUs==0 && timing.gradeUs==0 && timing.encodeUs==0);
    assert(!filmJpeg(input,size,5,95,&out,&len));
    assert(!filmJpeg(input,size/2,1,95,&out,&len));
    recipe.contrast=0;
    assert(!filmJpeg(input,size/2,5,95,&out,&len,&recipe,&timing,&thumb));
    assert(thumb.width==0 && thumb.height==0 && timing.workers==0);
    assert(out==nullptr && len==0);
    free(input);
    uint8_t bad[8]={}; assert(!filmJpeg(bad,sizeof bad,1,95,&out,&len));
#endif
    std::puts("Film core checks passed");
}
