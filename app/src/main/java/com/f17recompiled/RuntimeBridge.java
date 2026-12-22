package com.f17recompiled;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.FeatureInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import org.adars.xeo.emulator.EmulatorActivity;
import org.adars.xeo.emulator.WindowedAppActivity;
import java.io.File;
import java.io.IOException;

/** F17 bridge to the Xeo/Xenia native engine packaged inside this APK. */
public final class RuntimeBridge {
    public enum Region { FIFA17, OTHER, UNKNOWN }
    private static ParcelFileDescriptor activeGameDescriptor;
    private RuntimeBridge() {}

    public static synchronized boolean isReady(Context context) {
        if (!hasArm64() || !hasVulkan10(context)) return false;
        File lib = new File(context.getApplicationInfo().nativeLibraryDir, "libxeo.so");
        return lib.isFile() && lib.length() > 0;
    }
    public static synchronized String unavailableReason(Context context) {
        if (!hasArm64()) return "This runtime requires a 64-bit ARM64 Android device.";
        if (!hasVulkan10(context)) return "A Vulkan 1.0-capable GPU and driver are required.";
        File lib = new File(context.getApplicationInfo().nativeLibraryDir, "libxeo.so");
        return (!lib.isFile() || lib.length() == 0)
                ? "The Xenia native runtime is missing from this APK build."
                : "ARM64/Vulkan requirements and the native library file are present; native initialization is checked at launch.";
    }
    private static boolean hasArm64() {
        for (String abi : Build.SUPPORTED_ABIS) if ("arm64-v8a".equals(abi)) return true;
        return false;
    }
    private static boolean hasVulkan10(Context context) {
        for (FeatureInfo f : context.getPackageManager().getSystemAvailableFeatures())
            if ("android.hardware.vulkan.version".equals(f.name)) return f.version >= 0x00400000;
        return false;
    }
    public static Region inspectIso(Context c, Uri uri) {
        switch (IsoRegionVerifier.inspect(c, uri)) {
            case FIFA17: return Region.FIFA17;
            case OTHER: return Region.OTHER;
            default: return Region.UNKNOWN;
        }
    }
    public static synchronized boolean launch(Activity activity, Uri uri,
                                               android.content.SharedPreferences prefs) {
        if (!isReady(activity) || uri == null) return false;
        ParcelFileDescriptor pfd = null;
        try {
            pfd = activity.getContentResolver().openFileDescriptor(uri, "r");
            if (pfd == null) return false;
            String target = "/proc/self/fd/" + pfd.getFd();
            if (!new File(target).canRead()) { pfd.close(); return false; }
            Bundle cvars = new Bundle();
            cvars.putString("target", target);
            int[] resolutionCvars = {0, 4, 6, 8, 12, 13, 14, 16};
            int resolutionChoice = prefs.getInt("internal_resolution", 3);
            if (resolutionChoice < 0 || resolutionChoice >= resolutionCvars.length) {
                resolutionChoice = 3;
            }
            cvars.putInt("internal_display_resolution", resolutionCvars[resolutionChoice]);
            cvars.putBoolean("vsync", prefs.getBoolean("vsync", true));
            int fpsChoice = prefs.getInt("fps", 0);
            if (fpsChoice < 0 || fpsChoice > 1) fpsChoice = 0;
            cvars.putLong("framerate_limit", fpsChoice == 0 ? 30L : 60L);

            Intent intent = new Intent(activity, EmulatorActivity.class);
            intent.putExtra(WindowedAppActivity.EXTRA_CVARS, cvars);
            intent.putExtra(EmulatorActivity.EXTRA_TOUCH_CONTROLS, prefs.getBoolean("touch", true));
            intent.putExtra(EmulatorActivity.EXTRA_KEEP_SCREEN_ON, prefs.getBoolean("keep_awake", true));
            int scaler = prefs.getInt("output_scaler", 1);
            if (scaler < 0 || scaler > 2) scaler = 1;
            float[] fsrSharpness = {0.0f, 0.2f, 0.6f, 1.2f};
            float[] casSharpness = {0.0f, 0.25f, 0.5f, 0.75f, 1.0f};
            int fsrChoice = prefs.getInt("fsr_sharpness", 1);
            int casChoice = prefs.getInt("cas_sharpness", 2);
            if (fsrChoice < 0 || fsrChoice >= fsrSharpness.length) fsrChoice = 1;
            if (casChoice < 0 || casChoice >= casSharpness.length) casChoice = 2;
            intent.putExtra(EmulatorActivity.EXTRA_OUTPUT_SCALER, scaler);
            intent.putExtra(EmulatorActivity.EXTRA_FSR_SHARPNESS, fsrSharpness[fsrChoice]);
            intent.putExtra(EmulatorActivity.EXTRA_CAS_SHARPNESS, casSharpness[casChoice]);
            intent.putExtra(EmulatorActivity.EXTRA_OUTPUT_DITHER,
                    prefs.getBoolean("output_dither", true));
            closeGameFile();
            activeGameDescriptor = pfd;
            activity.startActivity(intent);
            return true;
        } catch (Exception e) {
            // startActivity can fail after the descriptor has been assigned.
            // Always release it on failure; otherwise repeated launch attempts leak FDs.
            if (pfd != null) {
                try { pfd.close(); } catch (IOException ignored) {}
                if (pfd == activeGameDescriptor) activeGameDescriptor = null;
            }
            return false;
        }
    }
    public static synchronized void closeGameFile() {
        if (activeGameDescriptor != null) {
            try { activeGameDescriptor.close(); } catch (IOException ignored) {}
            activeGameDescriptor = null;
        }
    }
}
