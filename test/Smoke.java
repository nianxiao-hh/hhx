package io.github.nianxiaohh.hhx.test;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

// This test runs in the disposable emulator and never signs in to a family account.
public class Smoke extends Instrumentation {
    private Activity activity;
    private WebView page;
    private String step = "boot";
    private final Bundle checks = new Bundle();

    @Override public void onCreate(Bundle params) {
        super.onCreate(params);
        start();
    }

    private WebView findWebView(View view) {
        if (view instanceof WebView) return (WebView) view;
        if (view instanceof ViewGroup) {
            ViewGroup container = (ViewGroup) view;
            for (int i = 0; i < container.getChildCount(); i++) {
                WebView child = findWebView(container.getChildAt(i));
                if (child != null) return child;
            }
        }
        return null;
    }

    private String eval(String code) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> output = new AtomicReference<>();
        runOnMainSync(() -> page.evaluateJavascript(code, value -> {output.set(value); latch.countDown();}));
        if (!latch.await(8, TimeUnit.SECONDS)) throw new IllegalStateException();
        return output.get();
    }

    private void expect(String label, String code, int seconds) throws Exception {
        step = label;
        long deadline = SystemClock.elapsedRealtime() + seconds * 1000L;
        do {
            if ("true".equals(eval("Boolean(" + code + ")"))) {
                checks.putString(label, "OK");
                return;
            }
            SystemClock.sleep(600);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new IllegalStateException();
    }

    @Override public void onStart() {
        super.onStart();
        try {
            final String pkg = getTargetContext().getPackageName();
            Intent open = new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(pkg, pkg + ".MainActivity"));
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity = startActivitySync(open);
            runOnMainSync(() -> page = findWebView(activity.getWindow().getDecorView()));
            if (page == null) throw new IllegalStateException();
            expect("login", "location.href==='https://nianxiao-hh.github.io/hhx/' && document.querySelector('#hxLogin')?.offsetWidth>0", 45);
            expect("accounts", "document.querySelector('#hxName')?.options.length>=2&&!document.querySelector('#hxSubmit').disabled", 28);
            expect("session", "document.querySelector('#hxPass')?.value===''", 3);
            eval("location.href='https://nianxiao-hh.github.io/hhx/?demo=1'");
            expect("demo", "location.search==='?demo=1' && document.documentElement.classList.contains('hx-ready')", 45);
            expect("tabs", "document.querySelectorAll('#vNav [data-v]').length===5 && window.__hhxDownloads===true", 12);
            eval("document.querySelector('#vMe').click()");
            expect("personal", "document.querySelector('#vDialog[open] [data-v=about]')", 5);
            eval("document.querySelector('#vDialog [data-v=about]').click()");
            expect("updates", "document.querySelector('#hxBuildStatus')?.dataset.state==='current'", 20);
            runOnMainSync(() -> activity.onBackPressed());
            expect("back", "document.querySelector('#vDialog[open]')?.dataset.view==='me'", 8);
            checks.putString("result", "HHX_OK");
            finish(Activity.RESULT_OK, checks);
        } catch (Exception e) {
            checks.putString("failure", step + " / " + e.getClass().getSimpleName());
            if (page != null) try {
                checks.putString("state",eval("[location.protocol,document.readyState,navigator.onLine,!!document.getElementById('hxLogin'),!!document.getElementById('vTop'),!!navigator.serviceWorker,document.getElementById('hxBuildStatus')?.dataset.state]"));
            } catch (Exception ignored) {}
            finish(Activity.RESULT_CANCELED, checks);
        }
    }
}
