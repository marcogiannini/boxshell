LOCAL_PATH := $(call my-dir)

include $(CLEAR_VARS)
LOCAL_MODULE := pty
LOCAL_SRC_FILES := pty.c
LOCAL_CFLAGS := -std=c11 -Os -Wall -Wextra -Werror
# Pagine da 16 KB: le chiede il Play Store da Android 15.
LOCAL_LDFLAGS := -Wl,-z,max-page-size=16384
include $(BUILD_SHARED_LIBRARY)
