package com.f17recompiled;

import android.content.Context;
import android.net.Uri;

/** Boundary for the future native Xbox 360 engine. */
public final class RuntimeBridge {
    public enum Region { USA, OTHER, UNKNOWN }
    private RuntimeBridge() {}

    // Kept false until the engine, JNI and real region parser are integrated.
    public static boolean isReady(Context context) { return false; }
    public static Region inspectIso(Context context, Uri uri) { return Region.UNKNOWN; }
    public static boolean launch(Context context, Uri uri) { return false; }
    public static String unavailableReason() {
        return "The Xbox 360 runtime is not connected to this Android app yet.";
    }
}
