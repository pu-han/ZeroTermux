package com.termux.zerocore.view;

import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.LinearLayout;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public final class ZtInsets {

    private ZtInsets() {
    }


    public static Insets systemBars(WindowInsetsCompat insets) {
        return insets.getInsets(WindowInsetsCompat.Type.systemBars()
                | WindowInsetsCompat.Type.displayCutout());
    }

    public static void applyTopBottomMargins(View view, int top, int bottom) {
        if (view == null) {
            return;
        }
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (!(lp instanceof LinearLayout.LayoutParams)) {
            return;
        }
        LinearLayout.LayoutParams margins = (LinearLayout.LayoutParams) lp;
        if (margins.topMargin == top && margins.bottomMargin == bottom) {
            return;
        }
        margins.topMargin = top;
        margins.bottomMargin = bottom;
        view.setLayoutParams(margins);
    }

    public static void applySystemBarPadding(View view) {
        if (view == null) {
            return;
        }
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            Insets bars = systemBars(insets);
            v.setPadding(v.getPaddingLeft(), bars.top, v.getPaddingRight(), bars.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(view);
    }

    public static int windowWidth(android.content.Context context) {
        if (context instanceof android.app.Activity) {
            android.view.WindowManager wm = ((android.app.Activity) context).getWindowManager();
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                return wm.getCurrentWindowMetrics().getBounds().width();
            }
            return wm.getDefaultDisplay().getWidth();
        }
        return context.getResources().getDisplayMetrics().widthPixels;
    }

    public static int statusBarHeight(View view) {
        WindowInsets insets = view.getRootWindowInsets();
        if (insets != null) {
            int top = WindowInsetsCompat.toWindowInsetsCompat(insets, view)
                    .getInsets(WindowInsetsCompat.Type.statusBars()).top;
            if (top > 0) {
                return top;
            }
        }
        Resources res = view.getResources();
        int id = res.getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? res.getDimensionPixelSize(id) : 0;
    }
}
