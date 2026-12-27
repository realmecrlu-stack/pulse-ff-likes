#include "../app/src/main/jni/AimCore.h"
#include <cassert>
#include <cmath>
#include <cstdio>
int main(){
 using namespace aim;
 Camera c={{0,0,0},{0,0,1},{1,0,0},{0,1,0}};
 Actor a[]={
 {1,1,true,true,{0,0,10},{0,1.8f,10}},
 {2,2,true,true,{.4f,0,10},{.4f,1.8f,10}},
 {3,2,true,false,{0,0,9},{0,1.8f,9}},
 {4,2,false,true,{0,0,7},{0,1.8f,7}}
 };
 Settings s;s.enabled=true;s.fov=70;s.smooth=50;
 auto o=select(s,c,1,a,4);
 assert(o.valid&&o.id==2&&o.yaw>0&&o.pitch>0);
 assert(o.yaw<=3&&o.pitch<=3);
 Settings off=s;off.enabled=false;assert(!select(off,c,1,a,4).valid);
 Settings narrow=s;narrow.fov=2;assert(!select(narrow,c,1,a,4).valid);
 Settings smooth=s;smooth.smooth=100;
 Settings fast=s;fast.smooth=0;
 assert(select(smooth,c,1,a,4).yaw<select(fast,c,1,a,4).yaw);
 assert(!select(s,c,2,a+1,3).valid);
 std::puts("PASS AIM: inimigos, FOV, alive, visible, smoothing, OFF");
}