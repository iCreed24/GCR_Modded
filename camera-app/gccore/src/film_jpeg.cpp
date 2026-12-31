#include "gccore/film.h"
#include "film_fast.h"
#include "film_effects.h"
#include "date_imprint.h"
#include "print_finish.h"
#include <csetjmp>
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <new>
#include <pthread.h>
#include <cstring>
#include <jpeglib.h>
#include <jerror.h>

namespace gccore {
namespace {
using Clock=std::chrono::steady_clock;
inline void elapsed(uint64_t& total, Clock::time_point from) {
    total+=static_cast<uint64_t>(std::chrono::duration_cast<std::chrono::microseconds>(Clock::now()-from).count());
}
// No libjpeg state is touched by the worker. It only transforms independent
// decoded scanlines, with the original absolute x/y grain coordinates.
void gradeRows(JSAMPARRAY rows, JDIMENSION count, JDIMENSION width, JDIMENSION firstY,
               int style, const detail::RecipeTransform& transform, const detail::FilmEffects* effects) {
    if (style==5) {
        auto run=[&](auto applyEffects) { transform.dispatch([&](auto base, auto grain) {
            constexpr int Base=decltype(base)::value;
            constexpr bool Grain=decltype(grain)::value;
            for (JDIMENSION y=0; y<count; ++y) {
                auto* rgb=rows[y];
                for (JDIMENSION x=0; x<width; ++x) {
                    auto r=rgb[3*x], g=rgb[3*x+1], b=rgb[3*x+2];
                    transform.pixel<Base,Grain>(r,g,b,x,firstY+y);
                    if constexpr (decltype(applyEffects)::value) effects->pixel(r,g,b,x,firstY+y);
                    if constexpr (Base==1 || Base==2 || Base==6 || Base==8) rgb[x]=r;
                    else { rgb[3*x]=r; rgb[3*x+1]=g; rgb[3*x+2]=b; }
                }
            }
        }); };
        if(effects) run(std::true_type{}); else run(std::false_type{});
        return;
    }
    for (JDIMENSION y=0; y<count; ++y) {
        auto* rgb=rows[y];
        switch (style) {
            case 1: for (JDIMENSION x=0; x<width; ++x) {
                auto r=rgb[3*x], g=rgb[3*x+1], b=rgb[3*x+2];
                detail::filmPixelFast<1>(r,g,b); rgb[x]=r;
            } break;
            case 2: for (JDIMENSION x=0; x<width; ++x) {
                auto r=rgb[3*x], g=rgb[3*x+1], b=rgb[3*x+2];
                detail::filmPixelFast<2>(r,g,b); rgb[x]=r;
            } break;
            case 3: {
                for (JDIMENSION x=0; x<width; ++x) {
                    detail::filmPixelFast<3>(rgb[3*x],rgb[3*x+1],rgb[3*x+2]);
                }
                break;
            }
            case 4: {
                for (JDIMENSION x=0; x<width; ++x) {
                    detail::filmPixelFast<4>(rgb[3*x],rgb[3*x+1],rgb[3*x+2]);
                }
                break;
            }
        }
    }
}

// One helper for the whole JPEG, not one thread per stripe. All libjpeg calls
// happen only when the helper is idle, including error/longjmp cleanup.
// Thread/resource initialization failure leaves the serial grade available.
struct GradeWorker {
    pthread_t thread{};
    pthread_mutex_t mutex{};
    pthread_cond_t cv{};
    bool active=false, pending=false, stopping=false;
    JSAMPARRAY rows=nullptr;
    JDIMENSION count=0,width=0,firstY=0;
    int style=0;
    const detail::RecipeTransform* transform=nullptr;
    const detail::FilmEffects* effects=nullptr;

    static void* run(void* opaque) {
        auto& w=*static_cast<GradeWorker*>(opaque);
        pthread_mutex_lock(&w.mutex);
        for (;;) {
            while (!w.pending && !w.stopping) pthread_cond_wait(&w.cv,&w.mutex);
            if (w.stopping) break;
            pthread_mutex_unlock(&w.mutex);
            gradeRows(w.rows,w.count,w.width,w.firstY,w.style,*w.transform,w.effects);
            pthread_mutex_lock(&w.mutex);
            w.pending=false;
            pthread_cond_broadcast(&w.cv);
        }
        pthread_mutex_unlock(&w.mutex);
        return nullptr;
    }
    bool start(int s, const detail::RecipeTransform& t, const detail::FilmEffects* e) {
        style=s; transform=&t; effects=e;
        if (pthread_mutex_init(&mutex,nullptr)!=0) return false;
        if (pthread_cond_init(&cv,nullptr)!=0) {pthread_mutex_destroy(&mutex); return false;}
        if (pthread_create(&thread,nullptr,run,this)!=0) {
            pthread_cond_destroy(&cv); pthread_mutex_destroy(&mutex); return false;
        }
        active=true;
        return true;
    }
    void grade(JSAMPARRAY batch, JDIMENSION n, JDIMENSION w, JDIMENSION y,
               int s, const detail::RecipeTransform& t, const detail::FilmEffects* e) {
        if (!active || n<2) { gradeRows(batch,n,w,y,s,t,e); return; }
        const JDIMENSION half=n/2;
        pthread_mutex_lock(&mutex);
        rows=batch+half; count=n-half; width=w; firstY=y+half; pending=true;
        pthread_cond_broadcast(&cv);
        pthread_mutex_unlock(&mutex);
        gradeRows(batch,half,w,y,s,t,e);
        pthread_mutex_lock(&mutex);
        while (pending) pthread_cond_wait(&cv,&mutex);
        pthread_mutex_unlock(&mutex);
    }
    void stop() {
        if (!active) return;
        pthread_mutex_lock(&mutex);
        stopping=true;
        pthread_cond_broadcast(&cv);
        pthread_mutex_unlock(&mutex);
        pthread_join(thread,nullptr);
        pthread_cond_destroy(&cv);
        pthread_mutex_destroy(&mutex);
        active=false;
    }
    ~GradeWorker() { stop(); }
};

// 4x4 stratified samples per thumbnail pixel, accumulated a single output
// row at a time. Bounded memory; colors come from the actual graded pixels
// and are not re-decoded/re-graded. Small source images repeat sample positions.
struct ThumbBuilder {
    FilmThumbnail* target=nullptr;
    int sw=0,sh=0,w=0,h=0,ty=0,subY=0;
    int sx[FILM_THUMB_EDGE][4]{};
    uint16_t sums[FILM_THUMB_EDGE][3]{};

    void init(FilmThumbnail* dst, int width, int height) {
        if (!dst || !dst->pixels || width<=0 || height<=0) return;
        sw=width; sh=height;
        const int longest=std::max(sw,sh);
        const int edge=std::min(FILM_THUMB_EDGE,longest);
        w=std::max(1,sw*edge/longest); h=std::max(1,sh*edge/longest);
        if (dst->capacity<static_cast<size_t>(w)*h) return;
        target=dst;
        for (int x=0;x<w;++x) for(int k=0;k<4;++k)
            sx[x][k]=((8*x+2*k+1)*sw)/(8*w);
    }
    void collect(JSAMPARRAY rows, JDIMENSION n, JDIMENSION firstY, bool mono) {
        if (!target) return;
        for (JDIMENSION i=0;i<n && ty<h;++i) {
            const int y=static_cast<int>(firstY+i);
            const auto* rgb=rows[i];
            while (ty<h && ((8*ty+2*subY+1)*sh)/(8*h)==y) {
                for (int x=0;x<w;++x) for(int k=0;k<4;++k) {
                    const int q=sx[x][k];
                    if (mono) sums[x][0]+=rgb[q];
                    else {
                        sums[x][0]+=rgb[3*q]; sums[x][1]+=rgb[3*q+1]; sums[x][2]+=rgb[3*q+2];
                    }
                }
                if (++subY==4) {
                    for (int x=0;x<w;++x) {
                        const uint32_t r=(sums[x][0]+8)/16;
                        const uint32_t g=mono?r:(sums[x][1]+8)/16;
                        const uint32_t b=mono?r:(sums[x][2]+8)/16;
                        target->pixels[static_cast<size_t>(ty)*w+x]=0xff000000u|(r<<16)|(g<<8)|b;
                    }
                    ++ty; subY=0;
                    std::memset(sums,0,sizeof(sums));
                }
            }
        }
    }
    void finish() {
        if (target && ty==h) { target->width=w; target->height=h; }
    }
};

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
    GradeWorker worker;
    detail::FilmEffects* effects=nullptr;
    ThumbBuilder thumb;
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
        worker.stop();
        delete effects;
        jpeg_destroy_decompress(&dec);
        jpeg_destroy_compress(&enc);
        std::free(data);
    }
};
}
bool filmJpeg(const uint8_t* input, size_t size, int style, int quality, unsigned char** out, unsigned long* outSize, const FilmRecipe* recipe, FilmTimings* timings, FilmThumbnail* thumbnail, bool parallel, const char* dateImprint, int orientation, unsigned finish) {
    if (thumbnail) { thumbnail->width=0; thumbnail->height=0; }
    if (timings) *timings={};
    if (!out || !outSize) return false;
    *out = nullptr; *outSize = 0;
    if (!input || !size || (!validFilm(style) && !(style==0 && (dateImprint || finish))) || quality < 1 || quality > 100 ||
        (finish && (orientation<1 || orientation>8)) ||
        (style==5 && (!recipe || !validRecipe(*recipe))) ||
        (dateImprint && !detail::DateImprint::valid(dateImprint,orientation))) return false;
    const auto start=timings ? Clock::now() : Clock::time_point{};
    const detail::RecipeTransform transform = style==5 ? detail::RecipeTransform(detail::baseGrade(*recipe)) : detail::RecipeTransform();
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
    if(style==5 && detail::hasEffects(*recipe)) {
        j->effects=new(std::nothrow) detail::FilmEffects(*recipe,j->dec.image_width,j->dec.image_height,transform.mono);
        if(!j->effects) { delete j; return false; }
        if(detail::spatialEffects(*recipe)) {
            // Scaled IDCT analysis pass: one scanline, no full-resolution RGB buffer.
            j->dec.scale_num=1; j->dec.scale_denom=8;
            j->dec.out_color_space=JCS_RGB;
            jpeg_start_decompress(&j->dec);
            JSAMPARRAY sample=(*j->dec.mem->alloc_sarray)(reinterpret_cast<j_common_ptr>(&j->dec),JPOOL_IMAGE,j->dec.output_width*3,1);
            int gy=0;
            while(j->dec.output_scanline<j->dec.output_height) {
                const int y=j->dec.output_scanline;
                if(jpeg_read_scanlines(&j->dec,sample,1)!=1) { delete j; return false; }
                while(gy<j->effects->gh && j->effects->sampleY(gy,j->dec.output_height)==y) {
                    for(int gx=0;gx<j->effects->gw;++gx) {
                        const int x=j->effects->sampleX(gx,j->dec.output_width);
                        j->effects->sample(gx,gy,sample[0][3*x],sample[0][3*x+1],sample[0][3*x+2],transform);
                    }
                    ++gy;
                }
            }
            jpeg_finish_decompress(&j->dec);
            j->effects->finish();
            jpeg_mem_src(&j->dec,input,static_cast<unsigned long>(size));
            if(jpeg_read_header(&j->dec,TRUE)!=JPEG_HEADER_OK) { delete j; return false; }
            j->dec.scale_num=1; j->dec.scale_denom=1;
        }
    }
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
    const bool mono = style==1 || style==2 || (style==5 && transform.mono);
    // The RGB-to-monochrome weighting is unchanged. Encode only one channel for B&W:
    // libjpeg no longer computes/stores two near-zero chroma planes.
    j->enc.input_components = mono ? 1 : 3;
    j->enc.in_color_space = mono ? JCS_GRAYSCALE : JCS_RGB;
    const detail::DateImprint stamp(dateImprint,orientation,j->dec.output_width,j->dec.output_height);
    if(dateImprint && !stamp.fits()) {delete j;return false;}
    jpeg_set_defaults(&j->enc);
    jpeg_set_quality(&j->enc, quality, TRUE);
    jpeg_start_compress(&j->enc, TRUE);
    if (timings) elapsed(j->timings.encodeUs, j->stamp);
    // 32 RGB scanlines: about 432 KiB at GC200 full resolution (bounded
    // to 768 KiB for the maximum accepted width). No full-frame RGB heap.
    constexpr JDIMENSION STRIPE=32;
    JSAMPARRAY rows=(*j->dec.mem->alloc_sarray)(
        reinterpret_cast<j_common_ptr>(&j->dec),JPOOL_IMAGE,j->dec.output_width*3,STRIPE);
    if (timings) j->stamp=Clock::now();
    if (parallel && style==5 && j->dec.output_width>=1024 && j->dec.output_height>=64)
        j->worker.start(style,transform,j->effects);
    j->timings.workers=j->worker.active?2:1;
    j->thumb.init(thumbnail,static_cast<int>(j->dec.output_width),static_cast<int>(j->dec.output_height));
    if (timings) elapsed(j->timings.gradeUs,j->stamp);
    while (j->dec.output_scanline<j->dec.output_height) {
        const JDIMENSION y=j->dec.output_scanline;
        const JDIMENSION want=std::min(STRIPE,j->dec.output_height-y);
        JDIMENSION read=0;
        if (timings) j->stamp=Clock::now();
        while (read<want) {
            const auto n=jpeg_read_scanlines(&j->dec,rows+read,want-read);
            if (!n) { delete j; return false; }
            read+=n;
        }
        if (timings) {elapsed(j->timings.decodeUs,j->stamp); j->stamp=Clock::now();}
        j->worker.grade(rows,read,j->dec.output_width,y,style,transform,j->effects);
        if(finish) {
            const detail::PrintFinish print{finish,int(j->dec.output_width),int(j->dec.output_height),mono?1:3};
            for(JDIMENSION i=0;i<read;++i) print.row(rows[i],y+i,orientation);
        }
        if(dateImprint) for(JDIMENSION i=0;i<read;++i) stamp.row(rows[i],y+i,mono);
        if (timings) {elapsed(j->timings.gradeUs,j->stamp); j->stamp=Clock::now();}
        j->thumb.collect(rows,read,y,mono);
        if (timings) {elapsed(j->timings.thumbUs,j->stamp); j->stamp=Clock::now();}
        JDIMENSION written=0;
        while (written<read) {
            const auto n=jpeg_write_scanlines(&j->enc,rows+written,read-written);
            if (!n) { delete j; return false; }
            written+=n;
        }
        if (timings) elapsed(j->timings.encodeUs,j->stamp);
    }
    if (timings) j->stamp=Clock::now();
    jpeg_finish_decompress(&j->dec);
    if (timings) { elapsed(j->timings.decodeUs, j->stamp); j->stamp=Clock::now(); }
    jpeg_finish_compress(&j->enc);
    if (timings) { elapsed(j->timings.encodeUs, j->stamp); *timings=j->timings; }
    j->thumb.finish();
    *out = j->data; *outSize = j->size;
    j->data = nullptr;
    delete j;
    return true;
}
}
