package com.termux.zerocore.x11;

import android.content.Context;
import android.system.Os;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.lzy.okgo.OkGo;
import com.lzy.okgo.callback.FileCallback;
import com.lzy.okgo.callback.StringCallback;
import com.lzy.okgo.model.Response;
import com.termux.BuildConfig;
import com.termux.shared.termux.TermuxConstants;
import com.termux.zerocore.http.HTTPIP;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

public final class X11ReleaseInstaller {

    private static final String USER_AGENT = "ZeroTermux/" + BuildConfig.VERSION_NAME;
    private static final String LOADER_NAME = "termux-x11";

    private X11ReleaseInstaller() {
    }

    public interface Callback {
        void onReady(File apk);

        void onFailed(String reason);
    }

    public interface LoaderCallback {
        void onDone();

        void onFailed(String reason);
    }

    private interface AssetsCallback {
        void onAssets(String apkUrl, String loaderUrl);

        void onFailed(String reason);
    }

    public static void downloadLatest(final Context context, final Callback callback) {
        fetchAssets(new AssetsCallback() {
            @Override
            public void onAssets(String apkUrl, final String loaderUrl) {
                if (apkUrl == null) {
                    callback.onFailed("发布版本里没有 APK");
                    return;
                }
                OkGo.<File>get(apkUrl)
                    .headers("User-Agent", USER_AGENT)
                    .execute(new FileCallback(cacheDir(context).getAbsolutePath(), "termux-x11.apk") {
                        @Override
                        public void onSuccess(Response<File> response) {
                            final File apk = response.body();
                            if (apk == null || !apk.exists() || apk.length() == 0) {
                                callback.onFailed("下载的安装包为空");
                                return;
                            }
                            if (loaderUrl == null) {
                                callback.onReady(apk);
                                return;
                            }
                            fetchLoader(context, loaderUrl, new LoaderCallback() {
                                @Override
                                public void onDone() {
                                    callback.onReady(apk);
                                }

                                @Override
                                public void onFailed(String reason) {
                                    callback.onFailed(reason);
                                }
                            });
                        }

                        @Override
                        public void onError(Response<File> response) {
                            callback.onFailed(describe(response));
                        }
                    });
            }

            @Override
            public void onFailed(String reason) {
                callback.onFailed(reason);
            }
        });
    }

    public static void provisionLoader(final Context context, final LoaderCallback callback) {
        fetchAssets(new AssetsCallback() {
            @Override
            public void onAssets(String apkUrl, String loaderUrl) {
                if (loaderUrl == null) {
                    callback.onFailed("发布版本里没有 loader");
                    return;
                }
                fetchLoader(context, loaderUrl, callback);
            }

            @Override
            public void onFailed(String reason) {
                callback.onFailed(reason);
            }
        });
    }

    private static void fetchAssets(final AssetsCallback callback) {
        OkGo.<String>get(HTTPIP.X11_RELEASE_API)
            .headers("User-Agent", USER_AGENT)
            .headers("Accept", "application/vnd.github+json")
            .headers("X-GitHub-Api-Version", "2022-11-28")
            .execute(new StringCallback() {
                @Override
                public void onSuccess(Response<String> response) {
                    String apkUrl = null;
                    String loaderUrl = null;
                    try {
                        JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
                        JsonArray list = root.getAsJsonArray("assets");
                        for (JsonElement element : list) {
                            JsonObject asset = element.getAsJsonObject();
                            String name = asset.get("name").getAsString().toLowerCase(Locale.ROOT);
                            String url = asset.get("browser_download_url").getAsString();
                            if (name.endsWith(".apk") && (apkUrl == null || name.contains("shareduid"))) {
                                apkUrl = url;
                            } else if (name.contains("loader")) {
                                loaderUrl = url;
                            }
                        }
                    } catch (Throwable t) {
                        callback.onFailed("解析发布信息失败");
                        return;
                    }
                    callback.onAssets(apkUrl, loaderUrl);
                }

                @Override
                public void onError(Response<String> response) {
                    callback.onFailed(describe(response));
                }
            });
    }

    private static void fetchLoader(final Context context, String url, final LoaderCallback callback) {
        OkGo.<File>get(url)
            .headers("User-Agent", USER_AGENT)
            .execute(new FileCallback(cacheDir(context).getAbsolutePath(), LOADER_NAME) {
                @Override
                public void onSuccess(Response<File> response) {
                    if (installLoader(response.body())) {
                        callback.onDone();
                    } else {
                        callback.onFailed("写入 loader 失败");
                    }
                }

                @Override
                public void onError(Response<File> response) {
                    callback.onFailed(describe(response));
                }
            });
    }

    private static boolean installLoader(File downloaded) {
        if (downloaded == null || !downloaded.exists()) {
            return false;
        }
        File target = new File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, LOADER_NAME);
        try (InputStream in = new FileInputStream(downloaded);
             OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        } catch (Throwable t) {
            return false;
        }
        try {
            Os.chmod(target.getAbsolutePath(), 0755);
        } catch (Throwable ignored) {
        }
        return true;
    }

    private static File cacheDir(Context context) {
        File dir = new File(context.getCacheDir(), "x11");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private static String describe(Response<?> response) {
        Throwable t = response.getException();
        return "下载失败" + (t == null ? "" : ": " + t.getMessage());
    }
}
