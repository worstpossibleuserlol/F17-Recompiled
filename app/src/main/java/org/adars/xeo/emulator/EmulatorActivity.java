package org.adars.xeo.emulator;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.Toast;
import com.f17recompiled.RuntimeBridge;

/** F17's in-process Xenia surface; JNI expects this exact class name. */
public final class EmulatorActivity extends WindowedAppActivity {
    public static final String EXTRA_TOUCH_CONTROLS = "f17.touch_controls";
    private native void nativeSetGamepadState(int buttons, int leftTrigger, int rightTrigger,
                                               int lx, int ly, int rx, int ry);
    private TouchControllerOverlay touchOverlay;
    @Override protected String getWindowedAppIdentifier() { return "xenia"; }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!isNativeInitialized()) return;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        WindowSurfaceView surface = new WindowSurfaceView(this);
        root.addView(surface, new FrameLayout.LayoutParams(-1, -1));
        touchOverlay = new TouchControllerOverlay(this);
        touchOverlay.setOnControllerInputListener((buttons, lt, rt, lx, ly, rx, ry) ->
                nativeSetGamepadState(buttons, lt, rt, lx, ly, rx, ry));
        touchOverlay.setControlsVisible(getIntent().getBooleanExtra(EXTRA_TOUCH_CONTROLS, true));
        root.addView(touchOverlay, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        setWindowSurfaceView(surface);
        enterFullscreen();
    }

    @Override protected void onPause() {
        if (touchOverlay != null) touchOverlay.releaseAllInputs();
        super.onPause();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) enterFullscreen();
    }
    private void enterFullscreen() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            //noinspection deprecation
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }
    @Override public void onBackPressed() {
        // A modal menu must never leave a held virtual button or analog axis active.
        if (touchOverlay != null) touchOverlay.releaseAllInputs();
        final boolean visible = touchOverlay != null && touchOverlay.areControlsVisible();
        final String[] actions = {
                "CUSTOMIZE CONTROLLER",
                visible ? "HIDE TOUCH CONTROLS" : "SHOW TOUCH CONTROLS",
                "RESET CONTROLLER LAYOUT",
                "EXIT GAME"
        };
        new AlertDialog.Builder(this)
                .setTitle("FIFA 17")
                .setItems(actions, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            if (touchOverlay != null) {
                                if (!touchOverlay.areControlsVisible()) {
                                    touchOverlay.setControlsVisible(true);
                                    getSharedPreferences("f17_settings", MODE_PRIVATE)
                                            .edit().putBoolean("touch", true).apply();
                                }
                                if (!touchOverlay.isEditMode()) {
                                    touchOverlay.toggleEditMode();
                                }
                                Toast.makeText(this,
                                        "Drag controls, then tap DONE to save.",
                                        Toast.LENGTH_SHORT).show();
                            }
                            break;
                        case 1:
                            if (touchOverlay != null) {
                                final boolean show = !touchOverlay.areControlsVisible();
                                touchOverlay.setControlsVisible(show);
                                getSharedPreferences("f17_settings", MODE_PRIVATE)
                                        .edit().putBoolean("touch", show).apply();
                            }
                            break;
                        case 2:
                            new AlertDialog.Builder(this)
                                    .setTitle("RESET CONTROLLER LAYOUT?")
                                    .setMessage("Move every Xbox 360 control back to its default position?")
                                    .setNegativeButton("CANCEL", null)
                                    .setPositiveButton("RESET", (d, w) -> {
                                        if (touchOverlay != null) touchOverlay.resetLayout();
                                        Toast.makeText(this, "Controller layout reset",
                                                Toast.LENGTH_SHORT).show();
                                    }).show();
                            break;
                        case 3:
                            new AlertDialog.Builder(this)
                                    .setTitle("EXIT FIFA 17?")
                                    .setMessage("Close this game session and return to F17 Recompiled?")
                                    .setNegativeButton("CANCEL", null)
                                    .setPositiveButton("EXIT", (d, w) -> {
                                        getSharedPreferences("f17_settings", MODE_PRIVATE).edit()
                                                .putBoolean("last_session_started", false).apply();
                                        finish();
                                    }).show();
                            break;
                    }
                })
                .setNegativeButton("CLOSE", null)
                .show();
    }
    @Override protected void onDestroy() {
        if (touchOverlay != null) touchOverlay.releaseAllInputs();
        super.onDestroy();
        RuntimeBridge.closeGameFile();
    }
}
