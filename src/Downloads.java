package io.github.nianxiaohh.hhx;

import android.content.Intent;
import android.net.Uri;
import android.util.Base64;
import android.webkit.WebMessage;
import android.webkit.WebMessagePort;
import android.webkit.WebView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class Downloads {
    static final int CREATE = 43;
    private final MainActivity activity;
    private final WebView web;
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private WebMessagePort port;
    private OutputStream stream;
    private int serial, remaining;
    private boolean picking;
    private String script;

    Downloads(MainActivity activity, WebView web) {
        this.activity = activity;
        this.web = web;
    }

    void attach() {
        if (port != null || !MainActivity.trusted(web.getUrl())) return;
        if (script == null) {
            try (InputStream file = activity.getAssets().open("save.js");
                 ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
                byte[] block = new byte[4096];
                int n;
                while ((n = file.read(block)) != -1) buffer.write(block, 0, n);
                script = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                activity.notifyUser("文件保存暂不可用");
                return;
            }
        }
        final int epoch = serial;
        web.evaluateJavascript(script, result -> {
            if (epoch != serial || !MainActivity.trusted(web.getUrl())) return;
            WebMessagePort[] ends = web.createWebMessageChannel();
            port = ends[0];
            port.setWebMessageCallback(new WebMessagePort.WebMessageCallback() {
                @Override public void onMessage(WebMessagePort from, WebMessage message) {
                    if (from == port && MainActivity.trusted(web.getUrl())) receive(message.getData());
                }
            });
            web.postWebMessage(new WebMessage("hhx-file-output-v1", new WebMessagePort[]{ends[1]}), Uri.parse(MainActivity.ORIGIN));
        });
    }

    private void send(String text) {
        if (port != null) port.postMessage(new WebMessage(text));
    }

    private void receive(String data) {
        if (data == null || data.length() > 65542 || "error".equals(data)) {
            finish(false);
            return;
        }
        if (data.startsWith("chunk:")) {
            append(data.substring(6));
            return;
        }
        if (picking || stream != null) return;
        try {
            JSONObject item = new JSONObject(data);
            String type = item.getString("type");
            String extension;
            switch (type) {
                case "image/png": extension = ".png"; break;
                case "image/jpeg": extension = ".jpg"; break;
                case "image/webp": extension = ".webp"; break;
                case "text/calendar": extension = ".ics"; break;
                case "application/json": extension = ".json"; break;
                default: throw new IOException();
            }
            int size = item.getInt("size");
            if (size <= 0 || size > 256 * 1024 * 1024) throw new IOException();
            String title = item.optString("name", "HHX").replaceAll("[^\\p{L}\\p{N} ._-]", "_");
            if (title.isEmpty() || title.length() > 70) title = "HHX";
            if (!title.endsWith(extension)) title += extension;
            Intent prompt = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(type).putExtra(Intent.EXTRA_TITLE, title);
            remaining = size;
            picking = true;
            activity.startActivityForResult(prompt, CREATE);
        } catch (Exception unavailable) {
            finish(false);
        }
    }

    void selected(Uri uri) {
        if (!picking) return;
        picking = false;
        if (uri == null || !"content".equals(uri.getScheme())) {
            remaining = 0;
            send("cancel");
            return;
        }
        final int epoch = serial;
        writer.execute(() -> {
            try {
                OutputStream out = activity.getContentResolver().openOutputStream(uri, "w");
                if (out == null) throw new IOException();
                activity.runOnUiThread(() -> {
                    if (epoch != serial) { close(out); return; }
                    stream = out;
                    send("read");
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> { if (epoch == serial) finish(false); });
            }
        });
    }

    private void append(String data) {
        final OutputStream out = stream;
        if (out == null) return;
        final int epoch = serial;
        final int expected = Math.min(49152, remaining);
        final boolean last = remaining == expected;
        writer.execute(() -> {
            try {
                byte[] chunk = Base64.decode(data, Base64.DEFAULT);
                if (chunk.length != expected || expected <= 0) throw new IOException();
                out.write(chunk);
                if (last) out.close();
                activity.runOnUiThread(() -> {
                    if (epoch != serial || stream != out) return;
                    remaining -= expected;
                    if (last) { stream = null; finish(true); }
                    else send("read");
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> { if (epoch == serial && stream == out) finish(false); });
            }
        });
    }

    private static void close(OutputStream out) {
        if (out != null) try { out.close(); } catch (IOException ignored) { }
    }

    private void finish(boolean ok) {
        OutputStream out = stream;
        stream = null;
        if (out != null) writer.execute(() -> close(out));
        picking = false;
        remaining = 0;
        send("finished");
        activity.notifyUser(ok ? "已保存" : "文件保存失败，请重试");
    }

    void reset() {
        ++serial;
        if (port != null) port.close();
        port = null;
        OutputStream out = stream;
        stream = null;
        if (out != null) writer.execute(() -> close(out));
        picking = false;
        remaining = 0;
    }

    void destroy() {
        reset();
        writer.shutdown();
    }
}
