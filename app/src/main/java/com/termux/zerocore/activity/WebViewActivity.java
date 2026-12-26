package com.termux.zerocore.activity;


import android.annotation.TargetApi;
import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;

import com.example.xh_lib.activity.BaseActivity;
import com.example.xh_lib.activity.BaseThemeActivity;
import com.example.xh_lib.statusBar.StatusBarCompat;
import com.example.xh_lib.utils.UUtils;
import com.termux.R;

import androidx.activity.OnBackPressedCallback;

import org.jetbrains.annotations.NotNull;


public class WebViewActivity extends BaseThemeActivity {

    private LinearLayout ll;
    private WebView webView;

    private ValueCallback mValueCallback;
    private ValueCallback mFilePathCallback;
    private final static int RESULT_CODE = 10000;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_web_view);
        StatusBarCompat.cancelLightStatusBar(this);
        String title_visible = getIntent().getStringExtra("title_visible");
        boolean hideTitleBar = title_visible != null;
        if (hideTitleBar) {
            // 隐藏整栏标题（含返回），增大 WebView 可视区域
            setGoneTitle();
        } else {
            setImgLiftAs();
            String title = getIntent().getStringExtra("title");
            if (title != null) {
                setBaseTitleString(title);
            }
            getRightTv().setVisibility(View.GONE);
            getBaseTitle().setVisibility(View.VISIBLE);
        }
        setting();

        UUtils.showLog("传入的连接:" + getIntent().getStringExtra("content"));
    }

    private void setting() {
        // Plain WebView replacing AgentWeb 4.0.2 (support-library era, required
        // Jetifier; its API referenced android.support.v4.app.Fragment).
        ll = findViewById(R.id.ll);
        webView = new WebView(this);
        ll.addView(webView, new LinearLayout.LayoutParams(-1, -1));
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        webView.setWebChromeClient(mWebChromeClient);
        webView.setWebViewClient(new WebViewClient());
        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            try {
                Uri uri = Uri.parse(url);
                if (!"http".equals(uri.getScheme()) && !"https".equals(uri.getScheme())) return;
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
            } catch (android.content.ActivityNotFoundException e) {
                UUtils.showLog("no app to handle download: " + url);
            }
        });
        webView.addJavascriptInterface(new AndroidInterface(), "android");
        String content = getIntent().getStringExtra("content");
        if (content != null) {
            webView.loadUrl(content);
        }

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (webView != null && webView.canGoBack()) {
                    webView.goBack();
                } else {
                    finish();
                }
            }
        });
    }

    @Override
    protected void onResume() {
        if (webView != null) {
            webView.onResume();
        }
        super.onResume();
    }

    @Override
    protected void onPause() {
        if (webView != null) {
            webView.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    public class AndroidInterface {

        @JavascriptInterface //一定要加
        public void finishFromJS() {
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    UUtils.showLog("执行销毁程序...");
                    finish();
                }
            });
        }

        @JavascriptInterface //一定要加
        public void closWordOrder() {
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    finish();
                }
            });
        }

        @JavascriptInterface //一定要加
        public void startWebUrl(String url) {
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;

                UUtils.showLog("传入连接:" + url);
                Uri uri = Uri.parse(url);
                if (!"http".equals(uri.getScheme()) && !"https".equals(uri.getScheme())) return;
                Intent intent = new Intent(Intent.ACTION_VIEW, uri);
                intent.addCategory(Intent.CATEGORY_BROWSABLE);
                try {
                    startActivity(intent);
                } catch (android.content.ActivityNotFoundException e) {
                    UUtils.showLog("未找到处理该链接的应用: " + url);
                    e.printStackTrace();
                }
            });
        }

       // window.android.startWebUrl("https://www.baidu.com");
    }
    @Override
    public void refreshUI(@NotNull TypedValue mBackground, @NotNull TypedValue mTextColor) {

    }


    private WebChromeClient mWebChromeClient = new WebChromeClient() {
        // 3.0以下版本
        public void openFileChooser(ValueCallback valueCallback) {
            cancelValueCallback();
            mValueCallback = valueCallback;
            openImageActivity();
        }
        //3.0以上版本
        public void openFileChooser(ValueCallback valueCallback, String acceptType) {
            cancelValueCallback();
            mValueCallback = valueCallback;
            openImageActivity();
        }
        //4.1以上版本
        public void openFileChooser(ValueCallback valueCallback, String acceptType,  String capture) {
            cancelValueCallback();
            mValueCallback = valueCallback;
            openImageActivity();
        }
        // 5.0以上版本  主要版本
        @Override
        public boolean onShowFileChooser(WebView webView, ValueCallback filePathCallback, FileChooserParams fileChooserParams) {
            if (mFilePathCallback != null) {
                mFilePathCallback.onReceiveValue(null);
                mFilePathCallback = null;
            }
            mFilePathCallback = filePathCallback;
            openImageActivity();
            return true;
        }

        private void cancelValueCallback() {
            if (mValueCallback != null) {
                mValueCallback.onReceiveValue(null);
                mValueCallback = null;
            }
        }
    };
    private void openImageActivity() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        try {
            startActivityForResult(Intent.createChooser(i, "Image Chooser"),RESULT_CODE);
        } catch (android.content.ActivityNotFoundException e) {
            UUtils.showMsg("未找到可选择图片的应用");
            if (mValueCallback != null) { mValueCallback.onReceiveValue(null); mValueCallback = null; }
            if (mFilePathCallback != null) { mFilePathCallback.onReceiveValue(null); mFilePathCallback = null; }
        }
    }

    //处理手机返回的图片
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == RESULT_CODE) {
            if (null == mValueCallback && null == mFilePathCallback) return;
            Uri result = data == null || resultCode != RESULT_OK ? null : data.getData();
            if (mFilePathCallback != null) {
                onActivityResultAboveL(requestCode, resultCode, data);
            } else if (mValueCallback != null) {
                mValueCallback.onReceiveValue(result);
                mValueCallback = null;
            }
        }
    }



    @TargetApi(Build.VERSION_CODES.LOLLIPOP)
    private void onActivityResultAboveL(int requestCode, int resultCode, Intent intent) {
        if (requestCode != RESULT_CODE || mFilePathCallback == null)
            return;
        Uri[] results = null;
        if (resultCode == Activity.RESULT_OK) {
            if (intent != null) {
                String dataString = intent.getDataString();
                ClipData clipData = intent.getClipData();
                if (clipData != null) {
                    results = new Uri[clipData.getItemCount()];
                    for (int i = 0; i < clipData.getItemCount(); i++) {
                        ClipData.Item item = clipData.getItemAt(i);
                        results[i] = item.getUri();
                    }
                }
                if (dataString != null)
                    results = new Uri[]{Uri.parse(dataString)};
            }
        }
        mFilePathCallback.onReceiveValue(results);
        mFilePathCallback = null;
    }
}
