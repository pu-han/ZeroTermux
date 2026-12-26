package com.termux.zerocore.permissions;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.hjq.permissions.XXPermissions;
import com.hjq.permissions.permission.PermissionLists;
import com.hjq.permissions.permission.base.IPermission;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Single permission facade for ZeroTermux (0.120.3 capability restoration).
 *
 * <p>Why this exists: the old facade mapped only 10 permission names, threw on
 * anything else, ignored the permission list in
 * {@link #startPermissionActivity(Context, List)} and fired one mixed
 * XXPermissions request even when the list combined runtime permissions with
 * special-access permissions (all-files, overlay, install-unknown-apps).
 * Mixed requests are exactly how "权限申请失败" style dead ends happen:
 * special access has no runtime dialog, it needs its own settings page and a
 * re-check on return.
 *
 * <p>Rules implemented here, for every caller:
 * <ul>
 *   <li>Legacy READ/WRITE_EXTERNAL_STORAGE are normalised to
 *       MANAGE_EXTERNAL_STORAGE on Android 11+ (targetSdk 37 grants nothing
 *       for the legacy names); granular media permissions stay available as
 *       their own catalog entries.</li>
 *   <li>Requests are split into sequential groups: one runtime-permission
 *       group, then each special-access permission on its own settings page,
 *       then background-only permissions (background location / body
 *       sensors) last, because Android requires foreground first.</li>
 *   <li>Already-granted groups are skipped; the callback fires exactly once
 *       with the aggregate result. Partial grants go to onDenied so callers
 *       never run their success path twice.</li>
 *   <li>Non-Activity contexts are unwrapped; if no Activity can be found the
 *       exact system settings page for the requested permissions is opened
 *       instead of failing silently. Users can also run zt-permissions in
 *       the terminal or use system app management.</li>
 *   <li>Unknown permission names never crash the caller: they are checked
 *       with checkSelfPermission and reported as denied with a concrete
 *       reason available via {@link #describeDenied(List)}.</li>
 * </ul>
 */
public final class ZtPermissions {

    private static final String TAG = "ZtPermissions";

    public static final String READ_EXTERNAL_STORAGE = "android.permission.READ_EXTERNAL_STORAGE";
    public static final String WRITE_EXTERNAL_STORAGE = "android.permission.WRITE_EXTERNAL_STORAGE";
    public static final String MANAGE_EXTERNAL_STORAGE = "android.permission.MANAGE_EXTERNAL_STORAGE";
    public static final String READ_MEDIA_IMAGES = "android.permission.READ_MEDIA_IMAGES";
    public static final String READ_MEDIA_VIDEO = "android.permission.READ_MEDIA_VIDEO";
    public static final String READ_MEDIA_AUDIO = "android.permission.READ_MEDIA_AUDIO";
    public static final String READ_MEDIA_VISUAL_USER_SELECTED = "android.permission.READ_MEDIA_VISUAL_USER_SELECTED";
    public static final String ACCESS_MEDIA_LOCATION = "android.permission.ACCESS_MEDIA_LOCATION";
    public static final String MANAGE_MEDIA = "android.permission.MANAGE_MEDIA";
    public static final String READ_SMS = "android.permission.READ_SMS";
    public static final String SEND_SMS = "android.permission.SEND_SMS";
    public static final String READ_CONTACTS = "android.permission.READ_CONTACTS";
    public static final String WRITE_CONTACTS = "android.permission.WRITE_CONTACTS";
    public static final String READ_CALENDAR = "android.permission.READ_CALENDAR";
    public static final String WRITE_CALENDAR = "android.permission.WRITE_CALENDAR";
    public static final String READ_CALL_LOG = "android.permission.READ_CALL_LOG";
    public static final String WRITE_CALL_LOG = "android.permission.WRITE_CALL_LOG";
    public static final String CALL_PHONE = "android.permission.CALL_PHONE";
    public static final String ANSWER_PHONE_CALLS = "android.permission.ANSWER_PHONE_CALLS";
    public static final String READ_PHONE_STATE = "android.permission.READ_PHONE_STATE";
    public static final String READ_PHONE_NUMBERS = "android.permission.READ_PHONE_NUMBERS";
    public static final String CAMERA = "android.permission.CAMERA";
    public static final String RECORD_AUDIO = "android.permission.RECORD_AUDIO";
    public static final String ACCESS_COARSE_LOCATION = "android.permission.ACCESS_COARSE_LOCATION";
    public static final String ACCESS_FINE_LOCATION = "android.permission.ACCESS_FINE_LOCATION";
    public static final String ACCESS_BACKGROUND_LOCATION = "android.permission.ACCESS_BACKGROUND_LOCATION";
    public static final String BLUETOOTH_CONNECT = "android.permission.BLUETOOTH_CONNECT";
    public static final String BLUETOOTH_SCAN = "android.permission.BLUETOOTH_SCAN";
    public static final String BLUETOOTH_ADVERTISE = "android.permission.BLUETOOTH_ADVERTISE";
    public static final String NEARBY_WIFI_DEVICES = "android.permission.NEARBY_WIFI_DEVICES";
    public static final String ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK";
    public static final String BODY_SENSORS = "android.permission.BODY_SENSORS";
    public static final String BODY_SENSORS_BACKGROUND = "android.permission.BODY_SENSORS_BACKGROUND";
    public static final String ACTIVITY_RECOGNITION = "android.permission.ACTIVITY_RECOGNITION";
    public static final String SYSTEM_ALERT_WINDOW = "android.permission.SYSTEM_ALERT_WINDOW";
    public static final String REQUEST_INSTALL_PACKAGES = "android.permission.REQUEST_INSTALL_PACKAGES";
    public static final String REQUEST_DELETE_PACKAGES = "android.permission.REQUEST_DELETE_PACKAGES";
    public static final String POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS";
    public static final String SCHEDULE_EXACT_ALARM = "android.permission.SCHEDULE_EXACT_ALARM";
    public static final String PACKAGE_USAGE_STATS = "android.permission.PACKAGE_USAGE_STATS";
    public static final String REQUEST_IGNORE_BATTERY_OPTIMIZATIONS = "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS";
    public static final String WRITE_SETTINGS = "android.permission.WRITE_SETTINGS";
    public static final String ACCESS_NOTIFICATION_POLICY = "android.permission.ACCESS_NOTIFICATION_POLICY";

    /** Permissions with no runtime dialog: each needs its own settings page. */
    private static final Set<String> SPECIAL = new HashSet<>(Arrays.asList(
            MANAGE_EXTERNAL_STORAGE, SYSTEM_ALERT_WINDOW, REQUEST_INSTALL_PACKAGES,
            SCHEDULE_EXACT_ALARM, PACKAGE_USAGE_STATS,
            REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, WRITE_SETTINGS,
            ACCESS_NOTIFICATION_POLICY, MANAGE_MEDIA));

    /** Must be requested alone, after the matching foreground permission. */
    private static final Set<String> BACKGROUND_ONLY = new HashSet<>(Arrays.asList(
            ACCESS_BACKGROUND_LOCATION, BODY_SENSORS_BACKGROUND));

    public interface Callback {
        default void onGranted(List<String> permissions, boolean allGranted) {}
        default void onDenied(List<String> permissions, boolean doNotAskAgain) {}
    }

    private ZtPermissions() {}

    // ------------------------------------------------------------------ model

    /** Normalises legacy names to their modern equivalent on this device. */
    public static String normalize(String permission) {
        if (permission == null) return null;
        if ((READ_EXTERNAL_STORAGE.equals(permission) || WRITE_EXTERNAL_STORAGE.equals(permission))
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return MANAGE_EXTERNAL_STORAGE;
        }
        return permission;
    }

    public static boolean isSpecial(String permission) {
        return SPECIAL.contains(normalize(permission));
    }

    public static boolean isBackgroundOnly(String permission) {
        return BACKGROUND_ONLY.contains(permission);
    }

    /**
     * Splits a request into sequential groups: [runtime...], [special] each,
     * [background] each. Pure function, unit-tested.
     */
    public static List<List<String>> groupForRequest(List<String> permissions) {
        List<String> runtime = new ArrayList<>();
        List<List<String>> specials = new ArrayList<>();
        List<List<String>> backgrounds = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String raw : permissions) {
            String permission = normalize(raw);
            if (permission == null || !seen.add(permission)) continue;
            if (BACKGROUND_ONLY.contains(permission)) {
                backgrounds.add(new ArrayList<>(Arrays.asList(permission)));
            } else if (SPECIAL.contains(permission)) {
                specials.add(new ArrayList<>(Arrays.asList(permission)));
            } else {
                runtime.add(permission);
            }
        }
        List<List<String>> groups = new ArrayList<>();
        if (!runtime.isEmpty()) groups.add(runtime);
        groups.addAll(specials);
        groups.addAll(backgrounds);
        return groups;
    }

    /** Human-readable, concrete denial reason (never a bare "申请失败"). */
    public static String describeDenied(List<String> denied) {
        if (denied == null || denied.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("以下权限未授予：");
        for (int i = 0; i < denied.size(); i++) {
            if (i > 0) sb.append("、");
            sb.append(ZtPermissionCatalog.titleOf(denied.get(i)));
            if (isSpecial(denied.get(i))) {
                sb.append("（特殊权限，需在系统设置页单独开启）");
            }
        }
        sb.append("。可在终端运行 zt-permissions，或到系统设置→应用→ZeroTermux→权限开启后重试。");
        return sb.toString();
    }

    // ---------------------------------------------------------------- mapping

    /** Returns null for names XXPermissions does not model; caller falls back. */
    static IPermission toIPermission(String permission) {
        switch (normalize(permission)) {
            case MANAGE_EXTERNAL_STORAGE: return PermissionLists.getManageExternalStoragePermission();
            case READ_EXTERNAL_STORAGE: return PermissionLists.getReadExternalStoragePermission();
            case WRITE_EXTERNAL_STORAGE: return PermissionLists.getWriteExternalStoragePermission();
            case READ_MEDIA_IMAGES: return PermissionLists.getReadMediaImagesPermission();
            case READ_MEDIA_VIDEO: return PermissionLists.getReadMediaVideoPermission();
            case READ_MEDIA_AUDIO: return PermissionLists.getReadMediaAudioPermission();
            case READ_MEDIA_VISUAL_USER_SELECTED: return PermissionLists.getReadMediaVisualUserSelectedPermission();
            case ACCESS_MEDIA_LOCATION: return PermissionLists.getAccessMediaLocationPermission();
            case MANAGE_MEDIA: return PermissionLists.getManageMediaPermission();
            case READ_SMS: return PermissionLists.getReadSmsPermission();
            case SEND_SMS: return PermissionLists.getSendSmsPermission();
            case READ_CONTACTS: return PermissionLists.getReadContactsPermission();
            case WRITE_CONTACTS: return PermissionLists.getWriteContactsPermission();
            case READ_CALENDAR: return PermissionLists.getReadCalendarPermission();
            case WRITE_CALENDAR: return PermissionLists.getWriteCalendarPermission();
            case READ_CALL_LOG: return PermissionLists.getReadCallLogPermission();
            case WRITE_CALL_LOG: return PermissionLists.getWriteCallLogPermission();
            case CALL_PHONE: return PermissionLists.getCallPhonePermission();
            case ANSWER_PHONE_CALLS: return PermissionLists.getAnswerPhoneCallsPermission();
            case READ_PHONE_STATE: return PermissionLists.getReadPhoneStatePermission();
            case READ_PHONE_NUMBERS: return PermissionLists.getReadPhoneNumbersPermission();
            case CAMERA: return PermissionLists.getCameraPermission();
            case RECORD_AUDIO: return PermissionLists.getRecordAudioPermission();
            case ACCESS_COARSE_LOCATION: return PermissionLists.getAccessCoarseLocationPermission();
            case ACCESS_FINE_LOCATION: return PermissionLists.getAccessFineLocationPermission();
            case ACCESS_BACKGROUND_LOCATION: return PermissionLists.getAccessBackgroundLocationPermission();
            case BLUETOOTH_CONNECT: return PermissionLists.getBluetoothConnectPermission();
            case BLUETOOTH_SCAN: return PermissionLists.getBluetoothScanPermission();
            case BLUETOOTH_ADVERTISE: return PermissionLists.getBluetoothAdvertisePermission();
            case NEARBY_WIFI_DEVICES: return PermissionLists.getNearbyWifiDevicesPermission();
            case ACCESS_LOCAL_NETWORK: return PermissionLists.getAccessLocalNetworkPermission();
            case BODY_SENSORS: return PermissionLists.getBodySensorsPermission();
            case BODY_SENSORS_BACKGROUND: return PermissionLists.getBodySensorsBackgroundPermission();
            case ACTIVITY_RECOGNITION: return PermissionLists.getActivityRecognitionPermission();
            case SYSTEM_ALERT_WINDOW: return PermissionLists.getSystemAlertWindowPermission();
            case REQUEST_INSTALL_PACKAGES: return PermissionLists.getRequestInstallPackagesPermission();
            case POST_NOTIFICATIONS: return PermissionLists.getPostNotificationsPermission();
            case SCHEDULE_EXACT_ALARM: return PermissionLists.getScheduleExactAlarmPermission();
            case PACKAGE_USAGE_STATS: return PermissionLists.getPackageUsageStatsPermission();
            case REQUEST_IGNORE_BATTERY_OPTIMIZATIONS: return PermissionLists.getRequestIgnoreBatteryOptimizationsPermission();
            case WRITE_SETTINGS: return PermissionLists.getWriteSettingsPermission();
            case ACCESS_NOTIFICATION_POLICY: return PermissionLists.getAccessNotificationPolicyPermission();
            default: return null;
        }
    }

    private static List<IPermission> toIPermissions(List<String> permissions) {
        Map<String, IPermission> dedup = new LinkedHashMap<>();
        for (String permission : permissions) {
            IPermission mapped = toIPermission(permission);
            if (mapped != null) dedup.put(mapped.getPermissionName(), mapped);
        }
        return new ArrayList<>(dedup.values());
    }

    private static List<String> toNames(List<IPermission> permissions) {
        List<String> names = new ArrayList<>();
        for (IPermission permission : permissions) names.add(permission.getPermissionName());
        return names;
    }

    // ---------------------------------------------------------------- queries

    public static Activity findActivity(Context context) {
        Context current = context;
        while (current instanceof ContextWrapper) {
            if (current instanceof Activity) return (Activity) current;
            current = ((ContextWrapper) current).getBaseContext();
        }
        return current instanceof Activity ? (Activity) current : null;
    }

    public static boolean isGranted(Context context, String permission) {
        String normalized = normalize(permission);
        if (MANAGE_EXTERNAL_STORAGE.equals(normalized)) {
            return Build.VERSION.SDK_INT < Build.VERSION_CODES.R
                    || Environment.isExternalStorageManager();
        }
        if (SYSTEM_ALERT_WINDOW.equals(normalized)) {
            return Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                    || Settings.canDrawOverlays(context);
        }
        if (REQUEST_INSTALL_PACKAGES.equals(normalized)) {
            return Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                    || context.getPackageManager().canRequestPackageInstalls();
        }
        IPermission mapped = toIPermission(normalized);
        if (mapped != null) {
            try {
                return XXPermissions.isGrantedPermission(context, mapped);
            } catch (Throwable t) {
                Log.w(TAG, "isGranted check failed for " + normalized, t);
            }
        }
        return ContextCompat.checkSelfPermission(context, normalized)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isGranted(Context context, List<String> permissions) {
        for (String permission : permissions) {
            if (!isGranted(context, permission)) return false;
        }
        return true;
    }

    public static List<String> deniedOf(Context context, List<String> permissions) {
        List<String> denied = new ArrayList<>();
        for (List<String> group : groupForRequest(permissions)) {
            for (String permission : group) {
                if (!isGranted(context, permission)) denied.add(permission);
            }
        }
        return denied;
    }

    // ------------------------------------------------------------- settings UI

    /** Opens the system permission settings page for this app. */
    public static void startPermissionActivity(Context context) {
        openAppPermissionSettings(context);
    }

    /**
     * Opens the exact settings page for the requested permissions (special
     * access pages included) instead of the generic app page.
     */
    public static void startPermissionActivity(Context context, List<String> permissions) {
        List<IPermission> mapped = toIPermissions(permissions);
        Activity activity = findActivity(context);
        try {
            if (!mapped.isEmpty() && activity != null) {
                XXPermissions.startPermissionActivity(activity, mapped);
                return;
            }
            if (!mapped.isEmpty()) {
                XXPermissions.startPermissionActivity(context, mapped);
                return;
            }
        } catch (Throwable t) {
            Log.w(TAG, "startPermissionActivity fell back to app settings", t);
        }
        openAppPermissionSettings(context);
    }

    public static void openAppPermissionSettings(Context context) {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + context.getPackageName()));
            if (findActivity(context) == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Throwable t) {
            Log.w(TAG, "openAppPermissionSettings failed", t);
        }
    }

    // ---------------------------------------------------------------- request

    public static Builder with(Context context) {
        return new Builder(context);
    }

    public static final class Builder {
        private final Context context;
        private final List<String> permissions = new ArrayList<>();

        private Builder(Context context) {
            this.context = context;
        }

        public Builder permission(String permission) {
            if (permission != null) permissions.add(permission);
            return this;
        }

        public Builder permissions(List<String> permissions) {
            if (permissions != null) this.permissions.addAll(permissions);
            return this;
        }

        public Builder permissions(String... permissions) {
            if (permissions != null) this.permissions.addAll(Arrays.asList(permissions));
            return this;
        }

        public void request(Callback callback) {
            final Callback cb = callback != null ? callback : new Callback() {};
            List<List<String>> groups = groupForRequest(permissions);
            List<String> all = new ArrayList<>();
            for (List<String> group : groups) all.addAll(group);
            if (all.isEmpty() || isGranted(context, all)) {
                cb.onGranted(all, true);
                return;
            }
            Activity activity = findActivity(context);
            if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
                startPermissionActivity(context, all);
                cb.onDenied(deniedOf(context, all), false);
                return;
            }
            requestGroup(activity, groups, 0, new ArrayList<>(), new ArrayList<>(),
                    new AtomicBoolean(false), cb);
        }

        private void requestGroup(Activity activity, List<List<String>> groups, int index,
                                  List<String> granted, List<String> denied,
                                  AtomicBoolean finished, Callback cb) {
            if (index >= groups.size()) {
                if (finished.compareAndSet(false, true)) {
                    if (denied.isEmpty()) {
                        cb.onGranted(granted, true);
                    } else {
                        boolean doNotAskAgain = false;
                        try {
                            List<IPermission> deniedMapped = toIPermissions(denied);
                            doNotAskAgain = !deniedMapped.isEmpty()
                                    && XXPermissions.isDoNotAskAgainPermissions(activity, deniedMapped);
                        } catch (Throwable ignored) {
                        }
                        cb.onDenied(denied, doNotAskAgain);
                    }
                }
                return;
            }
            List<String> group = groups.get(index);
            List<String> missing = new ArrayList<>();
            for (String permission : group) {
                if (isGranted(activity, permission)) granted.add(permission);
                else missing.add(permission);
            }
            if (missing.isEmpty()) {
                requestGroup(activity, groups, index + 1, granted, denied, finished, cb);
                return;
            }
            List<IPermission> mapped = toIPermissions(missing);
            if (mapped.isEmpty()) {
                // Unmodelled name: cannot be requested, report concretely.
                denied.addAll(missing);
                requestGroup(activity, groups, index + 1, granted, denied, finished, cb);
                return;
            }
            try {
                XXPermissions.with(activity)
                        .permissions(mapped)
                        .request((grantedList, deniedList) -> {
                            // Re-check reality instead of trusting the lists:
                            // special-access pages return through onResume and
                            // some ROMs report stale results.
                            for (String permission : missing) {
                                if (isGranted(activity, permission)) granted.add(permission);
                                else denied.add(permission);
                            }
                            requestGroup(activity, groups, index + 1, granted, denied, finished, cb);
                        });
            } catch (Throwable t) {
                Log.w(TAG, "permission request failed for " + missing, t);
                denied.addAll(missing);
                requestGroup(activity, groups, index + 1, granted, denied, finished, cb);
            }
        }
    }
}
