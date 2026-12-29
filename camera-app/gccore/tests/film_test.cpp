// Host-side portable core regression (no Android dependency).
#include "gccore/film.h"
#include <cassert>
#include <cstdio>
#include <cstdlib>
#include <vector>
#ifdef TEST_JPEG
#include <jpeglib.h>
#endif
using namespace gccore;

int main() {
    assert(!validFilm(0) && !validFilm(5));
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
    assert(!filmJpeg(input,size/2,1,95,&out,&len));
    assert(out==nullptr && len==0);
    free(input);
    uint8_t bad[8]={}; assert(!filmJpeg(bad,sizeof bad,1,95,&out,&len));
#endif
    std::puts("Film core checks passed");
}
