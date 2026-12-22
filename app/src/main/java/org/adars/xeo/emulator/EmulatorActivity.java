package org.adars.xeo.emulator;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Gravity;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.Toast;
import android.widget.TextView;
import com.f17recompiled.RuntimeBridge;

/** F17's in-process Xenia surface; JNI expects this exact class name. */
public final class EmulatorActivity extends WindowedAppActivity {
    public static final String EXTRA_TOUCH_CONTROLS = "f17.touch_controls";
    public static final String EXTRA_KEEP_SCREEN_ON = "f17.keep_screen_on";
    public static final String EXTRA_OUTPUT_SCALER = "f17.output_scaler";
    public static final String EXTRA_FSR_SHARPNESS = "f17.fsr_sharpness";
    public static final String EXTRA_CAS_SHARPNESS = "f17.cas_sharpness";
    public static final String EXTRA_OUTPUT_DITHER = "f17.output_dither";
    private native void nativeSetGamepadState(int buttons, int leftTrigger, int rightTrigger,
                                               int lx, int ly, int rx, int ry);
    private native boolean nativeSetDisplayScaling(int effect, float fsrSharpness,
                                                    float casSharpness, boolean dither);
    private final Handler graphicsHandler = new Handler(Looper.getMainLooper());
    private int graphicsApplyAttempts;
    private final Runnable applyGraphicsRunnable = this::applyGraphicsSettings;
    private TouchControllerOverlay touchOverlay;
    @Override protected String getWindowedAppIdentifier() { return "xenia"; }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (getIntent().getBooleanExtra(EXTRA_KEEP_SCREEN_ON, true)) {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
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
        TextView menuButton=new TextView(this);
        menuButton.setText("F17  MENU  v");
        menuButton.setTextColor(0xFFFFD42A);menuButton.setTextSize(12f);
        menuButton.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));
        menuButton.setGravity(Gravity.CENTER);menuButton.setPadding(dp(12),0,dp(12),0);
        GradientDrawable menuBackground=new GradientDrawable();
        menuBackground.setColor(0xE612191E);menuBackground.setCornerRadius(dp(9));
        menuBackground.setStroke(dp(1.5f),0xFFFFD42A);
        menuButton.setBackground(menuBackground);menuButton.setElevation(dp(8));
        menuButton.setContentDescription("Open F17 game menu");
        menuButton.setOnClickListener(v->showGameMenu());
        FrameLayout.LayoutParams menuParams=new FrameLayout.LayoutParams(dp(112),dp(42),Gravity.TOP|Gravity.START);
        menuParams.topMargin=dp(12);menuParams.leftMargin=dp(12);
        root.addView(menuButton,menuParams);
        setContentView(root);
        setWindowSurfaceView(surface);
        graphicsApplyAttempts = 0;
        graphicsHandler.post(applyGraphicsRunnable);
        enterFullscreen();
    }

    private void applyGraphicsSettings() {
        if (isFinishing() || isDestroyed()) return;
        int effect = getIntent().getIntExtra(EXTRA_OUTPUT_SCALER, 1);
        if (effect < 0 || effect > 2) effect = 1;
        float fsrSharpness = getIntent().getFloatExtra(EXTRA_FSR_SHARPNESS, 0.2f);
        float casSharpness = getIntent().getFloatExtra(EXTRA_CAS_SHARPNESS, 0.5f);
        boolean dither = getIntent().getBooleanExtra(EXTRA_OUTPUT_DITHER, true);
        if (nativeSetDisplayScaling(effect, fsrSharpness, casSharpness, dither)) {
            graphicsApplyAttempts = 0;
            return;
        }
        // Xenia creates the graphics presenter asynchronously after Activity
        // initialization. Retry briefly on the UI thread; the presenter API is
        // explicitly a UI-thread configuration API.
        if (++graphicsApplyAttempts < 50) {
            graphicsHandler.postDelayed(applyGraphicsRunnable, 100L);
        } else {
            android.util.Log.w("F17Runtime",
                    "Display scaling settings could not be applied: presenter unavailable.");
        }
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
        if(touchOverlay!=null)touchOverlay.releaseAllInputs();
        showGameMenu();
    }

    private int dp(float value){return (int)(value*getResources().getDisplayMetrics().density+0.5f);}

    private void showGameMenu() {
        if(touchOverlay!=null)touchOverlay.releaseAllInputs();
        final boolean visible=touchOverlay!=null&&touchOverlay.areControlsVisible();
        final String[] actions={"RESUME GAME","RETURN TO F17 MENU","CUSTOMIZE CONTROLLER",
                visible?"HIDE TOUCH CONTROLS":"SHOW TOUCH CONTROLS","RESET CONTROLLER LAYOUT","EXIT F17 APP"};
        new AlertDialog.Builder(this).setTitle("F17 RECOMPILED").setItems(actions,(dialog,which)->{
            switch(which) {
                case 0: break;
                case 1: confirmReturnToLauncher(); break;
                case 2:
                    if(touchOverlay!=null) {
                        if(!touchOverlay.areControlsVisible()) {
                            touchOverlay.setControlsVisible(true);
                            getSharedPreferences("f17_settings",MODE_PRIVATE).edit().putBoolean("touch",true).apply();
                        }
                        if(!touchOverlay.isEditMode())touchOverlay.toggleEditMode();
                        Toast.makeText(this,"Drag controls, then tap DONE to save.",Toast.LENGTH_SHORT).show();
                    }
                    break;
                case 3:
                    if(touchOverlay!=null) {
                        boolean show=!touchOverlay.areControlsVisible();touchOverlay.setControlsVisible(show);
                        getSharedPreferences("f17_settings",MODE_PRIVATE).edit().putBoolean("touch",show).apply();
                    }
                    break;
                case 4:
                    new AlertDialog.Builder(this).setTitle("RESET CONTROLLER LAYOUT?")
                            .setMessage("Move every Xbox 360 control back to its default position?")
                            .setNegativeButton("CANCEL",null).setPositiveButton("RESET",(d,w)->{
                                if(touchOverlay!=null)touchOverlay.resetLayout();
                                Toast.makeText(this,"Controller layout reset",Toast.LENGTH_SHORT).show();
                            }).show();
                    break;
                case 5:
                    new AlertDialog.Builder(this).setTitle("EXIT F17 RECOMPILED?")
                            .setMessage("Close F17 Recompiled? Your imported ISO, saved file permission and last game session will be kept. Reopening F17 will resume the game.")
                            .setNegativeButton("CANCEL",null).setPositiveButton("EXIT",(d,w)->{
                                // Keep the resume marker: a cold app launch should reopen this game.
                                finishAffinity();
                            }).show();
                    break;
            }
        }).setNegativeButton("CLOSE",null).show();
    }

    private void confirmReturnToLauncher() {
        new AlertDialog.Builder(this).setTitle("RETURN TO F17 MENU?")
                .setMessage("End this game session and return to the start menu. Your imported ISO, file permission, settings and controller layout will stay saved. The next app launch will open the menu instead of auto-resuming.")
                .setNegativeButton("CANCEL",null).setPositiveButton("RETURN",(dialog,which)->{
                    clearResumeMarker();finish();
                }).show();
    }

    private void clearResumeMarker() {
        getSharedPreferences("f17_settings",MODE_PRIVATE).edit().putBoolean("last_session_started",false).apply();
    }

    @Override protected void onDestroy() {
        graphicsHandler.removeCallbacks(applyGraphicsRunnable);
        if (touchOverlay != null) touchOverlay.releaseAllInputs();
        super.onDestroy();
        RuntimeBridge.closeGameFile();
    }
}
