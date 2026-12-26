LOCAL_PATH:= $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE := libtermux-bootstrap
LOCAL_SRC_FILES := termux-bootstrap-zip.S termux-bootstrap.c
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := libzt-exec
LOCAL_SRC_FILES := zt-exec.c
LOCAL_CFLAGS := -std=c11 -Wall -Wextra -Os -fvisibility=hidden
LOCAL_LDFLAGS := -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384
LOCAL_LDLIBS := -ldl
include $(BUILD_SHARED_LIBRARY)
