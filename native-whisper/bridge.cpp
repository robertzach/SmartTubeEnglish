#include <jni.h>
#include <whisper.h>
#include <vector>
#include <cmath>
#include <algorithm>
extern "C" JNIEXPORT jfloat JNICALL
Java_com_liskovsoft_smartyoutubetv2_common_utils_LocalWhisper_detectEnglish(JNIEnv* env, jclass, jstring path, jfloatArray samples) {
    if (!path || !samples) return 0;
    const auto n = env->GetArrayLength(samples);
    if (n < 128000 || n > 480000) return 0;
    std::vector<float> pcm(n);
    env->GetFloatArrayRegion(samples, 0, n, pcm.data());
    double energy = 0;
    for (auto v : pcm) energy += v*v;
    if (std::sqrt(energy/n) < 0.008) return 0;
    const char* model = env->GetStringUTFChars(path, nullptr);
    if (!model) return 0;
    auto params = whisper_context_default_params();
    params.use_gpu = false;
    auto* ctx = whisper_init_from_file_with_params(model, params);
    env->ReleaseStringUTFChars(path, model);
    if (!ctx) return 0;
    float result = 0;
    if (whisper_is_multilingual(ctx) && whisper_pcm_to_mel(ctx, pcm.data(), n, 2) == 0) {
        std::vector<float> probs(whisper_lang_max_id()+1);
        int lang = whisper_lang_auto_detect(ctx, 0, 2, probs.data());
        int en = whisper_lang_id("en");
        if (lang == en && en >= 0) result = probs[en];
    }
    whisper_free(ctx);
    return result;
}
