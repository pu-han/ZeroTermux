package com.termux.zerocore.utils;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.example.xh_lib.utils.UUtils;
import com.termux.zerocore.clipboard.ClipboardCapture;

// 旧调用方继续用这个入口
public class ClipBoardUtil {
    private static ClipboardCapture capture;

    // 只建一个监听对象
    public void registerClipEvents() {
        // ClipboardCapture requires the main thread; callers may be on IO threads.
        if (Looper.myLooper() != Looper.getMainLooper()) {
            new Handler(Looper.getMainLooper()).post(this::registerClipEvents);
            return;
        }
        Context context = UUtils.getContext();
        if (context == null) return;
        if (capture == null) {
            capture = new ClipboardCapture(context);
        }
        capture.register();
    }

    // 退出时记得取消监听
    public void onDestroy() {
        if (capture != null) {
            capture.unregister();
            capture = null;
        }
    }
}
