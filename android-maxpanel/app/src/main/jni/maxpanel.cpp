#include <jni.h>
#include <atomic>
#include <cstdio>
static std::atomic<bool> enabled(false);
static std::atomic<int> fov(70);
static std::atomic<int> smooth(55);
static std::atomic<bool> head(true);
extern "C" JNIEXPORT void JNICALL Java_com_mira_maxpanel_NativeBridge_nativeUpdate(
        JNIEnv*,jclass,jboolean a,jint f,jint s,jboolean h){
    enabled.store(a==JNI_TRUE);fov.store(f);smooth.store(s);head.store(h==JNI_TRUE);
}
extern "C" JNIEXPORT jstring JNICALL Java_com_mira_maxpanel_NativeBridge_nativeSnapshot(JNIEnv* env,jclass){
    char line[128];
    std::snprintf(line,sizeof(line),"JNI ARM64 %s | FOV %d | Smooth %d%% | Head %s",
        enabled.load()?"ON":"OFF",fov.load(),smooth.load(),head.load()?"ON":"OFF");
    return env->NewStringUTF(line);
}