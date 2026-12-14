package app.bonewords;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Bonewords on its own: one full-screen WebView playing the game bundled in assets/index.html.
 * The build joins android/head.html (fonts inlined, COVER_EMBED=1 so the game lets Android resize
 * around the keyboard) with the site's index.html from line 20 down, so it always matches the site.
 */
public class MainActivity extends Activity {
    private WebView web;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(7, 6, 5));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true); // runs, unlocks, settings
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportZoom(false);
        // The game sizes its own text. Android's font-size setting would otherwise blow every label up and break the layout.
        s.setTextZoom(100);
        if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(false);
        else if (Build.VERSION.SDK_INT >= 29) s.setForceDark(WebSettings.FORCE_DARK_OFF);
        web.addJavascriptInterface(new Haptics(this), "BWNative");
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
            @Override
            public void onPageFinished(WebView v, String url) { v.requestFocus(); }
        });
        setContentView(web);
        String html;
        try (InputStream in = getAssets().open("index.html")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            html = out.toString(StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            html = "<body style='background:#070605;color:#cdc3a5'>Bonewords is missing from this build</body>";
        }
        // A made-up https origin so saved progress has a stable home between updates.
        web.loadDataWithBaseURL("https://bonewords.app/", html, "text/html", "utf-8", null);
    }

    @Override
    protected void onPause() {
        // WebView.onPause doesn't stop Web Audio, so the game silences and pauses itself first.
        web.evaluateJavascript("window.bwSleep&&bwSleep(true)", null);
        web.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        web.evaluateJavascript("window.bwSleep&&bwSleep(false)", null);
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }

    /** The game's only native call: a short vibration pattern, "on,off,on,..." in milliseconds. */
    static class Haptics {
        private final Context ctx;
        Haptics(Context c) { ctx = c; }

        /** The phone's text-size setting, so the game can scale its whole interface to match. */
        @JavascriptInterface
        public String fontScale() { return String.valueOf(ctx.getResources().getConfiguration().fontScale); }

        @JavascriptInterface
        public void vibrate(String pattern) {
            String[] parts = pattern.split(",");
            long[] ms = new long[Math.min(parts.length, 12) + 1];
            int k = 1;
            for (int i = 0; i < parts.length && k < ms.length; i++) {
                try { ms[k++] = Math.max(0, Math.min(1000, Long.parseLong(parts[i].trim()))); } catch (Exception ignored) {}
            }
            if (k == 1) return;
            long[] wave = java.util.Arrays.copyOf(ms, k);
            Vibrator v;
            if (Build.VERSION.SDK_INT >= 31) {
                VibratorManager vm = ctx.getSystemService(VibratorManager.class);
                v = vm == null ? null : vm.getDefaultVibrator();
            } else {
                v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            }
            if (v == null || !v.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= 26) {
                if (wave.length == 2) v.vibrate(VibrationEffect.createOneShot(Math.max(1, wave[1]), VibrationEffect.DEFAULT_AMPLITUDE));
                else v.vibrate(VibrationEffect.createWaveform(wave, -1));
            } else {
                v.vibrate(wave, -1);
            }
        }
    }
}
