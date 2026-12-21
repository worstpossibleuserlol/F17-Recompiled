package org.adars.xeo.emulator;
import android.app.Activity;
import android.content.res.AssetManager;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.View;
import android.widget.Toast;

/** Xeo/Xenia JNI lifecycle bridge. Keep this package and native method names unchanged. */
public abstract class WindowedAppActivity extends Activity {
    public static final String EXTRA_CVARS = "org.adars.xeo.WindowedAppActivity.EXTRA_CVARS";
    private static final boolean NATIVE_LIBRARY_LOADED;
    static {
        boolean loaded;
        try {
            System.loadLibrary("xeo");
            loaded = true;
        } catch (LinkageError | SecurityException error) {
            loaded = false;
            android.util.Log.e("F17Runtime", "Unable to load native Xenia runtime", error);
        }
        NATIVE_LIBRARY_LOADED = loaded;
    }

    private native long nativeInitialize(String identifier, AssetManager assets, Bundle cvars);
    private native void nativeDestroy(long context);
    private native void nativeSurfaceLayoutChange(long context, int left, int top, int right, int bottom);
    private native boolean nativeSurfaceMotionEvent(long context, MotionEvent event);
    private native void nativeSurfaceChanged(long context, Surface surface);
    private native void nativePaint(long context, boolean forcePaint);

    private long appContext;
    private WindowSurfaceView surfaceView;
    private final SurfaceEventListener surfaceListener = new SurfaceEventListener();

    protected abstract String getWindowedAppIdentifier();
    protected final boolean isNativeInitialized() { return appContext != 0; }

    protected final void setWindowSurfaceView(WindowSurfaceView next) {
        if (surfaceView == next) return;
        if (surfaceView != null) {
            surfaceView.getHolder().removeCallback(surfaceListener);
            surfaceView.setOnTouchListener(null);
            surfaceView.setOnGenericMotionListener(null);
            surfaceView.removeOnLayoutChangeListener(surfaceListener);
            if (appContext != 0) nativeSurfaceChanged(appContext, null);
        }
        surfaceView = next;
        if (surfaceView == null) return;
        surfaceView.addOnLayoutChangeListener(surfaceListener);
        surfaceView.setOnTouchListener(surfaceListener);
        surfaceView.setOnGenericMotionListener(surfaceListener);
        surfaceView.getHolder().addCallback(surfaceListener);
        Surface s = surfaceView.getHolder().getSurface();
        if (appContext != 0 && s != null && s.isValid()) nativeSurfaceChanged(appContext, s);
    }

    public final void onWindowSurfaceDraw(boolean forcePaint) {
        if (appContext != 0) nativePaint(appContext, forcePaint);
    }
    protected final void postInvalidateWindowSurface() {
        if (surfaceView != null) surfaceView.postInvalidate();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (!NATIVE_LIBRARY_LOADED) {
            markSessionFailed();
            Toast.makeText(this, "Xbox 360 runtime is missing or could not be loaded. Check Diagnostics.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        try {
            appContext = nativeInitialize(getWindowedAppIdentifier(), getAssets(),
                    getIntent().getBundleExtra(EXTRA_CVARS));
        } catch (LinkageError | RuntimeException error) {
            android.util.Log.e("F17Runtime", "Native runtime initialization failed", error);
            appContext = 0;
        }
        if (appContext == 0) {
            markSessionFailed();
            Toast.makeText(this, "Xbox 360 runtime could not initialize. Check Diagnostics.",
                    Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void markSessionFailed() {
        getSharedPreferences("f17_settings", MODE_PRIVATE)
                .edit().putBoolean("last_session_started", false).apply();
    }

    @Override protected void onDestroy() {
        setWindowSurfaceView(null);
        if (appContext != 0) { nativeDestroy(appContext); appContext = 0; }
        super.onDestroy();
    }

    @SuppressWarnings("unused")
    public void handleFatalError(String message) {
        runOnUiThread(() -> {
            markSessionFailed();
            Toast.makeText(this, "Runtime error: " + message, Toast.LENGTH_LONG).show();
            finish();
        });
    }

    private final class SurfaceEventListener implements View.OnGenericMotionListener,
            View.OnLayoutChangeListener, View.OnTouchListener, SurfaceHolder.Callback2 {
        @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                int oldL, int oldT, int oldR, int oldB) {
            if (appContext != 0) nativeSurfaceLayoutChange(appContext, l, t, r, b);
        }
        @Override public boolean onGenericMotion(View v, MotionEvent e) {
            return appContext != 0 && nativeSurfaceMotionEvent(appContext, e);
        }
        @Override public boolean onTouch(View v, MotionEvent e) {
            return appContext != 0 && nativeSurfaceMotionEvent(appContext, e);
        }
        @Override public void surfaceCreated(SurfaceHolder h) {
            if (appContext != 0) nativeSurfaceChanged(appContext, h.getSurface());
        }
        @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int height) {
            if (appContext != 0) nativeSurfaceChanged(appContext, h.getSurface());
        }
        @Override public void surfaceDestroyed(SurfaceHolder h) {
            if (appContext != 0) nativeSurfaceChanged(appContext, null);
        }
        @Override public void surfaceRedrawNeeded(SurfaceHolder h) { onWindowSurfaceDraw(true); }
    }
}
