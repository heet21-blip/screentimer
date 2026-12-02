package com.hk.screentime;

import android.app.Activity;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One screen: the dashboard in assets/index.html, fed by UsageRepository. */
public class MainActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable periodic = new Runnable() {
        @Override public void run() { refresh(); main.postDelayed(this, 30_000); }
    };
    private WebView web;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        // Only the bundled page is ever loaded, and the app has no internet permission.
        web.addJavascriptInterface(new Bridge(), "Native");
        web.loadUrl("file:///android_asset/index.html");
        setContentView(web);
    }

    @Override protected void onResume() {
        super.onResume();
        if (hasAccess()) SyncJob.schedule(this);
        main.post(periodic);
    }

    @Override protected void onPause() {
        main.removeCallbacks(periodic);
        super.onPause();
    }

    @Override protected void onDestroy() {
        worker.shutdown();
        web.destroy();
        super.onDestroy();
    }

    private void refresh() {
        worker.execute(() -> {
            try { if (hasAccess()) UsageRepository.get(this).sync(); }
            catch (RuntimeException ex) { Log.e("ScreenTime", "sync failed", ex); }
            main.post(() -> {
                if (!isDestroyed()) web.evaluateJavascript("window.refresh && refresh()", null);
            });
        });
    }

    @SuppressWarnings("deprecation")
    private boolean hasAccess() {
        AppOpsManager ops = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    private class Bridge {
        @JavascriptInterface public boolean hasPermission() { return hasAccess(); }

        @JavascriptInterface public void openPermissionSettings() {
            main.post(() -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        }

        @JavascriptInterface public String getReport(String range, int offset) {
            try { return UsageRepository.get(MainActivity.this).report(range, offset); }
            catch (Exception ex) { Log.e("ScreenTime", "report failed", ex); return null; }
        }

        @JavascriptInterface public void setCategory(String pkg, String category) {
            UsageRepository.get(MainActivity.this).setCategory(pkg, category);
        }
    }
}
