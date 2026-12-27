#pragma once
#include <cstddef>
namespace aim {
struct Vec3 {float x,y,z;};
struct Camera {
  Vec3 position,forward,right,up;
};
struct Actor {
  int id,team;
  bool alive,visible;
  Vec3 position,head;
};
struct Settings {
  bool enabled=false,head=true;
  int fov=65,smooth=60;
  bool visibleOnly=true;
  float maxStep=3.0f;
};
struct Result {
  bool valid=false;
  int id=-1;
  float yaw=0,pitch=0,angle=0;
};
Result select(const Settings&,const Camera&,int localTeam,const Actor*,size_t count);
}