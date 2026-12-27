#include "AimCore.h"
#include <jni.h>
#include <atomic>
#include <cinttypes>
#include <cstdio>
#include <mutex>
#include <string>
#include <algorithm>

namespace {
std::atomic<bool> enabled(false),head(true);
std::atomic<int> fov(65),smooth(60);
std::atomic<unsigned long long> rvas[5];
std::mutex versionMutex;
std::string version="sem perfil";

aim::Settings currentSettings(){
  aim::Settings s;
  s.enabled=enabled.load();s.head=head.load();
  s.fov=fov.load();s.smooth=smooth.load();
  return s;
}
std::string profileVersion(){
  std::lock_guard<std::mutex> lock(versionMutex);
  return version;
}
}

extern "C" JNIEXPORT void JNICALL Java_com_mira_maxpanel_NativeBridge_nativeUpdate(
    JNIEnv*,jclass,jboolean on,jint field,jint speed,jboolean top){
  enabled.store(on==JNI_TRUE);
  fov.store(std::clamp((int)field,10,180));
  smooth.store(std::clamp((int)speed,0,100));
  head.store(top==JNI_TRUE);
}

extern "C" JNIEXPORT void JNICALL Java_com_mira_maxpanel_NativeBridge_nativeSetProfile(
    JNIEnv* env,jclass,jstring name,jlongArray addresses){
  if(!name||!addresses||env->GetArrayLength(addresses)!=5)return;
  jlong values[5];env->GetLongArrayRegion(addresses,0,5,values);
  const char* utf=env->GetStringUTFChars(name,nullptr);
  if(!utf)return;
  {
    std::lock_guard<std::mutex> lock(versionMutex);
    version.assign(utf);
  }
  env->ReleaseStringUTFChars(name,utf);
  for(int i=0;i<5;i++)rvas[i].store((unsigned long long)values[i]);
}

extern "C" JNIEXPORT jstring JNICALL Java_com_mira_maxpanel_NativeBridge_nativeSnapshot(
    JNIEnv* env,jclass){
  int configured=0;
  for(auto& value:rvas)if(value.load())configured++;
  char s[512];
  auto v=profileVersion();
  std::snprintf(s,sizeof(s),
      "JNI ARM64 | Aim %s | FOV %d° | Suave %d%% | Head %s\n"
      "Perfil: %s | RVAs preenchidos: %d/5\n"
      "Jogo conectado: NÃO | Hooks instalados: 0",
      enabled.load()?"ON":"OFF",fov.load(),smooth.load(),
      head.load()?"SIM":"NÃO",v.c_str(),configured);
  return env->NewStringUTF(s);
}

extern "C" JNIEXPORT jstring JNICALL Java_com_mira_maxpanel_NativeBridge_nativeRunSelfTest(
    JNIEnv* env,jclass){
  aim::Camera camera{{0,0,0},{0,0,1},{1,0,0},{0,1,0}};
  aim::Actor actors[]={
    {1,1,true,true,{0,0,11},{0,1.7f,11}},
    {2,2,true,true,{.4f,0,13},{.4f,1.7f,13}},
    {3,2,true,false,{0,0,8},{0,1.8f,8}}
  };
  aim::Settings a=currentSettings();
  a.enabled=true;a.fov=90;
  const auto result=aim::select(a,camera,1,actors,3);
  char out[240];
  std::snprintf(out,sizeof(out),
      result.valid?"TESTE SINTÉTICO OK: alvo %d, yaw %.3f°, pitch %.3f°":
                   "TESTE SINTÉTICO: sem alvo",
      result.id,result.yaw,result.pitch);
  return env->NewStringUTF(out);
}