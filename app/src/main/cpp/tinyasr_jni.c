#define _GNU_SOURCE
#include <android/log.h>
#include <jni.h>
#include <sched.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "include/tinyasr.h"
#include "include/tinylid.h"

#define LOG_TAG "TinyAsrJni"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static int pin_to_big_cores(void) {
    int cap[CPU_SETSIZE];
    int n = 0;
    int max_cap = 0;
    int big = 0;
    for (; n < CPU_SETSIZE; n++) {
        char path[64];
        snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/cpu_capacity", n);
        FILE *f = fopen(path, "r");
        if (!f) break;
        if (fscanf(f, "%d", &cap[n]) != 1) cap[n] = 0;
        fclose(f);
        if (cap[n] > max_cap) max_cap = cap[n];
    }
    if (n <= 0 || max_cap <= 0) return 0;
    cpu_set_t set;
    CPU_ZERO(&set);
    for (int i = 0; i < n; i++) {
        if (cap[i] * 10 >= max_cap * 9) {
            CPU_SET(i, &set);
            big++;
        }
    }
    if (big > 0) {
        sched_setaffinity(0, sizeof(set), &set);
    }
    return big;
}

static uint8_t *read_entire_file(const char *path, size_t *out_len) {
    *out_len = 0;
    FILE *f = fopen(path, "rb");
    if (!f) return NULL;
    if (fseek(f, 0, SEEK_END) != 0) {
        fclose(f);
        return NULL;
    }
    long sz = ftell(f);
    if (sz <= 0) {
        fclose(f);
        return NULL;
    }
    if (fseek(f, 0, SEEK_SET) != 0) {
        fclose(f);
        return NULL;
    }
    uint8_t *buf = (uint8_t *)malloc((size_t)sz);
    if (!buf) {
        fclose(f);
        return NULL;
    }
    size_t read_n = fread(buf, 1, (size_t)sz, f);
    fclose(f);
    if (read_n != (size_t)sz) {
        free(buf);
        return NULL;
    }
    *out_len = read_n;
    return buf;
}

static void throw_runtime(JNIEnv *env, const char *msg) {
    jclass cls = (*env)->FindClass(env, "java/lang/IllegalStateException");
    if (cls) {
        (*env)->ThrowNew(env, cls, msg ? msg : "TinyASR native error");
    }
}

static int ensure_buf_cap(char **buf, size_t *cap, size_t needed) {
    if (needed <= *cap) return 1;
    size_t new_cap = *cap == 0 ? 4096 : *cap;
    while (new_cap < needed) {
        new_cap *= 2;
    }
    char *next = (char *)realloc(*buf, new_cap);
    if (!next) return 0;
    *buf = next;
    *cap = new_cap;
    return 1;
}

JNIEXPORT jint JNICALL
Java_com_mindcore_oss_ai_local_TinyAsrNative_nativeVersion(JNIEnv *env, jclass clazz) {
    (void)env;
    (void)clazz;
    return (jint)tinyasr_version();
}

JNIEXPORT jlong JNICALL
Java_com_mindcore_oss_ai_local_TinyAsrNative_nativeLoadModel(
        JNIEnv *env,
        jclass clazz,
        jstring asr_path_j,
        jstring vad_path_j,
        jstring para_path_j,
        jint requested_threads
) {
    (void)clazz;
    if (!asr_path_j || !vad_path_j) {
        throw_runtime(env, "ASR or VAD model path is null");
        return 0L;
    }
    const char *asr_path = (*env)->GetStringUTFChars(env, asr_path_j, NULL);
    const char *vad_path = (*env)->GetStringUTFChars(env, vad_path_j, NULL);
    const char *para_path = para_path_j ? (*env)->GetStringUTFChars(env, para_path_j, NULL) : NULL;

    char err[512];
    err[0] = '\0';
    tinyasr_models *m = tinyasr_load_file(asr_path, vad_path, err, sizeof(err));
    if (!m) {
        LOGE("tinyasr_load_file failed: %s", err);
        (*env)->ReleaseStringUTFChars(env, asr_path_j, asr_path);
        (*env)->ReleaseStringUTFChars(env, vad_path_j, vad_path);
        if (para_path) (*env)->ReleaseStringUTFChars(env, para_path_j, para_path);
        throw_runtime(env, err[0] ? err : "Failed to load TinyASR model");
        return 0L;
    }

    if (para_path && para_path[0] != '\0') {
        char para_err[256];
        para_err[0] = '\0';
        if (tinyasr_set_para_file(m, para_path, para_err, sizeof(para_err)) != 1) {
            LOGE("tinyasr_set_para_file failed (continuing without paragraphs): %s", para_err);
        }
    }

    int threads = (int)requested_threads;
    if (threads <= 0) {
        int big = pin_to_big_cores();
        threads = (big > 0) ? big : 2;
        if (threads > 4) threads = 4;
    }
    tinyasr_set_threads(m, (uint32_t)threads);
    LOGI("Loaded TinyASR model=%s langs=%u threads=%d", asr_path, tinyasr_lang_count(m), threads);

    (*env)->ReleaseStringUTFChars(env, asr_path_j, asr_path);
    (*env)->ReleaseStringUTFChars(env, vad_path_j, vad_path);
    if (para_path) (*env)->ReleaseStringUTFChars(env, para_path_j, para_path);
    return (jlong)(intptr_t)m;
}

JNIEXPORT void JNICALL
Java_com_mindcore_oss_ai_local_TinyAsrNative_nativeFreeModel(
        JNIEnv *env,
        jclass clazz,
        jlong handle
) {
    (void)env;
    (void)clazz;
    if (handle != 0L) {
        tinyasr_free((tinyasr_models *)(intptr_t)handle);
    }
}

JNIEXPORT jobjectArray JNICALL
Java_com_mindcore_oss_ai_local_TinyAsrNative_nativeGetLanguages(
        JNIEnv *env,
        jclass clazz,
        jlong handle
) {
    (void)clazz;
    tinyasr_models *m = (tinyasr_models *)(intptr_t)handle;
    jclass str_cls = (*env)->FindClass(env, "java/lang/String");
    if (!m) {
        return (*env)->NewObjectArray(env, 0, str_cls, NULL);
    }
    uint32_t count = tinyasr_lang_count(m);
    jobjectArray arr = (*env)->NewObjectArray(env, (jsize)count, str_cls, NULL);
    for (uint32_t i = 0; i < count; i++) {
        const char *code = tinyasr_lang(m, i);
        jstring s = (*env)->NewStringUTF(env, code ? code : "");
        (*env)->SetObjectArrayElement(env, arr, (jsize)i, s);
        (*env)->DeleteLocalRef(env, s);
    }
    return arr;
}

JNIEXPORT jstring JNICALL
Java_com_mindcore_oss_ai_local_TinyAsrNative_nativeTranscribePcm(
        JNIEnv *env,
        jclass clazz,
        jlong handle,
        jfloatArray pcm_j,
        jstring lang_j,
        jint beam
) {
    (void)clazz;
    tinyasr_models *m = (tinyasr_models *)(intptr_t)handle;
    if (!m) {
        throw_runtime(env, "TinyASR model handle is null");
        return NULL;
    }
    if (!pcm_j || !lang_j) {
        throw_runtime(env, "Audio PCM or language code is null");
        return NULL;
    }

    const char *lang = (*env)->GetStringUTFChars(env, lang_j, NULL);
    char err[512];
    err[0] = '\0';
    tinyasr_file *f = tinyasr_file_new(m, lang, (uint32_t)(beam >= 0 ? beam : 0), err, sizeof(err));
    (*env)->ReleaseStringUTFChars(env, lang_j, lang);
    if (!f) {
        LOGE("tinyasr_file_new failed: %s", err);
        throw_runtime(env, err[0] ? err : "Failed to initialize TinyASR file recognizer");
        return NULL;
    }

    pin_to_big_cores();

    jsize total_len = (*env)->GetArrayLength(env, pcm_j);
    jfloat *pcm = (*env)->GetFloatArrayElements(env, pcm_j, NULL);
    if (!pcm) {
        tinyasr_file_free(f);
        throw_runtime(env, "Failed to access PCM float array");
        return NULL;
    }

    char *json_out = NULL;
    size_t json_len = 0;
    size_t json_cap = 0;
    if (!ensure_buf_cap(&json_out, &json_cap, 4096)) {
        (*env)->ReleaseFloatArrayElements(env, pcm_j, pcm, JNI_ABORT);
        tinyasr_file_free(f);
        throw_runtime(env, "Out of memory allocating transcript buffer");
        return NULL;
    }
    json_out[json_len++] = '[';
    int first_piece = 1;

    const jsize chunk_size = 16000 * 10; // 10 s chunks
    for (jsize off = 0; off < total_len; off += chunk_size) {
        jsize n = total_len - off;
        if (n > chunk_size) n = chunk_size;
        tinyasr_file_push(f, pcm + off, (size_t)n);
        const char *piece;
        while ((piece = tinyasr_file_next(f)) != NULL) {
            size_t plen = strlen(piece);
            if (plen == 0) continue;
            if (!ensure_buf_cap(&json_out, &json_cap, json_len + plen + 4)) {
                free(json_out);
                (*env)->ReleaseFloatArrayElements(env, pcm_j, pcm, JNI_ABORT);
                tinyasr_file_free(f);
                throw_runtime(env, "Out of memory growing transcript buffer");
                return NULL;
            }
            if (!first_piece) {
                json_out[json_len++] = ',';
            }
            first_piece = 0;
            memcpy(json_out + json_len, piece, plen);
            json_len += plen;
        }
    }

    tinyasr_file_finish(f);
    const char *piece;
    while ((piece = tinyasr_file_next(f)) != NULL) {
        size_t plen = strlen(piece);
        if (plen == 0) continue;
        if (!ensure_buf_cap(&json_out, &json_cap, json_len + plen + 4)) {
            free(json_out);
            (*env)->ReleaseFloatArrayElements(env, pcm_j, pcm, JNI_ABORT);
            tinyasr_file_free(f);
            throw_runtime(env, "Out of memory growing transcript buffer");
            return NULL;
        }
        if (!first_piece) {
            json_out[json_len++] = ',';
        }
        first_piece = 0;
        memcpy(json_out + json_len, piece, plen);
        json_len += plen;
    }

    if (!ensure_buf_cap(&json_out, &json_cap, json_len + 2)) {
        free(json_out);
        (*env)->ReleaseFloatArrayElements(env, pcm_j, pcm, JNI_ABORT);
        tinyasr_file_free(f);
        throw_runtime(env, "Out of memory finalizing transcript buffer");
        return NULL;
    }
    json_out[json_len++] = ']';
    json_out[json_len] = '\0';

    (*env)->ReleaseFloatArrayElements(env, pcm_j, pcm, JNI_ABORT);
    tinyasr_file_free(f);

    jstring result = (*env)->NewStringUTF(env, json_out);
    free(json_out);
    return result;
}

JNIEXPORT jlong JNICALL
Java_com_mindcore_oss_ai_local_TinyAsrNative_nativeLoadLid(
        JNIEnv *env,
        jclass clazz,
        jstring lid_path_j,
        jstring vad_path_j
) {
    (void)clazz;
    if (!lid_path_j) return 0L;
    const char *lid_path = (*env)->GetStringUTFChars(env, lid_path_j, NULL);
    size_t lid_len = 0;
    uint8_t *lid_buf = read_entire_file(lid_path, &lid_len);
    (*env)->ReleaseStringUTFChars(env, lid_path_j, lid_path);
    if (!lid_buf) return 0L;

    TinylidModel *lid = tinylid_load(lid_buf, lid_len);
    free(lid_buf);
    if (!lid) return 0L;

    if (vad_path_j) {
        const char *vad_path = (*env)->GetStringUTFChars(env, vad_path_j, NULL);
        size_t vad_len = 0;
        uint8_t *vad_buf = read_entire_file(vad_path, &vad_len);
        (*env)->ReleaseStringUTFChars(env, vad_path_j, vad_path);
        if (vad_buf) {
            tinylid_set_vad(lid, vad_buf, vad_len);
            free(vad_buf);
        }
    }
    int big = pin_to_big_cores();
    int threads = (big > 0) ? big : 2;
    if (threads > 4) threads = 4;
    tinylid_set_threads(lid, (uint32_t)threads);
    return (jlong)(intptr_t)lid;
}

JNIEXPORT void JNICALL
Java_com_mindcore_oss_ai_local_TinyAsrNative_nativeFreeLid(
        JNIEnv *env,
        jclass clazz,
        jlong handle
) {
    (void)env;
    (void)clazz;
    if (handle != 0L) {
        tinylid_free((TinylidModel *)(intptr_t)handle);
    }
}

JNIEXPORT jstring JNICALL
Java_com_mindcore_oss_ai_local_TinyAsrNative_nativeDetectLanguage(
        JNIEnv *env,
        jclass clazz,
        jlong lid_handle,
        jfloatArray pcm_j,
        jstring candidates_j
) {
    (void)clazz;
    TinylidModel *lid = (TinylidModel *)(intptr_t)lid_handle;
    if (!lid || !pcm_j) return NULL;
    jsize len = (*env)->GetArrayLength(env, pcm_j);
    jfloat *pcm = (*env)->GetFloatArrayElements(env, pcm_j, NULL);
    if (!pcm) return NULL;
    const char *candidates = candidates_j ? (*env)->GetStringUTFChars(env, candidates_j, NULL) : NULL;

    pin_to_big_cores();
    char lang_out[64];
    lang_out[0] = '\0';
    float prob = 0.0f;
    int32_t ok = tinylid_detect(lid, pcm, (size_t)len, candidates, lang_out, sizeof(lang_out), &prob);

    if (candidates) (*env)->ReleaseStringUTFChars(env, candidates_j, candidates);
    (*env)->ReleaseFloatArrayElements(env, pcm_j, pcm, JNI_ABORT);

    if (ok == 1 && lang_out[0] != '\0') {
        LOGI("tinylid detected=%s (p=%.3f)", lang_out, prob);
        return (*env)->NewStringUTF(env, lang_out);
    }
    return NULL;
}
