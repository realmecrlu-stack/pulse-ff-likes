LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE := maxpanel
LOCAL_SRC_FILES := maxpanel.cpp
LOCAL_CPPFLAGS := -std=c++17 -O2
include $(BUILD_SHARED_LIBRARY)
