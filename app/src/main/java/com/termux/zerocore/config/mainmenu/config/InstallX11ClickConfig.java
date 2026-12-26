package com.termux.zerocore.config.mainmenu.config;

import static com.termux.zerocore.config.mainmenu.MainMenuConfig.CODE_X11_FEATURES;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.view.View;

import androidx.appcompat.app.AlertDialog;

import com.example.xh_lib.utils.UUtils;
import com.termux.zerocore.permissions.ZtPermissions;
import com.termux.R;
import com.termux.zerocore.dialog.LoadingDialog;
import com.termux.zerocore.x11.X11ReleaseInstaller;

import java.io.File;
import java.util.List;

public class InstallX11ClickConfig extends BaseMenuClickConfig {
    @Override
    public int getType() {
        return CODE_X11_FEATURES;
    }

    @Override
    public Drawable getIcon(Context context) {
        return context.getDrawable(R.drawable.ic_x11_icon);
    }

    @Override
    public String getString(Context context) {
        return context.getString(R.string.x11_install_apk);
    }

    @Override
    public void onClick(View view, Context context) {
        if (!(context instanceof Activity)) {
            UUtils.showMsg(context.getString(R.string.x11_need_foreground));
            return;
        }
        final Activity activity = (Activity) context;
        if (hasSignatureConflict(activity)) {
            new AlertDialog.Builder(activity)
                .setTitle(R.string.x11_signature_conflict_title)
                .setMessage(R.string.x11_signature_conflict_message)
                .setPositiveButton(R.string.x11_signature_conflict_uninstall, (dialog, which) -> {
                    try {
                        activity.startActivity(new Intent(Intent.ACTION_DELETE,
                            Uri.parse("package:com.termux.x11")));
                    } catch (Throwable ignored) {
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
            return;
        }
        final LoadingDialog loadingDialog = new LoadingDialog(activity);
        loadingDialog.show();

        X11ReleaseInstaller.downloadLatest(activity, new X11ReleaseInstaller.Callback() {
            @Override
            public void onReady(final File apk) {
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        X11ReleaseInstaller.provisionLoader(activity.getApplicationContext(),
                            new X11ReleaseInstaller.LoaderCallback() {
                                @Override
                                public void onDone() {
                                    dismissQuietly(loadingDialog);
                                    requestInstallPermission(activity, apk);
                                }

                                @Override
                                public void onFailed(final String reason) {
                                    dismissQuietly(loadingDialog);
                                    UUtils.showMsg(UUtils.getString(R.string.x11_so_install_error)
                                        + ": " + reason);
                                    requestInstallPermission(activity, apk);
                                }
                            });
                    }
                });
            }

            @Override
            public void onFailed(final String reason) {
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        dismissQuietly(loadingDialog);
                        UUtils.showMsg(context.getString(messageFor(reason), reason));
                    }
                });
            }
        });
    }

    private static void dismissQuietly(LoadingDialog dialog) {
        try {
            dialog.dismiss();
        } catch (Throwable ignored) {
        }
    }

    private static int messageFor(String reason) {
        String value = reason == null ? "" : reason;
        if (value.contains("loader")) {
            return R.string.x11_install_asset_missing;
        }
        if (value.contains("下载") || value.contains("network") || value.contains("HTTP")) {
            return R.string.x11_install_network;
        }
        return R.string.x11_install_failed;
    }

    private static boolean hasSignatureConflict(Context context) {
        try {
            PackageManager manager = context.getPackageManager();
            PackageInfo ours = manager.getPackageInfo(context.getPackageName(), PackageManager.GET_SIGNATURES);
            PackageInfo other = manager.getPackageInfo("com.termux.x11", PackageManager.GET_SIGNATURES);
            if (ours == null || other == null || ours.signatures == null || other.signatures == null) {
                return false;
            }
            return !java.util.Arrays.equals(ours.signatures[0].toByteArray(), other.signatures[0].toByteArray());
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void requestInstallPermission(final Activity activity, final File apk) {
        ZtPermissions.with(activity)
            .permission(ZtPermissions.REQUEST_INSTALL_PACKAGES)
            .request(new ZtPermissions.Callback() {
                @Override
                public void onGranted(List<String> permissions, boolean all) {
                    if (all) {
                        UUtils.installApk(activity, apk.getAbsolutePath());
                    } else {
                        UUtils.showMsg(activity.getString(R.string.install_unknown_sources_denied));
                    }
                }

                @Override
                public void onDenied(List<String> permissions, boolean never) {
                    if (never) {
                        ZtPermissions.startPermissionActivity(activity, permissions);
                    } else {
                        UUtils.showMsg(activity.getString(R.string.install_unknown_sources_denied));
                    }
                }
            });
    }
}
