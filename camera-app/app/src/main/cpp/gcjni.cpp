// JNI bridge from the app to gccore.

#include <jni.h>
#include <unistd.h>

#include <cstdio>
#include <exception>
#include <string>

#include "gccore/dng.h"
#ifdef GCCORE_WITH_JPEG
#include "gccore/jpeg.h"
#endif

namespace {

std::string str(JNIEnv* env, jstring s) {
    // No JNI call with an exception pending (an earlier str() that failed); the caller checks
    if (!s || env->ExceptionCheck()) return {};
    // Null with an OutOfMemoryError pending
    const char* c = env->GetStringUTFChars(s, nullptr);
    if (!c) return {};
    std::string r;
    try {
        r = c;
    } catch (...) {
        env->ReleaseStringUTFChars(s, c);
        throw;
    }
    env->ReleaseStringUTFChars(s, c);
    return r;
}

}  // namespace

/**
 * NativeDng.write: writes [raw] (the HAL's raw10be or raw12be frame) as a DNG to [fd].
 * layout = {width, height, left, top, right, bottom, bits (10 or 12)}; levels = {black, white};
 * exposure = {iso, seconds, fNumber, focalMm, focal35mm, biasEv, program, orientation};
 * model = the TIFF Model ("EK-GC100"; null keeps that default);
 * xmp = the app's XMP properties (DngMeta::xmpProperties; may be null);
 * gps = {latitude, longitude, hasAltitude (0/1), altitude m, fix time ms UTC, accuracy m
 * (0 = unknown)}, or null for no geotag;
 * preview = the ISP JPEG to embed full size (may be null).
 * Returns null on success, or the error. A JNI failure (a short array, no memory to pin an
 * array or read a string) returns with its Java exception pending, before anything is written.
 */
extern "C" JNIEXPORT jstring JNICALL
Java_com_simoneluconi_gccamera_raw_NativeDng_write(JNIEnv* env, jclass, jbyteArray raw, jintArray layout,
                                                   jdoubleArray levels, jstring cfa, jdoubleArray exposure,
                                                   jstring dateTime, jstring offsetTime, jstring software,
                                                   jstring artist, jstring copyright, jstring model,
                                                   jstring xmp, jdoubleArray gps, jbyteArray preview, jint fd) {
    jint l[7];
    env->GetIntArrayRegion(layout, 0, 7, l);
    jdouble lv[2];
    env->GetDoubleArrayRegion(levels, 0, 2, lv);
    jdouble ex[8];
    env->GetDoubleArrayRegion(exposure, 0, 8, ex);
    jdouble g[6] = {};
    if (gps) env->GetDoubleArrayRegion(gps, 0, 6, g);
    // A short array throws on the Java side; nothing below may run with garbage
    if (env->ExceptionCheck()) return nullptr;

    gccore::RawFrame frame;
    gccore::DngMeta meta;
    // C++ exceptions (bad_alloc) must not cross into the VM: they would abort the app
    try {
        frame.width = l[0];
        frame.height = l[1];
        frame.left = l[2];
        frame.top = l[3];
        frame.right = l[4];
        frame.bottom = l[5];
        frame.bits = l[6];
        frame.black = lv[0];
        frame.white = lv[1];
        std::string cfaStr = str(env, cfa);
        if (env->ExceptionCheck()) return nullptr;
        if (!gccore::parseCfa(cfaStr.c_str(), frame.cfa)) return env->NewStringUTF("bad raw-cfa");

        meta.iso = static_cast<int>(ex[0]);
        meta.exposureSeconds = ex[1];
        meta.fNumber = ex[2];
        meta.focalMm = ex[3];
        meta.focal35mm = static_cast<int>(ex[4]);
        meta.biasEv = ex[5];
        meta.exposureProgram = static_cast<int>(ex[6]);
        meta.orientation = static_cast<int>(ex[7]);
        meta.dateTime = str(env, dateTime);
        meta.offsetTime = str(env, offsetTime);
        meta.software = str(env, software);
        meta.artist = str(env, artist);
        meta.copyright = str(env, copyright);
        if (model) meta.model = str(env, model);
        meta.xmpProperties = str(env, xmp);
        // A string that could not be read (no memory) has thrown
        if (env->ExceptionCheck()) return nullptr;
        if (gps) {
            meta.hasGps = true;
            meta.latitude = g[0];
            meta.longitude = g[1];
            meta.hasAltitude = g[2] != 0;
            meta.altitude = g[3];
            meta.gpsTimeMs = static_cast<int64_t>(g[4]);
            meta.gpsAccuracy = g[5];
        }
    } catch (const std::exception& e) {
        return env->NewStringUTF(e.what());
    }

    // A 20 MB array lives in ART's non-moving large-object space, so this does not copy.
    // A failed pin has thrown OutOfMemoryError: return with it, the caller drops the row
    jbyte* data = env->GetByteArrayElements(raw, nullptr);
    if (!data) return nullptr;
    frame.data = reinterpret_cast<const uint8_t*>(data);
    frame.size = static_cast<size_t>(env->GetArrayLength(raw));
    jbyte* jpeg = nullptr;
    if (preview) {
        jpeg = env->GetByteArrayElements(preview, nullptr);
        if (!jpeg) {
            env->ReleaseByteArrayElements(raw, data, JNI_ABORT);
            return nullptr;
        }
        meta.previewJpeg = reinterpret_cast<const uint8_t*>(jpeg);
        meta.previewJpegSize = static_cast<size_t>(env->GetArrayLength(preview));
    }

    std::string error;
    bool ok = false;
    int own = dup(fd);
    FILE* f = own >= 0 ? fdopen(own, "wb") : nullptr;
    if (f) {
        try {
#ifdef GCCORE_WITH_JPEG
            // The ISP's own white balance, read back from its JPEG (far better than grey world)
            if (meta.previewJpeg) {
                gccore::IspParams p;
                if (gccore::matchIsp(frame, meta.previewJpeg, meta.previewJpegSize,
                                     meta.focalMm > 0 ? meta.focalMm : 4.1, gccore::opticalCentreOf(meta.model), p)) {
                    for (int c = 0; c < 3; c++) meta.neutral[c] = p.neutral[c];
                }
            }
#endif
            // Large writes: fewer syscalls through the card's FUSE layer
            setvbuf(f, nullptr, _IOFBF, 512 * 1024);
            ok = gccore::writeDng(frame, meta, f, &error);
        } catch (const std::exception& e) {
            ok = false;
            error = e.what();
        }
        if (std::fclose(f) != 0 && ok) {
            ok = false;
            error = "close failed";
        }
    } else {
        if (own >= 0) close(own);
        error = "cannot open the output";
    }
    if (jpeg) env->ReleaseByteArrayElements(preview, jpeg, JNI_ABORT);
    env->ReleaseByteArrayElements(raw, data, JNI_ABORT);
    return ok ? nullptr : env->NewStringUTF(error.c_str());
}

#include "gccore/film.h"
#include <cstdlib>
#include <limits>

extern "C" JNIEXPORT jboolean JNICALL
Java_com_simoneluconi_gccamera_camera_NativeFilm_installLuts(JNIEnv* env, jclass, jbyteArray bytes) {
    if (!bytes) return JNI_FALSE;
    const jsize size=env->GetArrayLength(bytes);
    jbyte* data=env->GetByteArrayElements(bytes,nullptr);
    if (!data) return JNI_FALSE;
    const bool ok=gccore::installFilmLuts(reinterpret_cast<const uint8_t*>(data),size);
    env->ReleaseByteArrayElements(bytes,data,JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_simoneluconi_gccamera_camera_NativeFilm_lutKernel(JNIEnv* env, jclass) {
    return env->NewStringUTF(gccore::filmLutKernel());
}
static bool readFilmRecipe(JNIEnv* env, jint style, jintArray values, gccore::FilmRecipe& recipe) {
    if (style != 5) return values == nullptr;
    if (!values) return false;
    const auto n=env->GetArrayLength(values);
    if (n!=8 && n!=13) return false;
    jint v[13]{}; env->GetIntArrayRegion(values, 0, n, v);
    if (env->ExceptionCheck()) return false;
    recipe = {v[0],v[1],v[2],v[3],v[4],v[5],v[6],v[7],v[8],v[9],v[10],v[11],v[12]};
    return gccore::validRecipe(recipe);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_simoneluconi_gccamera_camera_NativeFilm_preview(JNIEnv* env, jclass, jbyteArray input, jint w, jint h, jint style, jintArray recipeValues, jint step, jintArray pixels) {
    gccore::FilmRecipe recipe;
    if (!readFilmRecipe(env, style, recipeValues, recipe)) return JNI_FALSE;
    if (!input || !pixels || w < 2 || h < 2 || w > 4096 || h > 4096 || w%2 || h%2 || (step<1 || step>3) || w%step || h%step || !gccore::validFilm(style)) return JNI_FALSE;
    const auto size = env->GetArrayLength(input);
    const auto count = env->GetArrayLength(pixels);
    if (count < static_cast<jlong>(w)*h/(step*step) || size < static_cast<jlong>(w)*h*3/2) return JNI_FALSE;
    jbyte* data = env->GetByteArrayElements(input, nullptr);
    if (!data) return JNI_FALSE;
    jint* out = env->GetIntArrayElements(pixels, nullptr);
    if (!out) {
        env->ReleaseByteArrayElements(input, data, JNI_ABORT);
        return JNI_FALSE;
    }
    const bool ok = gccore::filmPreview(reinterpret_cast<uint8_t*>(data), size, w, h, style, reinterpret_cast<uint32_t*>(out), count, &recipe, step);
    env->ReleaseIntArrayElements(pixels, out, ok ? 0 : JNI_ABORT);
    env->ReleaseByteArrayElements(input, data, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_simoneluconi_gccamera_camera_NativeFilm_jpeg(JNIEnv* env, jclass, jbyteArray input, jint style, jintArray recipeValues, jint quality, jlongArray timingValues, jintArray thumbnailPixels, jstring dateImprint, jint orientation, jint finish) {
    gccore::FilmRecipe recipe;
    if (!readFilmRecipe(env, style, recipeValues, recipe)) return nullptr;
    if (!input || !timingValues || env->GetArrayLength(timingValues)!=7) return nullptr;
    char stamp[9]{};
    if(dateImprint) {
        if(env->GetStringLength(dateImprint)!=8) return nullptr;
        jchar chars[8];env->GetStringRegion(dateImprint,0,8,chars);
        if(env->ExceptionCheck()) return nullptr;
        for(int i=0;i<8;++i) {if(chars[i]>127)return nullptr;stamp[i]=static_cast<char>(chars[i]);}
    }
    const auto size = env->GetArrayLength(input);
    jbyte* data = env->GetByteArrayElements(input, nullptr);
    if (!data) return nullptr;
    unsigned char* output = nullptr;
    unsigned long length = 0;
    gccore::FilmTimings timings;
    constexpr size_t thumbCapacity=gccore::FILM_THUMB_EDGE*gccore::FILM_THUMB_EDGE;
    gccore::FilmThumbnail thumbnail;
    if (thumbnailPixels && env->GetArrayLength(thumbnailPixels)>=static_cast<jsize>(thumbCapacity)) {
        thumbnail.pixels=static_cast<uint32_t*>(std::malloc(thumbCapacity*sizeof(uint32_t)));
        thumbnail.capacity=thumbCapacity;
    }
    const bool ok = gccore::filmJpeg(reinterpret_cast<uint8_t*>(data), size, style, quality, &output, &length, &recipe, &timings, &thumbnail, true, dateImprint?stamp:nullptr, orientation, static_cast<unsigned>(finish));
    env->ReleaseByteArrayElements(input, data, JNI_ABORT);
    jbyteArray result = nullptr;
    if (ok && length <= static_cast<unsigned long>(std::numeric_limits<jsize>::max())) {
        const jlong v[7] = {static_cast<jlong>(timings.decodeUs), static_cast<jlong>(timings.gradeUs),
            static_cast<jlong>(timings.encodeUs), static_cast<jlong>(timings.thumbUs),
            timings.workers, thumbnail.width, thumbnail.height};
        env->SetLongArrayRegion(timingValues, 0, 7, v);
        if (!env->ExceptionCheck() && thumbnail.pixels && thumbnail.width>0 && thumbnail.height>0)
            env->SetIntArrayRegion(thumbnailPixels,0,thumbnail.width*thumbnail.height,
                reinterpret_cast<const jint*>(thumbnail.pixels));
        if (env->ExceptionCheck()) { std::free(thumbnail.pixels); std::free(output); return nullptr; }
        result = env->NewByteArray(static_cast<jsize>(length));
        if (result) env->SetByteArrayRegion(result, 0, static_cast<jsize>(length), reinterpret_cast<const jbyte*>(output));
    }
    std::free(thumbnail.pixels);
    std::free(output);
    return result;
}
