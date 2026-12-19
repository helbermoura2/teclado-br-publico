// SPDX-License-Identifier: GPL-3.0-only
// Minimal JNI bridge to whisper.cpp (MIT) for offline dictation.
#include <jni.h>
#include <string>
#include "whisper.h"

extern "C" JNIEXPORT jstring JNICALL
Java_helium314_keyboard_latin_ai_WhisperNative_transcribe(
        JNIEnv *env, jclass, jstring modelPath, jfloatArray pcm, jstring language, jint threads) {
    const char *path = env->GetStringUTFChars(modelPath, nullptr);
    const char *lang = env->GetStringUTFChars(language, nullptr);
    jsize n = env->GetArrayLength(pcm);
    jfloat *samples = env->GetFloatArrayElements(pcm, nullptr);
    std::string result;
    whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false;
    whisper_context *ctx = whisper_init_from_file_with_params(path, cparams);
    if (ctx != nullptr) {
        whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
        params.language = lang;
        params.n_threads = threads > 0 ? threads : 4;
        params.translate = false;
        params.no_context = true;
        params.single_segment = false;
        params.print_progress = false;
        params.print_realtime = false;
        params.print_timestamps = false;
        params.suppress_blank = true;
        if (whisper_full(ctx, params, samples, n) == 0) {
            int segments = whisper_full_n_segments(ctx);
            for (int i = 0; i < segments; i++) {
                const char *text = whisper_full_get_segment_text(ctx, i);
                if (text != nullptr) result += text;
            }
        }
        whisper_free(ctx);
    }
    env->ReleaseFloatArrayElements(pcm, samples, JNI_ABORT);
    env->ReleaseStringUTFChars(language, lang);
    env->ReleaseStringUTFChars(modelPath, path);
    if (result.empty()) return nullptr;
    return env->NewStringUTF(result.c_str());
}
