// Reproducible portable host microbenchmark; timings are not GC2 predictions.
#include "gccore/film.h"
#include "../src/film_fast.h"
#include <chrono>
#include <cstdio>
#include <vector>
using namespace gccore;
using Clock=std::chrono::steady_clock;
static double ms(Clock::time_point t){return std::chrono::duration<double,std::milli>(Clock::now()-t).count();}
int main(int argc,char** argv) {
    if(argc!=2) return 1;
    std::vector<uint8_t> lut(detail::LUT_VALUES*detail::LUT_COUNT);
    FILE* f=std::fopen(argv[1],"rb"); if(!f) return 2;
    bool read=std::fread(lut.data(),1,lut.size(),f)==lut.size() && std::fgetc(f)==EOF;
    std::fclose(f);
    if(!read || !installFilmLuts(lut.data(),lut.size())) return 3;
    std::vector<uint8_t> nv(960*720*3/2);
    uint32_t rng=42;
    for(auto& v:nv){rng=rng*1664525u+1013904223u;v=rng>>24;}
    std::vector<uint32_t> preview(960*720/4);
    for(int base:{7,8,9}) {
        FilmRecipe recipe{}; recipe.base=base; recipe.grain=1;
        auto a=Clock::now();
        uint32_t hash=0;
        for(int i=0;i<80;++i) {
            if(!filmPreview(nv.data(),nv.size(),960,720,5,preview.data(),preview.size(),&recipe)) return 4;
            hash=hash*31+preview[i];
        }
        double previewMs=ms(a)/80;
        detail::RecipeTransform transform(recipe);
        a=Clock::now();
        transform.dispatch([&](auto id,auto grain){
            for(uint32_t y=0;y<3456;++y) for(uint32_t x=0;x<4608;++x) {
                uint8_t r=x+y,g=x/3+y*2,b=x/7+y/3;
                transform.pixel<decltype(id)::value,decltype(grain)::value>(r,g,b,x,y);
                hash=hash*31+r*65536u+g*256u+b;
            }
        });
        std::printf("base=%d preview_ms=%.3f grade_ms=%.1f hash=%08x\n",base,previewMs,ms(a),hash);
    }
}
