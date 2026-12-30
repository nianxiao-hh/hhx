package io.github.nianxiaohh.hhx;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

public final class MainActivity extends Activity {
    static final String ORIGIN = "https://nianxiao-hh.github.io";
    static final String START = ORIGIN + "/hhx/";
    private static final int LOCATION = 41, PHOTOS = 42;
    private static final int PAPER = 0xfffff9f2;
    private FrameLayout frame;
    private WebView web;
    private ProgressBar progress;
    private View offline;
    private String failedUrl;
    private String locationOrigin;
    private GeolocationPermissions.Callback locationRequest;
    private ValueCallback<Uri[]> picker;
    private Downloads downloads;
    private boolean showingPage;

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    static boolean trusted(String url) {
        if (url == null) return false;
        Uri u = Uri.parse(url);
        String path = u.getPath();
        if (!"https".equals(u.getScheme()) || !"nianxiao-hh.github.io".equals(u.getEncodedAuthority()) || path == null) return false;
        return "/hhx/".equals(path) || "/hhx/index.html".equals(path) || "/hhx".equals(path);
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        frame = new FrameLayout(this);
        frame.setBackgroundColor(PAPER);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            frame.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets pad = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime() | WindowInsets.Type.displayCutout());
                view.setPadding(pad.left, pad.top, pad.right, pad.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(frame);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::back);
        }
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        offline = errorView();
        try {
            web = new WebView(this);
            frame.addView(web, new FrameLayout.LayoutParams(-1, -1));
            configureWeb();
        } catch (RuntimeException missingWebView) {
            web = null;
        }
        frame.addView(progress, new FrameLayout.LayoutParams(-1, dp(3), Gravity.TOP));
        frame.addView(offline, new FrameLayout.LayoutParams(-1, -1));
        if (web == null) {
            fail(START);
        } else {
            offline.setVisibility(View.GONE);
            web.loadUrl(START);
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configureWeb() {
        web.setBackgroundColor(PAPER);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        WebSettings prefs = web.getSettings();
        prefs.setJavaScriptEnabled(true);
        prefs.setDomStorageEnabled(true);
        prefs.setGeolocationEnabled(true);
        prefs.setSupportMultipleWindows(false);
        prefs.setJavaScriptCanOpenWindowsAutomatically(false);
        prefs.setAllowFileAccess(false);
        prefs.setAllowContentAccess(false);
        prefs.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        prefs.setSafeBrowsingEnabled(true);
        prefs.setCacheMode(WebSettings.LOAD_DEFAULT);
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        // HHX uses its separate HTTPS session service for family login.
        cookies.setAcceptThirdPartyCookies(web, true);
        downloads = new Downloads(this, web);
        web.setWebViewClient(new PageClient());
        web.setWebChromeClient(new BrowserClient());
    }

    private final class PageClient extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest request) {
            if (!request.isForMainFrame() || trusted(request.getUrl().toString())) return false;
            if (request.hasGesture()) openExternal(request.getUrl());
            return true;
        }

        @Override public void onPageStarted(WebView w, String url, Bitmap icon) {
            if (!trusted(url)) {
                w.stopLoading();
                fail(START);
                return;
            }
            failedUrl = null;
            showingPage = false;
            downloads.reset();
            finishLocation(false);
            offline.setVisibility(View.GONE);
            progress.setVisibility(View.VISIBLE);
        }

        @Override public void onPageFinished(WebView w, String url) {
            progress.setVisibility(View.GONE);
            if (failedUrl != null || !trusted(url) || showingPage) return;
            showingPage = true;
            downloads.attach();
            CookieManager.getInstance().flush();
        }

        @Override public void onReceivedError(WebView w, WebResourceRequest r, WebResourceError error) {
            if (r.isForMainFrame()) fail(r.getUrl().toString());
        }

        @Override public void onReceivedHttpError(WebView w, WebResourceRequest r, WebResourceResponse error) {
            if (r.isForMainFrame() && error.getStatusCode() >= 400) fail(r.getUrl().toString());
        }

        @Override public boolean onRenderProcessGone(WebView w, RenderProcessGoneDetail detail) {
            if (downloads != null) downloads.reset();
            frame.removeView(w);
            w.destroy();
            web = null;
            fail(START);
            return true;
        }
    }

    private final class BrowserClient extends WebChromeClient {
        @Override public void onProgressChanged(WebView w, int pct) {
            progress.setProgress(pct);
            if (pct == 100) progress.setVisibility(View.GONE);
        }

        @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
            if (!ORIGIN.equals(origin) || web == null || !trusted(web.getUrl())) {
                cb.invoke(origin, false, false);
                return;
            }
            finishLocation(false);
            locationRequest = cb;
            locationOrigin = origin;
            if (canLocate()) finishLocation(true);
            else requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION}, LOCATION);
        }

        @Override public void onGeolocationPermissionsHidePrompt() {
            locationRequest = null;
        }

        @Override public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> cb, FileChooserParams params) {
            if (picker != null) picker.onReceiveValue(null);
            picker = null;
            if (!trusted(w.getUrl())) {
                cb.onReceiveValue(null);
                return true;
            }
            Intent open = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
            open.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
            picker = cb;
            try {
                startActivityForResult(open, PHOTOS);
            } catch (ActivityNotFoundException e) {
                picker = null;
                cb.onReceiveValue(null);
                notifyUser("手机上没有可用的图片选择器");
            }
            return true;
        }
    }

    private boolean canLocate() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
               checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void finishLocation(boolean ok) {
        GeolocationPermissions.Callback cb = locationRequest;
        locationRequest = null;
        if (cb != null) cb.invoke(locationOrigin, ok, false);
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        super.onRequestPermissionsResult(code, names, results);
        if (code == LOCATION) finishLocation(canLocate() && web != null && trusted(web.getUrl()));
    }

    private void addPhoto(ArrayList<Uri> items, Uri uri) {
        if (uri == null || !"content".equals(uri.getScheme()) || items.contains(uri)) return;
        try {
            String mime = getContentResolver().getType(uri);
            if (mime != null && mime.startsWith("image/")) items.add(uri);
        } catch (RuntimeException ignored) { }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == Downloads.CREATE) {
            if (downloads != null) downloads.selected(result == RESULT_OK && data != null ? data.getData() : null);
        } else if (code == PHOTOS && picker != null) {
            ArrayList<Uri> items = new ArrayList<>();
            if (result == RESULT_OK && data != null && web != null && trusted(web.getUrl())) {
                addPhoto(items, data.getData());
                if (data.getClipData() != null) {
                    int count = Math.min(20, data.getClipData().getItemCount());
                    for (int i = 0; i < count; ++i) addPhoto(items, data.getClipData().getItemAt(i).getUri());
                }
            }
            ValueCallback<Uri[]> cb = picker;
            picker = null;
            cb.onReceiveValue(items.isEmpty() ? null : items.toArray(new Uri[0]));
        }
    }

    void notifyUser(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void openExternal(Uri url) {
        String scheme = url.getScheme();
        if (!"https".equals(scheme) && !"androidamap".equals(scheme) && !"amapuri".equals(scheme) && !"geo".equals(scheme)) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException e) {
            notifyUser("手机上未安装对应应用");
        }
    }

    private View errorView() {
        LinearLayout box = new LinearLayout(this);
        box.setBackgroundColor(PAPER);
        box.setGravity(Gravity.CENTER);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView label = new TextView(this);
        label.setText("暂时无法打开 HHX");
        label.setTextSize(19);
        label.setTextColor(Color.rgb(57, 54, 50));
        box.addView(label);
        Button retry = new Button(this);
        retry.setText("重新加载");
        retry.setOnClickListener(v -> {
            if (web == null) recreate();
            else web.loadUrl(trusted(failedUrl) ? failedUrl : START);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(186), dp(54));
        lp.topMargin = dp(18);
        box.addView(retry, lp);
        Button browser = new Button(this);
        browser.setText("用浏览器打开");
        browser.setOnClickListener(v -> openExternal(Uri.parse(START)));
        box.addView(browser, new LinearLayout.LayoutParams(dp(186), dp(54)));
        return box;
    }

    private void fail(String url) {
        failedUrl = url;
        progress.setVisibility(View.GONE);
        offline.setVisibility(View.VISIBLE);
    }

    private void back() {
        if (web == null || failedUrl != null || !trusted(web.getUrl())) {
            moveTaskToBack(true);
            return;
        }
        web.evaluateJavascript("(function(){var d=document.querySelector('#hxGuideDialog[open]');"
          + "if(d){d.close();return true}if(history.state&&history.state.hhxGuard){history.back();return true}return false})()",
          result -> {
              if (web == null || isFinishing() || "true".equals(result)) return;
              if (web.canGoBack()) web.goBack(); else moveTaskToBack(true);
          });
    }

    @Override public void onBackPressed() {
        back();
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override protected void onPause() {
        if (web != null) {
            CookieManager.getInstance().flush();
            web.onPause();
        }
        super.onPause();
    }

    @Override protected void onDestroy() {
        finishLocation(false);
        if (picker != null) picker.onReceiveValue(null);
        if (downloads != null) downloads.destroy();
        if (web != null) {
            frame.removeView(web);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
