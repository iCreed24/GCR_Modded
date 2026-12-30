#include "gccore/film.h"
#include "film_fast.h"
#include "film_effects.h"
#include <memory>
#include <new>
#include <atomic>
#include <cstring>
#include <mutex>

namespace gccore {
namespace {
constexpr size_t lutBytes=detail::LUT_VALUES*detail::LUT_COUNT;
uint8_t tables[lutBytes]{};
detail::PackedFilmLut packedTables[detail::LUT_COUNT]{};
std::mutex lutLock;
std::atomic<bool> lutReady{false};
}
bool installFilmLuts(const uint8_t* data,size_t size) {
    if (!data || size!=lutBytes) return false;
    std::lock_guard<std::mutex> lock(lutLock);
    if (lutReady.load(std::memory_order_acquire)) return std::memcmp(tables,data,size)==0;
    for(int base=detail::LUT_FIRST;base<=detail::LUT_LAST;++base) {
        if(!detail::monoBase(base)) continue;
        const auto* row=data+(base-detail::LUT_FIRST)*detail::LUT_VALUES;
        for(int i=0;i<detail::LUT_VALUES;i+=3)
            if(row[i]!=row[i+1] || row[i]!=row[i+2]) return false;
    }
    std::memcpy(tables,data,size);
    for(int i=0;i<detail::LUT_COUNT;++i)
        detail::packFilmLut(tables+i*detail::LUT_VALUES,packedTables[i]);
    lutReady.store(true,std::memory_order_release);
    return true;
}
const uint8_t* detail::filmLutData(int base) {
    return base>=LUT_FIRST && base<=LUT_LAST && lutReady.load(std::memory_order_acquire)
        ? tables+(base-LUT_FIRST)*LUT_VALUES : nullptr;
}
const detail::PackedFilmLut* detail::filmPackedLutData(int base) {
    return base>=LUT_FIRST && base<=LUT_LAST && lutReady.load(std::memory_order_acquire)
        ? packedTables+(base-LUT_FIRST) : nullptr;
}
const char* filmLutKernel() {
#if defined(__ARM_NEON) && !defined(GC_LUT_FORCE_SCALAR)
    return "neon16";
#elif UINTPTR_MAX >= UINT64_MAX && !defined(GC_LUT_TEST_32BIT)
    return "packed64";
#else
    return "packed32";
#endif
}
using detail::clip;
using detail::filmPixelFast;
bool validFilm(int style) { return style >= 1 && style <= 5; }
bool validRecipe(const FilmRecipe& r) {
    const auto signedLevel=[](int n){ return n>=-4 && n<=4; };
    return r.base>=0 && r.base<=detail::LUT_LAST && (r.base<detail::LUT_FIRST || detail::filmLutData(r.base)) && r.grain>=0 && r.grain<=4 &&
        r.organic>=0 && r.organic<=1 && r.halation>=0 && r.halation<=4 && r.bloom>=0 && r.bloom<=4 &&
        r.softness>=0 && r.softness<=4 && r.vignette>=0 && r.vignette<=4 && signedLevel(r.contrast) && signedLevel(r.saturation) && signedLevel(r.warmth) &&
        signedLevel(r.tint) && signedLevel(r.shadows) && signedLevel(r.highlights);
}
void filmPixel(int style, uint8_t& r, uint8_t& g, uint8_t& b) {
    switch (style) {
        case 1: filmPixelFast<1>(r,g,b); break;
        case 2: filmPixelFast<2>(r,g,b); break;
        case 3: filmPixelFast<3>(r,g,b); break;
        case 4: filmPixelFast<4>(r,g,b); break;
        default: break;
    }
}

template<int Step, int Style, int Base=0, bool Grain=false> static void previewFast(const uint8_t* nv21, int w, int h, uint32_t* output, const detail::RecipeTransform* recipe) {
    const size_t pixels = static_cast<size_t>(w)*h;
    for (int y = 0; y < h; y += Step) {
        const auto* yRow = nv21 + static_cast<size_t>(y)*w;
        const auto* uvRow = nv21 + pixels + static_cast<size_t>(y/2)*w;
        for (int x = 0; x < w; x += Step) {
            const int uv = x & ~1;
            // Android NV21, BT.601 limited range. Clamp negative numerators
            // before shifting: the old signed division followed by clip
            // returned zero for those too, so RGB rounding is unchanged.
            const int l = 298*std::max(0, static_cast<int>(yRow[x])-16)+128;
            const int v = static_cast<int>(uvRow[uv])-128;
            const int u = static_cast<int>(uvRow[uv+1])-128;
            uint8_t r = static_cast<uint8_t>(std::min(255,std::max(0,l+409*v)>>8));
            uint8_t g = static_cast<uint8_t>(std::min(255,std::max(0,l-100*u-208*v)>>8));
            uint8_t b = static_cast<uint8_t>(std::min(255,std::max(0,l+516*u)>>8));
            if constexpr (Style == 5) recipe->pixel<Base,Grain,true>(r,g,b,x/Step,y/Step);
            else filmPixelFast<Style>(r, g, b);
            *output++ = 0xff000000u | (static_cast<uint32_t>(r)<<16) | (static_cast<uint32_t>(g)<<8) | b;
        }
    }
}
template<int Step> static bool previewDispatch(const uint8_t* nv21,int w,int h,int style,uint32_t* output,const FilmRecipe* recipe) {
    switch (style) {
        case 1: previewFast<Step,1>(nv21,w,h,output,nullptr); break;
        case 2: previewFast<Step,2>(nv21,w,h,output,nullptr); break;
        case 3: previewFast<Step,3>(nv21,w,h,output,nullptr); break;
        case 4: previewFast<Step,4>(nv21,w,h,output,nullptr); break;
        case 5: {
            const detail::RecipeTransform transform(*recipe);
            transform.dispatch([&](auto base, auto grain) {
                previewFast<Step,5,decltype(base)::value,decltype(grain)::value>(nv21,w,h,output,&transform);
            });
            break;
        }
        default: return false;
    }
    return true;
}
bool filmPreview(const uint8_t* nv21, size_t size, int w, int h, int style, uint32_t* output, size_t count, const FilmRecipe* recipe, int step) {
    if (!nv21 || !output || !validFilm(style) || w < 2 || h < 2 || w > 4096 || h > 4096 || w%2 || h%2 || (step<1 || step>3) || w%step || h%step) return false;
    const size_t pixels = static_cast<size_t>(w)*h;
    if (size < pixels*3/2 || count < pixels/(step*step) || (style==5 && (!recipe || !validRecipe(*recipe)))) return false;
    if(style==5 && detail::hasEffects(*recipe)) {
        const auto grade=detail::baseGrade(*recipe);
        const detail::RecipeTransform transform(grade);
        const int ow=w/step, oh=h/step;
        auto effect=std::unique_ptr<detail::FilmEffects>(new(std::nothrow) detail::FilmEffects(*recipe,ow,oh,transform.mono));
        if(!effect) return false;
        if(detail::spatialEffects(*recipe)) {
            for(int gy=0;gy<effect->gh;++gy) for(int gx=0;gx<effect->gw;++gx) {
                const int x=effect->sampleX(gx,ow)*step, y=effect->sampleY(gy,oh)*step;
                const int l=298*std::max(0,int(nv21[y*w+x])-16)+128;
                const auto* uv=nv21+pixels+(y/2)*w+(x&~1);
                const int v=int(uv[0])-128,u=int(uv[1])-128;
                effect->sample(gx,gy,clip(std::max(0,l+409*v)>>8),clip(std::max(0,l-100*u-208*v)>>8),clip(std::max(0,l+516*u)>>8),transform);
            }
            effect->finish();
        }
        if(!(step==1 ? previewDispatch<1>(nv21,w,h,style,output,&grade) :
            step==2 ? previewDispatch<2>(nv21,w,h,style,output,&grade) : previewDispatch<3>(nv21,w,h,style,output,&grade))) return false;
        for(int y=0;y<oh;++y) for(int x=0;x<ow;++x) {
            auto& p=output[y*ow+x];
            uint8_t r=p>>16,g=p>>8,b=p;
            effect->pixel(r,g,b,x,y);
            p=0xff000000u|(uint32_t(r)<<16)|(uint32_t(g)<<8)|b;
        }
        return true;
    }
    return step==1 ? previewDispatch<1>(nv21,w,h,style,output,recipe) :
            step==2 ? previewDispatch<2>(nv21,w,h,style,output,recipe) : previewDispatch<3>(nv21,w,h,style,output,recipe);
}
}
