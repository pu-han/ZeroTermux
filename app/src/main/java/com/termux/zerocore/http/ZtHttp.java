package com.termux.zerocore.http;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public final class ZtHttp {

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build();

    private ZtHttp() {
    }

    public interface StringResult {
        void onSuccess(String body);

        void onError(Throwable error);
    }

    public interface FileResult {
        void onSuccess(File file);

        void onError(Throwable error);
    }

    public static void getString(String url, Map<String, String> headers, StringResult result) {
        enqueue(request(url, headers), new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                result.onError(e);
            }

            @Override
            public void onResponse(Call call, Response response) {
                try (ResponseBody body = response.body()) {
                    if (!response.isSuccessful() || body == null) {
                        result.onError(new IOException("HTTP " + response.code()));
                        return;
                    }
                    result.onSuccess(body.string());
                } catch (IOException e) {
                    result.onError(e);
                }
            }
        });
    }

    public static void getFile(String url, Map<String, String> headers, File target, FileResult result) {
        enqueue(request(url, headers), new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                result.onError(e);
            }

            @Override
            public void onResponse(Call call, Response response) {
                try (ResponseBody body = response.body()) {
                    if (!response.isSuccessful() || body == null) {
                        result.onError(new IOException("HTTP " + response.code()));
                        return;
                    }
                    File parent = target.getParentFile();
                    if (parent != null && !parent.exists()) {
                        parent.mkdirs();
                    }
                    try (InputStream in = body.byteStream();
                         OutputStream out = new FileOutputStream(target)) {
                        byte[] buffer = new byte[8192];
                        int read;
                        while ((read = in.read(buffer)) != -1) {
                            out.write(buffer, 0, read);
                        }
                    }
                    result.onSuccess(target);
                } catch (IOException e) {
                    result.onError(e);
                }
            }
        });
    }

    private static Request request(String url, Map<String, String> headers) {
        Request.Builder builder = new Request.Builder().url(url);
        if (headers != null) {
            for (Map.Entry<String, String> header : headers.entrySet()) {
                builder.header(header.getKey(), header.getValue());
            }
        }
        return builder.build();
    }

    private static void enqueue(Request request, Callback callback) {
        CLIENT.newCall(request).enqueue(callback);
    }
}
