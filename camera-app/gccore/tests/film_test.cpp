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
    if (a.base>=5) {
        if(detail::monoBase(a.base)) detail::lutPixel<true>(detail::filmLutData(a.base),r,g,b);
        else detail::lutPixel<false>(detail::filmLutData(a.base),r,g,b);
    } else filmPixel(a.base,r,g,b);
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
    if (detail::monoBase(a.base)) {r=g=b=clip(tone(r)+n); return;}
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
// Independent identity and channel permutation checks for fixed-point
// tetrahedral interpolation, including every possible 8-bit coordinate.
static void checkLutInterpolation() {
    using namespace gccore::detail;
    uint8_t identity[LUT_VALUES], permutation[LUT_VALUES];
    for(int b=0;b<LUT_EDGE;++b) for(int g=0;g<LUT_EDGE;++g) for(int r=0;r<LUT_EDGE;++r) {
        int i=3*(r+LUT_EDGE*(g+LUT_EDGE*b));
        auto knot=[](int v){return static_cast<uint8_t>((v*255+6)/12);};
        identity[i]=knot(r); identity[i+1]=knot(g); identity[i+2]=knot(b);
        permutation[i]=knot(b); permutation[i+1]=knot(r); permutation[i+2]=knot(g);
    }
    for(int r=0;r<256;++r) for(int g=0;g<256;g+=7) for(int b=0;b<256;b+=9) {
        uint8_t x=r,y=g,z=b;
        lutPixel<false>(identity,x,y,z);
        assert(std::abs(x-r)<=1 && std::abs(y-g)<=1 && std::abs(z-b)<=1);
        x=r;y=g;z=b;
        lutPixel<false>(permutation,x,y,z);
        assert(std::abs(x-b)<=1 && std::abs(y-r)<=1 && std::abs(z-g)<=1);
    }
}

// Optional path is the decoded checked-in stocks.b64. Verify actual
// installed tables, all installed routes, monotone grayscale and preview parity.
static void checkStockLuts(const char* path) {
    using namespace gccore::detail;
    FilmRecipe a{}; a.base=5;
    assert(!validRecipe(a));
    std::vector<uint8_t> data(LUT_VALUES*LUT_COUNT);
    FILE* f=std::fopen(path,"rb"); assert(f);
    assert(std::fread(data.data(),1,data.size(),f)==data.size());
    assert(std::fgetc(f)==EOF); std::fclose(f);
    assert(!installFilmLuts(data.data(),data.size()-1));
    const size_t monoIndex=(9-LUT_FIRST)*LUT_VALUES+1;
    data[monoIndex]^=1;
    assert(!installFilmLuts(data.data(),data.size()));
    data[monoIndex]^=1;
    assert(installFilmLuts(data.data(),data.size()));
    assert(installFilmLuts(data.data(),data.size()));
    uint8_t prev[6]={128,128,128,128,140,105};
    uint32_t neutral=0; FilmRecipe flat{};
    assert(filmPreview(prev,6,2,2,5,&neutral,1,&flat));
    for(int base=LUT_FIRST;base<=LUT_LAST;++base) {
        a={}; a.base=base;
        assert(validRecipe(a));
        const uint8_t* table=filmLutData(base);
        assert(table && !std::memcmp(table,data.data()+(base-5)*LUT_VALUES,LUT_VALUES));
        const auto* packed=filmPackedLutData(base);
        assert(packed);
        // Exhaustive original six; deterministic dense grid for the other 53.
        const int stride=base<=10?1:7;
        for(int r=0;r<256;r+=stride) for(int g=0;g<256;g+=stride) for(int b=0;b<256;b+=stride) {
            uint8_t r0=r,g0=g,b0=b,r1=r,g1=g,b1=b,r2=r,g2=g,b2=b;
            if(monoBase(base)) {
                lutPixel<true>(table,r0,g0,b0);
                packedLutPixel<true>(*packed,r1,g1,b1);
                packedLutPixel<true,true>(*packed,r2,g2,b2);
            } else {
                lutPixel<false>(table,r0,g0,b0);
                packedLutPixel<false>(*packed,r1,g1,b1);
                packedLutPixel<false,true>(*packed,r2,g2,b2);
            }
            assert(r0==r1 && g0==g1 && b0==b1);
            assert(r0==r2 && g0==g2 && b0==b2);
        }
        // Full recipe output parity, including neutral/edited, grain and
        // disabled color adjustments for monochrome bases.
        uint32_t rng=12345;
        auto next=[&](){rng=rng*1664525u+1013904223u;return rng;};
        auto level=[&](){return int(next()%9)-4;};
        for(int i=0;i<60;++i) {
            FilmRecipe recipe{base};
            recipe.grain=i%5;
            if(i>=5) {
                recipe.contrast=level(); recipe.saturation=level(); recipe.warmth=level();
                recipe.tint=level(); recipe.shadows=level(); recipe.highlights=level();
            }
            RecipeTransform transform(recipe);
            transform.dispatch([&](auto id,auto grain){
                for(int j=0;j<1000;++j) {
                    uint8_t rr=next()>>24,gg=next()>>24,bb=next()>>24;
                    uint8_t r0=rr,g0=gg,b0=bb;
                    uint32_t x=next()%8192,y=next()%8192;
                    referenceRecipe(recipe,r0,g0,b0,x,y);
                    transform.pixel<decltype(id)::value,decltype(grain)::value>(rr,gg,bb,x,y);
                    assert(r0==rr && g0==gg && b0==bb);
                }
            });
        }

        uint8_t r=255,g=0,b=255;
        lutPixel<false>(table,r,g,b);
        const int endpoint=3*(12+13*13*12);
        assert(r==table[endpoint] && g==table[endpoint+1] && b==table[endpoint+2]);
        uint32_t p=0;
        assert(filmPreview(prev,6,2,2,5,&p,1,&a));
        uint8_t pr=neutral>>16,pg=neutral>>8,pb=neutral;
        lutPixel<false>(table,pr,pg,pb);
        assert(p==(0xff000000u | (uint32_t(pr)<<16) | (uint32_t(pg)<<8) | pb));
        if(monoBase(base)) assert(pr==pg && pg==pb);
        a.grain=4; a.contrast=2;
        assert(filmPreview(prev,6,2,2,5,&p,1,&a));
        if(monoBase(base)) assert(((p>>16)&255)==(p&255) && ((p>>8)&255)==(p&255));
    }
    a.base=LUT_LAST+1; assert(!validRecipe(a));
    data[0]^=1; assert(!installFilmLuts(data.data(),data.size()));
}
// Exercise full NV21 row/stride indexing and the original signed-division
// conversion, independently of the optimized preview implementation.
static void checkPreviewParity(int lastBase) {
    constexpr int w=96,h=72;
    std::vector<uint8_t> nv(w*h*3/2);
    uint32_t rng=17;
    for(auto& v:nv) { rng=rng*1664525u+1013904223u; v=rng>>24; }
    // Explicit extreme luma/chroma values, in addition to random samples.
    for(int i=0;i<256;++i) nv[i]=static_cast<uint8_t>(i);
    for(int i=0;i<256;++i) nv[w*h+i]=static_cast<uint8_t>(255-i);
    for(int step:{1,2,3}) for(int base=0;base<=lastBase;++base) {
        FilmRecipe recipe{base,2,-1,1,-1,1,-2,4};
        std::vector<uint32_t> out(w*h/(step*step));
        assert(filmPreview(nv.data(),nv.size(),w,h,5,out.data(),out.size(),&recipe,step));
        size_t i=0;
        for(int y=0;y<h;y+=step) for(int x=0;x<w;x+=step) {
            const int uv=w*h+(y/2)*w+(x&~1);
            const int c=std::max(0,int(nv[y*w+x])-16);
            const int v=int(nv[uv])-128,u=int(nv[uv+1])-128;
            uint8_t r=detail::clip((298*c+409*v+128)/256);
            uint8_t g=detail::clip((298*c-100*u-208*v+128)/256);
            uint8_t b=detail::clip((298*c+516*u+128)/256);
            referenceRecipe(recipe,r,g,b,x/step,y/step);
            assert(out[i++]==(0xff000000u|(uint32_t(r)<<16)|(uint32_t(g)<<8)|b));
        }
    }
}

static FilmRecipe selectRecipe(int base) {
    FilmRecipe r{};
    r.base=base; r.organic=1;
    r.grain=base==101 || base==104 ? 2 : 1;
    r.halation=base==104 ? 2 : base==102 ? 0 : 1;
    r.bloom=base==103 ? 0 : 1;
    r.softness=base==102 ? 1 : 0;
    return r;
}

static void checkSelectEffects() {
    constexpr int w=960,h=720;
    std::vector<uint8_t> nv(w*h*3/2,128);
    for(int base=101;base<=104;++base) {
        for(int step:{1,2,3}) {
            auto recipe=selectRecipe(base);
            std::vector<uint32_t> out(w*h/(step*step)),again(out.size());
            auto render=[&](std::vector<uint32_t>& dst) {
                assert(filmPreview(nv.data(),nv.size(),w,h,5,dst.data(),dst.size(),&recipe,step));
            };
            std::fill(nv.begin(),nv.end(),128);
            render(out); render(again); assert(out==again);
            recipe.grain=0; render(again);
            int sum=0,peak=0;
            for(size_t i=0;i<out.size();++i) {
                const int delta=int(out[i]&255)-int(again[i]&255);
                sum+=delta; peak=std::max(peak,std::abs(delta));
                for(int shift:{8,16}) assert(int((out[i]>>shift)&255)-int((again[i]>>shift)&255)==delta);
            }
            assert(peak>0 && peak<=16 && std::abs(sum)*5<int(out.size()));
            for(int y=0;y<h;y++) for(int x=w/2;x<w;x++) nv[y*w+x]=235;
            render(out);
            recipe.halation=recipe.bloom=recipe.softness=0;
            render(again);
            const int edge=(h/step/2)*(w/step)+w/step/2-1;
            assert(((out[edge]>>16)&255)>((again[edge]>>16)&255));
            assert(out.front()==again.front() && out.back()==again.back());
        }
    }
}

static void checkAnalogEffects() {
    constexpr int W=192,H=144,OW=W/2,OH=H/2;
    std::vector<uint8_t> nv(W*H*3/2,128);
    std::vector<uint32_t> neutral(OW*OH), graded(OW*OH), again(OW*OH);
    auto run=[&](const FilmRecipe& r,std::vector<uint32_t>& out,int step=2) {
        assert(filmPreview(nv.data(),nv.size(),W,H,5,out.data(),out.size(),&r,step));
    };
    FilmRecipe r{};
    run(r,neutral);
    r.vignette=4; run(r,graded);
    assert((graded.front()&255)<(neutral.front()&255));
    assert(graded[(OH/2)*OW+OW/2]==neutral[(OH/2)*OW+OW/2]);
    r={}; r.organic=1; r.grain=4; run(r,graded); run(r,again);
    assert(graded==again && graded!=neutral);
    auto spread=[&](uint8_t y) {
        std::fill(nv.begin(),nv.begin()+W*H,y);
        run(r,graded); int lo=255,hi=0;
        for(auto c:graded) {lo=std::min(lo,int(c&255));hi=std::max(hi,int(c&255));}
        return hi-lo;
    };
    assert(spread(128)>spread(32)); assert(spread(128)>spread(220));
    std::fill(nv.begin(),nv.begin()+W*H,90);
    for(int y=H/2-12;y<H/2+12;++y)
        for(int x=W/2-12;x<W/2+12;++x) nv[y*W+x]=235;
    r={}; run(r,neutral);
    const int edge=OH/2*OW+OW/2+7;
    r.halation=4; run(r,graded);
    assert(((graded[edge]>>16)&255)>((neutral[edge]>>16)&255));
    assert(((graded[edge]>>16)&255)>(graded[edge]&255));
    r={}; r.bloom=4; run(r,graded);
    assert((graded[edge]&255)>(neutral[edge]&255));
    r={}; r.softness=4; run(r,graded);
    const int inside=OH/2*OW+OW/2+5;
    assert((graded[inside]&255)<(neutral[inside]&255));
    r.base=1; r.halation=4; r.bloom=4; r.vignette=3; r.grain=4; r.organic=1;
    run(r,graded); run(r,again); assert(graded==again);
    for(auto c:graded) assert(((c>>16)&255)==(c&255) && ((c>>8)&255)==(c&255));
    run(r,graded,3);
    for(size_t i=0;i<(W/3)*(H/3);++i) {
        auto c=graded[i]; assert(((c>>16)&255)==(c&255) && ((c>>8)&255)==(c&255));
    }
    r.halation=5; assert(!validRecipe(r)); r.halation=0; r.organic=2; assert(!validRecipe(r));
}
int main(int argc,char** argv) {
    checkLutInterpolation();
    if(argc>1) { checkStockLuts(argv[1]); checkSelectEffects(); }
    checkPreviewParity(argc>1 ? detail::LUT_LAST : 4);
    checkRecipeParity();
    checkAnalogEffects();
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
    uint32_t fine[36]{};
    assert(filmPreview(sampleNv,sizeof sampleNv,6,6,5,fine,36,&flat,1));
    for(auto pixel:fine) assert(pixel==halfPreview[0]);
    assert(!filmPreview(sampleNv,sizeof sampleNv,6,6,5,fine,35,&flat,1));
    assert(!filmPreview(sampleNv,sizeof sampleNv,6,6,5,fine,36,&flat,6));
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
    // Neutral JPEG with date must remain color and preserve dimensions; monochrome
    // date must stay one channel. Invalid stamp input must never yield an output.
    for(int style:{0,1}) {
        assert(filmJpeg(input,size,style,95,&out,&len,nullptr,nullptr,nullptr,true,"26.12.29",6));
        jpeg_decompress_struct stamped{};jpeg_error_mgr ste{};
        stamped.err=jpeg_std_error(&ste);jpeg_create_decompress(&stamped);
        jpeg_mem_src(&stamped,out,len);assert(jpeg_read_header(&stamped,TRUE)==JPEG_HEADER_OK);
        assert(stamped.num_components==(style==0?3:1));
        assert(stamped.image_width==4608 && stamped.image_height==3456);
        jpeg_destroy_decompress(&stamped);free(out);out=nullptr;
    }
    assert(!filmJpeg(input,size,0,95,&out,&len,nullptr,nullptr,nullptr,true,"bad-date",1));
    assert(out==nullptr);
    assert(!filmJpeg(input,size,0,95,&out,&len));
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
    for(int style : {0,1,4}) {
        unsigned char* second=nullptr; unsigned long bytes=0;
        constexpr unsigned finish=(42u<<16)|(12u<<10)|1023u;
        assert(filmJpeg(input,size,style,95,&out,&len,nullptr,nullptr,nullptr,true,nullptr,6,finish));
        assert(filmJpeg(input,size,style,95,&second,&bytes,nullptr,nullptr,nullptr,false,nullptr,6,finish));
        assert(bytes==len && !std::memcmp(out,second,len));
        free(out); free(second); out=nullptr;
    }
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
    recipe={}; recipe.base=1; recipe.organic=1; recipe.grain=3;
    recipe.halation=2; recipe.bloom=2; recipe.softness=2; recipe.vignette=3;
    assert(filmJpeg(input,size,5,90,&out,&len,&recipe,&timing,&thumb));
    assert(filmJpeg(input,size,5,90,&serial,&serialLen,&recipe,&serialTiming,nullptr,false));
    assert(len==serialLen && !std::memcmp(out,serial,len));
    assert(thumb.width==320 && thumb.height==240);
    for(size_t i=0;i<static_cast<size_t>(thumb.width)*thumb.height;++i) {
        const auto v=thumbbuf[i]; assert(((v>>16)&255)==(v&255) && ((v>>8)&255)==(v&255));
    }
    d={}; d.err=jpeg_std_error(&de); jpeg_create_decompress(&d);
    jpeg_mem_src(&d,out,len); jpeg_read_header(&d,TRUE);
    assert(d.num_components==1 && d.image_width==4608 && d.image_height==3456);
    jpeg_destroy_decompress(&d); free(out); out=nullptr; free(serial); serial=nullptr;
    if(argc>1) {
        using namespace gccore::detail;
        // Full resolution for prior six plus a new negative, slide and mono.
        for(int base:{5,6,7,8,9,10,11,32,63,64,65,66,67,68,69,70,74,78,83,84,88,92,97,98,99,100,101,102,103,104}) {
            recipe=selectBase(base) ? selectRecipe(base) : FilmRecipe{}; recipe.base=base;
            assert(filmJpeg(input,size,5,95,&out,&len,&recipe,&timing,&thumb));
            if(selectBase(base)) {
                assert(filmJpeg(input,size,5,95,&serial,&serialLen,&recipe,&serialTiming,nullptr,false));
                assert(len==serialLen && !std::memcmp(out,serial,len));
                free(serial); serial=nullptr;
            }
            d={}; d.err=jpeg_std_error(&de); jpeg_create_decompress(&d);
            jpeg_mem_src(&d,out,len); jpeg_read_header(&d,TRUE);
            assert(d.num_components==(monoBase(base)?1:3) && d.image_width==4608 && d.image_height==3456);
            jpeg_destroy_decompress(&d); free(out); out=nullptr;
            if(monoBase(base)) for(size_t i=0;i<static_cast<size_t>(thumb.width)*thumb.height;++i) {
                auto v=thumbbuf[i];
                assert(((v>>16)&255)==(v&255) && ((v>>8)&255)==(v&255));
            }
        }
    }
    recipe={}; recipe.base=1; recipe.organic=1; recipe.grain=3;
    recipe.halation=2; recipe.bloom=2; recipe.softness=2; recipe.vignette=3;
    assert(filmJpeg(input,size,5,90,&out,&len,&recipe,&timing,&thumb));
    assert(filmJpeg(input,size,5,90,&serial,&serialLen,&recipe,&serialTiming,nullptr,false));
    assert(len==serialLen && !std::memcmp(out,serial,len));
    assert(thumb.width==320 && thumb.height==240);
    for(size_t i=0;i<static_cast<size_t>(thumb.width)*thumb.height;++i) {
        const auto v=thumbbuf[i]; assert(((v>>16)&255)==(v&255) && ((v>>8)&255)==(v&255));
    }
    d={}; d.err=jpeg_std_error(&de); jpeg_create_decompress(&d);
    jpeg_mem_src(&d,out,len); jpeg_read_header(&d,TRUE);
    assert(d.num_components==1 && d.image_width==4608 && d.image_height==3456);
    jpeg_destroy_decompress(&d); free(out); out=nullptr; free(serial); serial=nullptr;
    if(argc>1) {
        using namespace gccore::detail;
        jpeg_compress_struct small{}; jpeg_error_mgr se{}; small.err=jpeg_std_error(&se);
        jpeg_create_compress(&small);
        unsigned char* smallInput=nullptr; unsigned long smallLen=0;
        jpeg_mem_dest(&small,&smallInput,&smallLen);
        small.image_width=96; small.image_height=64; small.input_components=3; small.in_color_space=JCS_RGB;
        jpeg_set_defaults(&small); jpeg_set_quality(&small,95,TRUE); jpeg_start_compress(&small,TRUE);
        std::vector<uint8_t> smallRgb(96*3);
        while(small.next_scanline<small.image_height) {
            for(int x=0;x<96;++x) {
                smallRgb[3*x]=x*2; smallRgb[3*x+1]=small.next_scanline*4; smallRgb[3*x+2]=(x*7+small.next_scanline*3)%256;
            }
            JSAMPROW row=smallRgb.data(); jpeg_write_scanlines(&small,&row,1);
        }
        jpeg_finish_compress(&small); jpeg_destroy_compress(&small);
        for(int base=LUT_FIRST;base<=LUT_LAST;++base) {
            recipe={}; recipe.base=base; recipe.grain=1;
            assert(filmJpeg(smallInput,smallLen,5,95,&out,&len,&recipe,&timing));
            d={}; d.err=jpeg_std_error(&de); jpeg_create_decompress(&d);
            jpeg_mem_src(&d,out,len); jpeg_read_header(&d,TRUE);
            assert(d.num_components==(monoBase(base)?1:3) && d.image_width==96 && d.image_height==64);
            jpeg_destroy_decompress(&d); free(out); out=nullptr;
        }
        free(smallInput);
    }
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
