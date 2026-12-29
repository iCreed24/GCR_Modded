#pragma once
#include "gccore/film.h"
#include "film_lut.h"
#include <algorithm>
#include <cstdint>
#include <type_traits>

namespace gccore::detail {
inline uint8_t clip(int x) { return static_cast<uint8_t>(std::clamp(x, 0, 255)); }
inline int luma(int r, int g, int b) { return (54*r + 183*g + 19*b + 128) >> 8; }
template<int Style> inline void filmPixelFast(uint8_t& r, uint8_t& g, uint8_t& b) {
    const int red = r, green = g, blue = b;
    if constexpr (Style == 1) { // Classic B&W: a slight red filter, open shadows.
        const int v = (90*red + 148*green + 18*blue + 128) >> 8;
        r = g = b = clip(8 + (v*239 + 127)/255);
    } else if constexpr (Style == 2) { // Contrast B&W: stronger separation with a yellow filter.
        const int v = (112*red + 128*green + 16*blue + 128) >> 8;
        r = g = b = clip(128 + (v-128)*135/100);
    } else if constexpr (Style == 3) { // Pastel negative: reduced chroma, subtle warm highlights.
        const int y = luma(red, green, blue);
        const int lift = 12 + y*4/255;
        r = clip(lift + (y*28 + red*72)*89/10000 + y*6/255);
        g = clip(lift + (y*24 + green*76)*89/10000);
        b = clip(lift + (y*32 + blue*68)*89/10000 - y*5/255);
    } else if constexpr (Style == 4) { // Cinema soft: teal shadows, warm highlights, softer white.
        const int y = luma(red, green, blue);
        const int shadow = (255-y)*(255-y)/255;
        const int high = y*y/255;
        r = clip(10 + (y*20 + red*80)*91/10000 - shadow*10/255 + high*12/255);
        g = clip(10 + (y*20 + green*80)*91/10000 + shadow*7/255);
        b = clip(10 + (y*20 + blue*80)*91/10000 + shadow*13/255 - high*7/255);
    }
}

// Base color curves are functions of only luma and one channel. Precalculate
// them once, retaining the exact original integer rounding/clipping. Each
// base is 192 KiB, initialized lazily, shared by preview and writer threads.
template<int Base> struct BaseLut {
    uint8_t red[256][256], green[256][256], blue[256][256];
    BaseLut() {
        for (int y=0; y<256; ++y) {
            const int lift=12+y*4/255;
            const int shadow=(255-y)*(255-y)/255, high=y*y/255;
            for (int c=0; c<256; ++c) {
                if constexpr (Base==3) {
                    red[y][c]=clip(lift+(y*28+c*72)*89/10000+y*6/255);
                    green[y][c]=clip(lift+(y*24+c*76)*89/10000);
                    blue[y][c]=clip(lift+(y*32+c*68)*89/10000-y*5/255);
                } else {
                    red[y][c]=clip(10+(y*20+c*80)*91/10000-shadow*10/255+high*12/255);
                    green[y][c]=clip(10+(y*20+c*80)*91/10000+shadow*7/255);
                    blue[y][c]=clip(10+(y*20+c*80)*91/10000+shadow*13/255-high*7/255);
                }
            }
        }
    }
};
template<int Base> inline const BaseLut<Base>& baseLut() {
    static const BaseLut<Base> table;
    return table;
}

// A tiny per-recipe grade LUT replaces signed division, channel shifts and
// three intermediate clamps per pixel. The range of luma + scaled delta is
// [-255, 510], inclusive, for the supported 0..2x saturation scale.
struct RecipeTransform {
    FilmRecipe recipe{};
    uint8_t tone[256]{};
    int16_t delta[511]{};
    uint8_t redTone[766]{}, greenTone[766]{}, blueTone[766]{};
    int8_t noise[256]{};
    bool mono=false;
    const PackedFilmLut* stock=nullptr;
    bool stockNeutral=false;
    const BaseLut<3>* pastel=nullptr;
    const BaseLut<4>* cinema=nullptr;

    RecipeTransform() = default;
    explicit RecipeTransform(const FilmRecipe& r) : recipe(r), mono(monoBase(r.base)), stock(filmPackedLutData(r.base)) {
        stockNeutral=stock && r.contrast==0 && r.shadows==0 && r.highlights==0 &&
            (mono || (r.saturation==0 && r.warmth==0 && r.tint==0));
        if (stockNeutral) {
            for(int v=0;v<256;++v) noise[v]=static_cast<int8_t>((v-128)*r.grain/32);
            return;
        }
        if (r.base==3) pastel=&baseLut<3>();
        if (r.base==4) cinema=&baseLut<4>();
        for (int v=0; v<256; ++v) {
            const int lo=255-v;
            const int shadow=r.shadows*6*lo*lo/(255*255);
            const int high=r.highlights*6*v*v/(255*255);
            tone[v]=clip(128+(v-128)*(256+32*r.contrast)/256+shadow+high);
            noise[v]=static_cast<int8_t>((v-128)*r.grain/32);
        }
        if (!mono) {
            for (int d=-255; d<=255; ++d)
                delta[d+255]=static_cast<int16_t>(d*(256+64*r.saturation)/256);
            for (int v=-255; v<=510; ++v) {
                redTone[v+255]=tone[clip(v+r.warmth*5+r.tint*2)];
                greenTone[v+255]=tone[clip(v-r.tint*4)];
                blueTone[v+255]=tone[clip(v-r.warmth*5+r.tint*2)];
            }
        }
    }
    template<int Base, bool Grain, bool Preview=false> inline void pixel(uint8_t& r, uint8_t& g, uint8_t& b, uint32_t x, uint32_t y) const {
        if constexpr (Base==1 || Base==2) filmPixelFast<Base>(r,g,b);
        else if constexpr (Base>=5) packedLutPixel<Base==6 || Base==8,Preview>(*stock,r,g,b);
        else if constexpr (Base==3) {
            const int l=luma(r,g,b);
            r=pastel->red[l][r]; g=pastel->green[l][g]; b=pastel->blue[l][b];
        } else if constexpr (Base==4) {
            const int l=luma(r,g,b);
            r=cinema->red[l][r]; g=cinema->green[l][g]; b=cinema->blue[l][b];
        }
        int n=0;
        if constexpr (Grain) {
            uint32_t h=x*0x9e3779b1u ^ y*0x85ebca6bu;
            h^=h>>16; h*=0x7feb352du; h^=h>>15;
            n=noise[h&255u];
        }
        if constexpr (Base==7 || Base==8) {
            // Stock color is already finished; only apply the original grain.
            if constexpr (Grain) {
                r=clip(r+n);
                if constexpr (Base==8) g=b=r;
                else { g=clip(g+n); b=clip(b+n); }
            }
        } else if constexpr (Base==1 || Base==2 || Base==6) {
            if constexpr (Grain) r=g=b=clip(tone[r]+n);
            else r=g=b=tone[r];
        } else {
            int red=r+255, green=g+255, blue=b+255;
            if (recipe.saturation!=0) {
                const int l=luma(r,g,b);
                red=l+delta[r-l+255]+255;
                green=l+delta[g-l+255]+255;
                blue=l+delta[b-l+255]+255;
            }
            if constexpr (Grain) {
                r=clip(redTone[red]+n); g=clip(greenTone[green]+n); b=clip(blueTone[blue]+n);
            } else {
                r=redTone[red]; g=greenTone[green]; b=blueTone[blue];
            }
        }
    }

    template<bool Grain,class Fn> inline void dispatchStock(Fn&& fn) const {
        if (!stock) return;
        if (stockNeutral) {
            if(mono) fn(std::integral_constant<int,8>{},std::bool_constant<Grain>{});
            else fn(std::integral_constant<int,7>{},std::bool_constant<Grain>{});
        } else {
            if(mono) fn(std::integral_constant<int,6>{},std::bool_constant<Grain>{});
            else fn(std::integral_constant<int,5>{},std::bool_constant<Grain>{});
        }
    }
    // Select base/grain once per preview frame or JPEG scanline, not per pixel.
    template<class Fn> inline void dispatch(Fn&& fn) const {
        if (recipe.grain) {
            switch (recipe.base) {
                case 0: fn(std::integral_constant<int,0>{}, std::bool_constant<true>{}); break;
                case 1: fn(std::integral_constant<int,1>{}, std::bool_constant<true>{}); break;
                case 2: fn(std::integral_constant<int,2>{}, std::bool_constant<true>{}); break;
                case 3: fn(std::integral_constant<int,3>{}, std::bool_constant<true>{}); break;
                case 4: fn(std::integral_constant<int,4>{}, std::bool_constant<true>{}); break;
                default: dispatchStock<true>(fn); break;
            }
        } else {
            switch (recipe.base) {
                case 0: fn(std::integral_constant<int,0>{}, std::bool_constant<false>{}); break;
                case 1: fn(std::integral_constant<int,1>{}, std::bool_constant<false>{}); break;
                case 2: fn(std::integral_constant<int,2>{}, std::bool_constant<false>{}); break;
                case 3: fn(std::integral_constant<int,3>{}, std::bool_constant<false>{}); break;
                case 4: fn(std::integral_constant<int,4>{}, std::bool_constant<false>{}); break;
                default: dispatchStock<false>(fn); break;
            }
        }
    }
};
}
