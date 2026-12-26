package com.zp.z_file.util;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Environment;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

/**
 * Vendored replacement for the class of the same name inside z_file.aar
 * (the AAR copy is removed by tools/patch-zfile-aar.py; keep both in sync).
 *
 * <p>Root cause of the 0.120.2 "权限申请失败" toast: the original
 * {@code hasPermission()} returned true (= "something is missing") whenever
 * READ/WRITE_EXTERNAL_STORAGE was not granted. On Android 11+ with
 * targetSdk 37 those legacy permissions can never be granted (WRITE is
 * capped at maxSdk 29, READ at 32 in the manifest), so even with
 * MANAGE_EXTERNAL_STORAGE (all-files access) already enabled, the file
 * browser still requested the legacy pair, the system denied instantly and
 * the fragment toasted "权限申请失败".
 *
 * <p>Fixed semantics, same public API and same inverted meaning
 * (true = missing, false = OK) the fragment/activity callers rely on:
 * <ul>
 *   <li>Android 11+: storage capability is all-files access; missing iff
 *       {@link Environment#isExternalStorageManager()} is false. Legacy
 *       permission names in the request list are ignored, never requested.</li>
 *   <li>Android 10 and below: original per-permission check.</li>
 *   <li>{@code requestPermission} on Android 11+ is a no-op for legacy
 *       storage names; the callers' own isRorESM() branch already routes
 *       the user to the all-files settings page and re-checks on resume.</li>
 * </ul>
 */
public final class ZFilePermissionUtil {

    public static final ZFilePermissionUtil INSTANCE = new ZFilePermissionUtil();
    public static final String WRITE_EXTERNAL_STORAGE = "android.permission.WRITE_EXTERNAL_STORAGE";
    public static final String READ_EXTERNAL_STORAGE = "android.permission.READ_EXTERNAL_STORAGE";
    public static final int WRITE_EXTERNAL_CODE = 4097;

    private ZFilePermissionUtil() {
    }

    /** True when the all-files route applies and is already granted,
     *  or on Android 10- where the legacy runtime flow applies. */
    public boolean isRorESM() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.R
                || Environment.isExternalStorageManager();
    }

    /**
     * Inverted legacy semantics kept for binary compatibility:
     * returns true when a needed permission is MISSING.
     */
    public boolean hasPermission(Context context, String... permissions) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            boolean asksStorage = false;
            for (String permission : permissions) {
                if (READ_EXTERNAL_STORAGE.equals(permission)
                        || WRITE_EXTERNAL_STORAGE.equals(permission)
                        || "android.permission.MANAGE_EXTERNAL_STORAGE".equals(permission)) {
                    asksStorage = true;
                } else if (ContextCompat.checkSelfPermission(context, permission)
                        != PackageManager.PERMISSION_GRANTED) {
                    return true;
                }
            }
            return asksStorage && !Environment.isExternalStorageManager();
        }
        for (String permission : permissions) {
            if (ContextCompat.checkSelfPermission(context, permission)
                    != PackageManager.PERMISSION_GRANTED) {
                return true;
            }
        }
        return false;
    }

    public void requestPermission(Object fragmentOrActivity, int requestCode,
                                  String... requestPermission) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return;
        // On Android 11+ never request the legacy storage pair: the system
        // denies it instantly (the original "权限申请失败" toast). Callers
        // route to the all-files settings page via isRorESM() instead.
        java.util.List<String> requestable = new java.util.ArrayList<>();
        for (String permission : requestPermission) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    && (READ_EXTERNAL_STORAGE.equals(permission)
                    || WRITE_EXTERNAL_STORAGE.equals(permission)
                    || "android.permission.MANAGE_EXTERNAL_STORAGE".equals(permission))) {
                continue;
            }
            requestable.add(permission);
        }
        if (requestable.isEmpty()) return;
        String[] array = requestable.toArray(new String[0]);
        if (fragmentOrActivity instanceof Activity) {
            ActivityCompat.requestPermissions((Activity) fragmentOrActivity, array, requestCode);
        } else if (fragmentOrActivity instanceof Fragment) {
            ((Fragment) fragmentOrActivity).requestPermissions(array, requestCode);
        }
    }
}
