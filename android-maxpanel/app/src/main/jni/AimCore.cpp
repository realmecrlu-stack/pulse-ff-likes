#include "AimCore.h"
#include <algorithm>
#include <cmath>
#include <limits>

namespace aim {
static constexpr float RAD=57.2957795131f;
static Vec3 sub(Vec3 a,Vec3 b){return {a.x-b.x,a.y-b.y,a.z-b.z};}
static float dot(Vec3 a,Vec3 b){return a.x*b.x+a.y*b.y+a.z*b.z;}
static bool finite(Vec3 v){return std::isfinite(v.x)&&std::isfinite(v.y)&&std::isfinite(v.z);}

/**
 * BLOCO N1: Matemática real de seleção.
 * Entrada: snapshots já fornecidos por outro componente.
 * Saída: delta angular limitado e suavizado.
 * NÃO lê câmera/jogadores do Free Fire MAX por conta própria.
 */
Result select(const Settings& cfg,const Camera& cam,int ownTeam,
              const Actor* players,size_t count){
  Result selected;
  if(!cfg.enabled||!players||count==0||count>512||
     !finite(cam.position)||!finite(cam.forward)||
     !finite(cam.right)||!finite(cam.up))return selected;
  float nearest=std::numeric_limits<float>::infinity();
  for(size_t index=0;index<count;index++){
    const Actor& a=players[index];
    if(!a.alive||a.team==ownTeam||(cfg.visibleOnly&&!a.visible))continue;
    Vec3 target=cfg.head?a.head:a.position;
    if(!finite(target))continue;
    Vec3 ray=sub(target,cam.position);
    float z=dot(ray,cam.forward);
    if(z<=.01f)continue;
    float x=dot(ray,cam.right),y=dot(ray,cam.up);
    float angular=std::atan2(std::hypot(x,y),z)*RAD;
    if(angular>std::clamp(cfg.fov,1,179)*.5f||angular>=nearest)continue;
    float divider=1.f+std::clamp(cfg.smooth,0,100)*.11f;
    float limit=std::clamp(cfg.maxStep,.1f,20.f);
    selected.valid=true;selected.id=a.id;selected.angle=angular;
    selected.yaw=std::clamp(std::atan2(x,z)*RAD/divider,-limit,limit);
    selected.pitch=std::clamp(std::atan2(y,std::hypot(x,z))*RAD/divider,-limit,limit);
    nearest=angular;
  }
  return selected;
}
}