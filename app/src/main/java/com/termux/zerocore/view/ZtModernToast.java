package com.termux.zerocore.view;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.termux.R;

public final class ZtModernToast {

    private static final long SHORT_MS = 1800L;
    private static final long LONG_MS = 3000L;

    private static View current;

    private ZtModernToast() {
    }

    public static void show(Activity activity, String text, boolean longDuration) {
        if (activity == null || activity.isFinishing() || text == null || text.isEmpty()) {
            return;
        }
        ViewGroup decor = activity.findViewById(android.R.id.content);
        if (decor == null) {
            return;
        }
        dismiss();

        int dp = (int) (activity.getResources().getDisplayMetrics().density + 0.5f);
        LinearLayout pill = buildPill(activity, text, dp);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.topMargin = ZtInsets.statusBarHeight(decor) + 12 * dp;

        pill.setAlpha(0f);
        pill.setTranslationY(-8 * dp);
        decor.addView(pill, lp);
        current = pill;

        pill.animate().alpha(1f).translationY(0f).setDuration(180L).start();
        pill.postDelayed(() -> hide(pill, dp), longDuration ? LONG_MS : SHORT_MS);
    }

    private static LinearLayout buildPill(Activity activity, String text, int dp) {
        LinearLayout pill = new LinearLayout(activity);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackgroundResource(R.drawable.zt_toast_bg);
        pill.setPadding(18 * dp, 10 * dp, 18 * dp, 10 * dp);
        pill.setElevation(8 * dp);

        ImageView icon = new ImageView(activity);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(22 * dp, 22 * dp);
        iconLp.setMarginEnd(10 * dp);
        icon.setLayoutParams(iconLp);
        Drawable appIcon = activity.getApplicationInfo().loadIcon(activity.getPackageManager());
        if (appIcon != null) {
            icon.setImageDrawable(appIcon);
        }
        pill.addView(icon);

        TextView label = new TextView(activity);
        label.setText(text);
        label.setTextColor(Color.parseColor("#1B1B1F"));
        label.setTextSize(14f);
        label.setMaxLines(4);
        pill.addView(label);
        return pill;
    }

    private static void hide(View pill, int dp) {
        if (pill.getParent() == null) {
            return;
        }
        pill.animate()
                .alpha(0f)
                .translationY(-6 * dp)
                .setDuration(160L)
                .withEndAction(() -> {
                    if (pill.getParent() instanceof ViewGroup) {
                        ((ViewGroup) pill.getParent()).removeView(pill);
                    }
                    if (current == pill) {
                        current = null;
                    }
                })
                .start();
    }

    private static void dismiss() {
        View old = current;
        current = null;
        if (old != null) {
            old.animate().cancel();
            if (old.getParent() instanceof ViewGroup) {
                ((ViewGroup) old.getParent()).removeView(old);
            }
        }
    }
}
