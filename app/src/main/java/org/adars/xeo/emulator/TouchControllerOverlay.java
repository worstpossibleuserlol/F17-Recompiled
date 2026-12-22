package org.adars.xeo.emulator;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;


/**
 * High-performance, low-latency modern Xbox 360 virtual controller overlay.
 * Features bulletproof pointer ID-locked multi-touch joystick tracking and layout persistence.
 */
public class TouchControllerOverlay extends View {

    public interface OnControllerInputListener {
        void onInputChanged(int buttons, int leftTrigger, int rightTrigger,
                            int lx, int ly, int rx, int ry);
    }

    // Xbox 360 button flags matching xenia/hid/input.h
    public static final int DPAD_UP = 0x0001;
    public static final int DPAD_DOWN = 0x0002;
    public static final int DPAD_LEFT = 0x0004;
    public static final int DPAD_RIGHT = 0x0008;
    public static final int START = 0x0010;
    public static final int BACK = 0x0020;
    public static final int LEFT_THUMB = 0x0040;
    public static final int RIGHT_THUMB = 0x0080;
    public static final int LEFT_SHOULDER = 0x0100;
    public static final int RIGHT_SHOULDER = 0x0200;
    public static final int GUIDE = 0x0400;
    public static final int A = 0x1000;
    public static final int B = 0x2000;
    public static final int X = 0x4000;
    public static final int Y = 0x8000;

    private OnControllerInputListener mInputListener;

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    // Visibility / Opacity
    private boolean mControlsVisible = true;
    private float mOpacity = 0.50f; // 0.0 to 1.0

    // Customizable positions and sizes (normalized coordinates: 0.0 to 1.0)
    private float mLeftGroupX = 0.15f;
    private float mLeftGroupY = 0.70f;
    private float mLeftGroupScale = 1.0f;

    private float mRightGroupX = 0.85f;
    private float mRightGroupY = 0.70f;
    private float mRightGroupScale = 1.0f;

    private float mMiddleGroupX = 0.50f;
    private float mMiddleGroupY = 0.10f;
    private float mMiddleGroupScale = 1.0f;

    // Customization/Edit mode
    private boolean mEditMode = false;
    private int mSelectedControl = -1;
    private float mDragLastX, mDragLastY;
    private int mEditPointerId = -1;
    private boolean mEditGestureMoved;
    private long mLastGuideTapTime;

    // Per-control offsets are normalized and persisted independently.
    private static final int C_LSTICK=0, C_DPAD=1, C_RSTICK=2, C_A=3, C_B=4, C_X=5, C_Y=6, C_GUIDE=7, C_BACK=8, C_START=9, C_LB=10, C_RB=11, C_LT=12, C_RT=13, CONTROL_COUNT=14;
    private final float[] mControlOffsetX = new float[CONTROL_COUNT];
    private final float[] mControlOffsetY = new float[CONTROL_COUNT];

    // Gamepad state
    private int mButtonsState = 0;
    private int mLeftTrigger = 0;
    private int mRightTrigger = 0;
    private int mLX = 0, mLY = 0;
    private int mRX = 0, mRY = 0;

    // Joystick current tracking coordinates (relative to centers)
    private float mLeftStickTrackX = 0, mLeftStickTrackY = 0;
    private float mRightStickTrackX = 0, mRightStickTrackY = 0;

    // Multi-touch tracking Pointer IDs
    private int mLeftStickPointerId = -1;
    private int mRightStickPointerId = -1;
    private int mLeftThumbPointerId = -1;
    private int mRightThumbPointerId = -1;
    private int mDpadPointerId = -1;

    public TouchControllerOverlay(final Context context) {
        super(context);
        init();
    }

    public TouchControllerOverlay(final Context context, @Nullable final AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        mPaint.setStrokeWidth(3f);
        loadLayoutSettings();
    }

    private void resetInputState() {
        mLeftStickPointerId = -1;
        mRightStickPointerId = -1;
        mLeftThumbPointerId = -1;
        mRightThumbPointerId = -1;
        mDpadPointerId = -1;
        mEditPointerId = -1;
        mLeftStickTrackX = 0;
        mLeftStickTrackY = 0;
        mRightStickTrackX = 0;
        mRightStickTrackY = 0;
        mLX = 0;
        mLY = 0;
        mRX = 0;
        mRY = 0;
        mButtonsState = 0;
        mLeftTrigger = 0;
        mRightTrigger = 0;
        mSelectedControl = -1;
        mEditGestureMoved = false;
        mLastGuideTapTime = 0;
        if (mInputListener != null) {
            mInputListener.onInputChanged(0, 0, 0, 0, 0, 0, 0);
        }
    }

    private static float clampFinite(float value, float min, float max, float fallback) {
        if (Float.isNaN(value) || Float.isInfinite(value)) return fallback;
        return Math.max(min, Math.min(max, value));
    }

    private void setPaintColor(final int color) {
        mPaint.setColor(color);
        mPaint.setAlpha(Math.round(Color.alpha(color) * mOpacity));
    }

    private float readLayoutFloat(SharedPreferences prefs, String key, float fallback,
                                  float min, float max) {
        try {
            return clampFinite(prefs.getFloat(key, fallback), min, max, fallback);
        } catch (ClassCastException corruptValue) {
            // A stale or damaged preference must not crash game startup.
            prefs.edit().remove(key).apply();
            return fallback;
        }
    }

    private void loadLayoutSettings() {
        final SharedPreferences prefs = getContext().getSharedPreferences("TouchController", Context.MODE_PRIVATE);
        mLeftGroupX = readLayoutFloat(prefs, "leftX", 0.15f, 0.05f, 0.95f);
        mLeftGroupY = readLayoutFloat(prefs, "leftY", 0.70f, 0.05f, 0.95f);
        mLeftGroupScale = readLayoutFloat(prefs, "leftScale", 1.0f, 0.5f, 2.0f);

        mRightGroupX = readLayoutFloat(prefs, "rightX", 0.85f, 0.05f, 0.95f);
        mRightGroupY = readLayoutFloat(prefs, "rightY", 0.70f, 0.05f, 0.95f);
        mRightGroupScale = readLayoutFloat(prefs, "rightScale", 1.0f, 0.5f, 2.0f);

        mMiddleGroupX = readLayoutFloat(prefs, "middleX", 0.50f, 0.05f, 0.95f);
        mMiddleGroupY = readLayoutFloat(prefs, "middleY", 0.10f, 0.05f, 0.95f);
        mMiddleGroupScale = readLayoutFloat(prefs, "middleScale", 1.0f, 0.5f, 2.0f);

        mOpacity = readLayoutFloat(prefs, "opacity", 0.50f, 0.0f, 1.0f);
        for (int i = 0; i < CONTROL_COUNT; i++) {
            mControlOffsetX[i] = readLayoutFloat(prefs, "controlX" + i, 0f, -1f, 1f);
            mControlOffsetY[i] = readLayoutFloat(prefs, "controlY" + i, 0f, -1f, 1f);
        }
    }

    private void saveLayoutSettings() {
        final SharedPreferences prefs = getContext().getSharedPreferences("TouchController", Context.MODE_PRIVATE);
        final SharedPreferences.Editor editor = prefs.edit()
                .putFloat("leftX", mLeftGroupX).putFloat("leftY", mLeftGroupY).putFloat("leftScale", mLeftGroupScale)
                .putFloat("rightX", mRightGroupX).putFloat("rightY", mRightGroupY).putFloat("rightScale", mRightGroupScale)
                .putFloat("middleX", mMiddleGroupX).putFloat("middleY", mMiddleGroupY).putFloat("middleScale", mMiddleGroupScale)
                .putFloat("opacity", mOpacity);
        for (int i = 0; i < CONTROL_COUNT; i++) {
            editor.putFloat("controlX" + i, mControlOffsetX[i]);
            editor.putFloat("controlY" + i, mControlOffsetY[i]);
        }
        editor.commit();
    }

    public static void resetSavedLayout(final Context context) {
        if (context == null) return;
        final SharedPreferences.Editor editor = context
                .getSharedPreferences("TouchController", Context.MODE_PRIVATE).edit()
                .remove("leftX").remove("leftY").remove("leftScale")
                .remove("rightX").remove("rightY").remove("rightScale")
                .remove("middleX").remove("middleY").remove("middleScale")
                .remove("opacity");
        for (int i = 0; i < CONTROL_COUNT; i++) {
            editor.remove("controlX" + i);
            editor.remove("controlY" + i);
        }
        editor.apply();
    }

    public void setOnControllerInputListener(final OnControllerInputListener listener) {
        mInputListener = listener;
    }

    public boolean areControlsVisible() {
        return mControlsVisible;
    }

    public boolean isEditMode() {
        return mEditMode;
    }

    public void resetLayout() {
        resetSavedLayout(getContext());
        loadLayoutSettings();
        mEditMode = false;
        resetInputState();
        invalidate();
    }

    public void setControlsVisible(final boolean visible) {
        mControlsVisible = visible;
        if (!visible) releaseAllInputs();
        invalidate();
    }

    public void releaseAllInputs() {
        if (mEditMode && mSelectedControl >= 0) saveLayoutSettings();
        mEditMode = false;
        resetInputState();
        invalidate();
    }

    public void setOpacity(final float opacity) {
        mOpacity = clampFinite(opacity, 0.0f, 1.0f, 0.50f);
        saveLayoutSettings();
        invalidate();
    }

    public void toggleEditMode() {
        if (mEditMode) {
            mEditMode = false;
            mSelectedControl = -1;
            mEditPointerId = -1;
            saveLayoutSettings();
        } else {
            resetInputState();
            mEditMode = true;
        }
        invalidate();
    }

    @Override
    protected void onDraw(final Canvas canvas) {
        super.onDraw(canvas);

        if (!mControlsVisible) return;

        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) return;

        // Draw active layouts
        // --- Left Group (Left Stick & D-Pad) ---
        final float leftCenterX = mLeftGroupX * w;
        final float leftCenterY = mLeftGroupY * h;
        final float leftBaseRadius = 120f * mLeftGroupScale;
        drawLeftGroup(canvas, leftCenterX, leftCenterY, leftBaseRadius);

        // --- Right Group (Right Stick & Action Buttons A, B, X, Y) ---
        final float rightCenterX = mRightGroupX * w;
        final float rightCenterY = mRightGroupY * h;
        final float rightBaseRadius = 120f * mRightGroupScale;
        drawRightGroup(canvas, rightCenterX, rightCenterY, rightBaseRadius);

        // --- Middle Group (LB, RB, LT, RT, Back, Guide, Start) ---
        final float midCenterX = mMiddleGroupX * w;
        final float midCenterY = mMiddleGroupY * h;
        final float midBaseWidth = 350f * mMiddleGroupScale;
        drawMiddleGroup(canvas, midCenterX, midCenterY, midBaseWidth);

        // Draw edit boundaries if in customization mode
        if (mEditMode) {
            drawEditModeIndicators(canvas, w, h, leftCenterX, leftCenterY, leftBaseRadius,
                    rightCenterX, rightCenterY, rightBaseRadius, midCenterX, midCenterY, midBaseWidth);
        }
    }

    private void drawLeftGroup(final Canvas canvas, final float cx, final float cy, final float baseRadius) {
        // --- Left Joystick ---
        final float stickX = controlX(C_LSTICK, getWidth());
        final float stickY = controlY(C_LSTICK, getHeight());
        mPaint.setStyle(Paint.Style.STROKE);
        setPaintColor(Color.WHITE);
        canvas.drawCircle(stickX, stickY, baseRadius, mPaint);
        mPaint.setStyle(Paint.Style.FILL);
        setPaintColor((mButtonsState & LEFT_THUMB) != 0
                ? Color.argb(210, 80, 170, 255) : Color.argb(100, 255, 255, 255));
        canvas.drawCircle(stickX + mLeftStickTrackX, stickY - mLeftStickTrackY, baseRadius * 0.4f, mPaint);
        mPaint.setTextAlign(Paint.Align.CENTER);
        mPaint.setTextSize(baseRadius * 0.25f);
        setPaintColor(Color.WHITE);
        canvas.drawText("L3", stickX, stickY + baseRadius * 0.78f, mPaint);
        mPaint.setTextAlign(Paint.Align.LEFT);

        // --- D-Pad ---
        final float dcx = controlX(C_DPAD, getWidth());
        final float dcy = controlY(C_DPAD, getHeight());
        final float dpadRadius = baseRadius * 0.8f;

        mPaint.setStyle(Paint.Style.STROKE);
        setPaintColor(Color.WHITE);
        canvas.drawCircle(dcx, dcy, dpadRadius, mPaint);

        // Horizontal and vertical dividers
        canvas.drawLine(dcx - dpadRadius, dcy, dcx + dpadRadius, dcy, mPaint);
        canvas.drawLine(dcx, dcy - dpadRadius, dcx, dcy + dpadRadius, mPaint);

        // Highlight active dpad directions
        mPaint.setStyle(Paint.Style.FILL);
        setPaintColor(Color.argb(120, 0, 255, 0));
        if ((mButtonsState & DPAD_UP) != 0) {
            canvas.drawRect(dcx - dpadRadius * 0.3f, dcy - dpadRadius, dcx + dpadRadius * 0.3f, dcy, mPaint);
        }
        if ((mButtonsState & DPAD_DOWN) != 0) {
            canvas.drawRect(dcx - dpadRadius * 0.3f, dcy, dcx + dpadRadius * 0.3f, dcy + dpadRadius, mPaint);
        }
        if ((mButtonsState & DPAD_LEFT) != 0) {
            canvas.drawRect(dcx - dpadRadius, dcy - dpadRadius * 0.3f, dcx, dcy + dpadRadius * 0.3f, mPaint);
        }
        if ((mButtonsState & DPAD_RIGHT) != 0) {
            canvas.drawRect(dcx, dcy - dpadRadius * 0.3f, dcx + dpadRadius, dcy + dpadRadius * 0.3f, mPaint);
        }
    }

    private void drawRightGroup(final Canvas canvas, final float cx, final float cy, final float baseRadius) {
        // --- Right Joystick ---
        final float rcx = controlX(C_RSTICK, getWidth());
        final float rcy = controlY(C_RSTICK, getHeight());

        mPaint.setStyle(Paint.Style.STROKE);
        setPaintColor(Color.WHITE);
        canvas.drawCircle(rcx, rcy, baseRadius, mPaint);
        mPaint.setStyle(Paint.Style.FILL);
        setPaintColor((mButtonsState & RIGHT_THUMB) != 0
                ? Color.argb(210, 80, 170, 255) : Color.argb(100, 255, 255, 255));
        canvas.drawCircle(rcx + mRightStickTrackX, rcy - mRightStickTrackY, baseRadius * 0.4f, mPaint);
        mPaint.setTextAlign(Paint.Align.CENTER);
        mPaint.setTextSize(baseRadius * 0.25f);
        setPaintColor(Color.WHITE);
        canvas.drawText("R3", rcx, rcy + baseRadius * 0.78f, mPaint);
        mPaint.setTextAlign(Paint.Align.LEFT);

        // --- Action Buttons A, B, X, Y ---
        final float buttonRadius = baseRadius * 0.35f;
        final float gap = baseRadius * 0.8f;

        // Button positions
        final float ax = controlX(C_A, getWidth());
        final float ay = controlY(C_A, getHeight());

        final float bx = controlX(C_B, getWidth());
        final float by = controlY(C_B, getHeight());

        final float xx = controlX(C_X, getWidth());
        final float xy = controlY(C_X, getHeight());

        final float yx = controlX(C_Y, getWidth());
        final float yy = controlY(C_Y, getHeight());

        // A Button
        mPaint.setStyle((mButtonsState & A) != 0 ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        setPaintColor(Color.GREEN);
        canvas.drawCircle(ax, ay, buttonRadius, mPaint);
        mPaint.setStyle(Paint.Style.FILL);
        setPaintColor(Color.WHITE);
        mPaint.setTextSize(buttonRadius * 1.2f);
        mPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("A", ax, ay + buttonRadius * 0.4f, mPaint);

        // B Button
        mPaint.setStyle((mButtonsState & B) != 0 ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        setPaintColor(Color.RED);
        canvas.drawCircle(bx, by, buttonRadius, mPaint);
        mPaint.setStyle(Paint.Style.FILL);
        setPaintColor(Color.WHITE);
        canvas.drawText("B", bx, by + buttonRadius * 0.4f, mPaint);

        // X Button
        mPaint.setStyle((mButtonsState & X) != 0 ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        setPaintColor(Color.BLUE);
        canvas.drawCircle(xx, xy, buttonRadius, mPaint);
        mPaint.setStyle(Paint.Style.FILL);
        setPaintColor(Color.WHITE);
        canvas.drawText("X", xx, xy + buttonRadius * 0.4f, mPaint);

        // Y Button
        mPaint.setStyle((mButtonsState & Y) != 0 ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        setPaintColor(Color.YELLOW);
        canvas.drawCircle(yx, yy, buttonRadius, mPaint);
        mPaint.setStyle(Paint.Style.FILL);
        setPaintColor(Color.WHITE);
        canvas.drawText("Y", yx, yy + buttonRadius * 0.4f, mPaint);
    }

    private void drawMiddleGroup(final Canvas canvas, final float cx, final float cy, final float baseWidth) {
        final float height = 80f * mMiddleGroupScale;
        final float buttonRadius = height * 0.4f;
        final float bumperW = baseWidth * 0.45f;
        final float bumperH = height * 0.8f;
        final float gx = controlX(C_GUIDE, getWidth()), gy = controlY(C_GUIDE, getHeight());
        final float backX = controlX(C_BACK, getWidth()), backY = controlY(C_BACK, getHeight());
        final float startX = controlX(C_START, getWidth()), startY = controlY(C_START, getHeight());

        // Guide Button (center)
        mPaint.setTextAlign(Paint.Align.CENTER);
        mPaint.setStyle((mButtonsState & GUIDE) != 0 ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        setPaintColor(Color.LTGRAY);
        canvas.drawCircle(gx, gy, buttonRadius * 1.3f, mPaint);
        mPaint.setStyle(Paint.Style.FILL);
        setPaintColor(Color.WHITE);
        mPaint.setTextSize(buttonRadius * 0.8f);
        mPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("X", gx, gy + buttonRadius * 0.3f, mPaint);

        // Back Button (left of guide)
        mPaint.setStyle((mButtonsState & BACK) != 0 ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        setPaintColor(Color.GRAY);
        canvas.drawCircle(backX, backY, buttonRadius, mPaint);
        mPaint.setStyle(Paint.Style.FILL);
        setPaintColor(Color.WHITE);
        canvas.drawText("<", backX, backY + buttonRadius * 0.35f, mPaint);

        // Start Button (right of guide)
        mPaint.setStyle((mButtonsState & START) != 0 ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        setPaintColor(Color.GRAY);
        canvas.drawCircle(startX, startY, buttonRadius, mPaint);
        mPaint.setStyle(Paint.Style.FILL);
        setPaintColor(Color.WHITE);
        canvas.drawText(">", startX, startY + buttonRadius * 0.35f, mPaint);

        // The saved center point is shared by both the drawing and hitbox.
        final float leftBumperX = controlX(C_LB, getWidth()) - bumperW * 0.5f;
        final float rightBumperX = controlX(C_RB, getWidth()) - bumperW * 0.5f;
        final float leftBumperY = controlY(C_LB, getHeight()) - bumperH * 0.5f;
        final float rightBumperY = controlY(C_RB, getHeight()) - bumperH * 0.5f;
        final float leftTriggerX = controlX(C_LT, getWidth()) - bumperW * 0.5f;
        final float rightTriggerX = controlX(C_RT, getWidth()) - bumperW * 0.5f;
        final float leftTriggerY = controlY(C_LT, getHeight()) - bumperH * 0.5f;
        final float rightTriggerY = controlY(C_RT, getHeight()) - bumperH * 0.5f;

        // Draw Bumpers
        mPaint.setStyle((mButtonsState & LEFT_SHOULDER) != 0 ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        setPaintColor(Color.WHITE);
        canvas.drawRoundRect(new RectF(leftBumperX, leftBumperY, leftBumperX + bumperW, leftBumperY + bumperH), 10f, 10f, mPaint);
        mPaint.setStyle(Paint.Style.FILL);
        canvas.drawText("LB", leftBumperX + bumperW * 0.5f, leftBumperY + bumperH * 0.65f, mPaint);

        mPaint.setStyle((mButtonsState & RIGHT_SHOULDER) != 0 ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        setPaintColor(Color.WHITE);
        canvas.drawRoundRect(new RectF(rightBumperX, rightBumperY, rightBumperX + bumperW, rightBumperY + bumperH), 10f, 10f, mPaint);
        mPaint.setStyle(Paint.Style.FILL);
        canvas.drawText("RB", rightBumperX + bumperW * 0.5f, rightBumperY + bumperH * 0.65f, mPaint);

        // Draw Triggers (Analog LT / RT)
        mPaint.setStyle(mLeftTrigger > 5 ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        setPaintColor(Color.WHITE);
        canvas.drawRoundRect(new RectF(leftTriggerX, leftTriggerY, leftTriggerX + bumperW, leftTriggerY + bumperH), 10f, 10f, mPaint);
        mPaint.setStyle(Paint.Style.FILL);
        canvas.drawText("LT", leftTriggerX + bumperW * 0.5f, leftTriggerY + bumperH * 0.65f, mPaint);

        mPaint.setStyle(mRightTrigger > 5 ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        setPaintColor(Color.WHITE);
        canvas.drawRoundRect(new RectF(rightTriggerX, rightTriggerY, rightTriggerX + bumperW, rightTriggerY + bumperH), 10f, 10f, mPaint);
        mPaint.setStyle(Paint.Style.FILL);
        canvas.drawText("RT", rightTriggerX + bumperW * 0.5f, rightTriggerY + bumperH * 0.65f, mPaint);
        mPaint.setTextAlign(Paint.Align.LEFT);
    }

    private void drawEditModeIndicators(final Canvas canvas, final int w, final int h,
                                         final float lcx, final float lcy, final float lrad,
                                         final float rcx, final float rcy, final float rrad,
                                         final float mcx, final float mcy, final float mwd) {
        if(mSelectedControl>=0){
            mPaint.setStyle(Paint.Style.STROKE);setPaintColor(Color.RED);mPaint.setStrokeWidth(5f);
            canvas.drawCircle(controlX(mSelectedControl,w),controlY(mSelectedControl,h),controlRadius(mSelectedControl)*1.4f,mPaint);
        }
        mPaint.setStyle(Paint.Style.FILL);setPaintColor(Color.DKGRAY);
        RectF done=new RectF(w-150f,24f,w-24f,78f);canvas.drawRoundRect(done,12f,12f,mPaint);
        mPaint.setStyle(Paint.Style.STROKE);setPaintColor(Color.RED);canvas.drawRoundRect(done,12f,12f,mPaint);
        mPaint.setStyle(Paint.Style.FILL);setPaintColor(Color.WHITE);mPaint.setTextAlign(Paint.Align.CENTER);mPaint.setTextSize(25f);
        canvas.drawText("DONE",done.centerX(),done.centerY()+9f,mPaint);
        mPaint.setTextAlign(Paint.Align.LEFT);mPaint.setTextSize(23f);
        canvas.drawText("DRAG EACH CONTROL TO MOVE",24f,h-28f,mPaint);mPaint.setStrokeWidth(3f);
    }

    private float baseControlX(int id, int w) {
        float lx=mLeftGroupX*w, rx=mRightGroupX*w, rr=120f*mRightGroupScale, mx=mMiddleGroupX*w, mw=350f*mMiddleGroupScale, bw=mw*0.45f;
        switch(id) {
            case C_LSTICK: case C_DPAD: return lx;
            case C_RSTICK: return rx-rr*2.2f;
            case C_A: case C_Y: return rx;
            case C_B: return rx+rr*0.8f;
            case C_X: return rx-rr*0.8f;
            case C_GUIDE: return mx;
            case C_BACK: return mx-mw*0.25f;
            case C_START: return mx+mw*0.25f;
            case C_LB: case C_LT: return mx-mw*0.5f+bw*0.5f;
            case C_RB: case C_RT: return mx+mw*0.5f-bw*0.5f;
            default: return mx;
        }
    }
    private float baseControlY(int id, int h) {
        float ly=mLeftGroupY*h, lr=120f*mLeftGroupScale, ry=mRightGroupY*h, rr=120f*mRightGroupScale, my=mMiddleGroupY*h, mh=80f*mMiddleGroupScale, bh=mh*0.8f;
        switch(id) {
            case C_LSTICK: return ly;
            case C_DPAD: return ly+lr*1.8f;
            case C_RSTICK: return ry;
            case C_A: return ry+rr*0.8f;
            case C_B: case C_X: return ry;
            case C_Y: return ry-rr*0.8f;
            case C_GUIDE: case C_BACK: case C_START: return my;
            case C_LB: case C_RB: return my+mh+bh*0.5f;
            case C_LT: case C_RT: return my+mh*2.1f+bh*0.5f;
            default: return my;
        }
    }
    private float controlX(int id,int w){return baseControlX(id,w)+mControlOffsetX[id]*w;}
    private float controlY(int id,int h){return baseControlY(id,h)+mControlOffsetY[id]*h;}
    private float controlRadius(int id){
        if(id==C_LSTICK)return 120f*mLeftGroupScale;
        if(id==C_RSTICK)return 120f*mRightGroupScale;
        if(id==C_DPAD)return 96f*mLeftGroupScale;
        if(id>=C_A&&id<=C_Y)return 52f*mRightGroupScale;
        if(id>=C_GUIDE&&id<=C_START)return 55f*mMiddleGroupScale;
        return 105f*mMiddleGroupScale;
    }
    private int findControl(float x,float y,int w,int h){
        int selected=-1;float nearest=Float.MAX_VALUE;
        for(int i=0;i<CONTROL_COUNT;i++){
            float d=(float)Math.hypot(x-controlX(i,w),y-controlY(i,h));
            if(d<=controlRadius(i)*1.4f&&d<nearest){nearest=d;selected=i;}
        }
        return selected;
    }
    @Override
    public boolean onTouchEvent(final MotionEvent event) {
        if (!mControlsVisible) return false;

        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) return false;

        final int action = event.getActionMasked();

        // ACTION_CANCEL can arrive after the OS interrupts a multi-touch gesture.
        // Clear every pointer and axis so no virtual control remains held.
        if (action == MotionEvent.ACTION_CANCEL) {
            if (mEditMode && mSelectedControl >= 0) saveLayoutSettings();
            resetInputState();
            invalidate();
            return true;
        }

        // Customization Drag & Edit handling
        if (mEditMode) {
            handleEditModeTouch(event, action, w, h);
            return true;
        }

        // Group screen-relative positions
        final float leftCenterX = mLeftGroupX * w;
        final float leftCenterY = mLeftGroupY * h;
        final float leftBaseRadius = 120f * mLeftGroupScale;

        final float rightCenterX = mRightGroupX * w;
        final float rightCenterY = mRightGroupY * h;
        final float rightBaseRadius = 120f * mRightGroupScale;

        final float midCenterX = mMiddleGroupX * w;
        final float midCenterY = mMiddleGroupY * h;
        final float midBaseWidth = 350f * mMiddleGroupScale;
        final float height = 80f * mMiddleGroupScale;
        final float bumperW = midBaseWidth * 0.45f;
        final float bumperH = height * 0.8f;
        final float leftStickX=controlX(C_LSTICK,w), leftStickY=controlY(C_LSTICK,h);
        final float dpadX=controlX(C_DPAD,w), dpadY=controlY(C_DPAD,h);
        final float rightStickX=controlX(C_RSTICK,w), rightStickY=controlY(C_RSTICK,h);
        final float ax=controlX(C_A,w), ay=controlY(C_A,h), bx=controlX(C_B,w), by=controlY(C_B,h);
        final float xx=controlX(C_X,w), xy=controlY(C_X,h), yx=controlX(C_Y,w), yy=controlY(C_Y,h);
        final float guideX=controlX(C_GUIDE,w), guideY=controlY(C_GUIDE,h);
        final float backX=controlX(C_BACK,w), backY=controlY(C_BACK,h), startX=controlX(C_START,w), startY=controlY(C_START,h);
        final float lbX=controlX(C_LB,w)-bumperW*0.5f, lbY=controlY(C_LB,h)-bumperH*0.5f;
        final float rbX=controlX(C_RB,w)-bumperW*0.5f, rbY=controlY(C_RB,h)-bumperH*0.5f;
        final float ltX=controlX(C_LT,w)-bumperW*0.5f, ltY=controlY(C_LT,h)-bumperH*0.5f;
        final float rtX=controlX(C_RT,w)-bumperW*0.5f, rtY=controlY(C_RT,h)-bumperH*0.5f;

        // Check for pointer Down to lock D-pad / Joystick pointer IDs
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            final int activeIndex = event.getActionIndex();
            final int pointerId = event.getPointerId(activeIndex);
            final float tx = event.getX(activeIndex);
            final float ty = event.getY(activeIndex);

            // Double-tap the Guide area to enter layout editing.
            // A single tap remains a normal Guide-button press.
            final float buttonRadius = height * 0.4f;
            if (action == MotionEvent.ACTION_DOWN) {
                boolean overGuide = Math.hypot(tx - guideX, ty - guideY)
                        <= buttonRadius * 1.3f;
                if (!overGuide) {
                    mLastGuideTapTime = 0;
                } else {
                    long now = event.getEventTime();
                    if (mLastGuideTapTime > 0 && now - mLastGuideTapTime <= 350) {
                        mLastGuideTapTime = 0;
                        resetInputState();
                        mEditMode = true;
                        invalidate();
                        return true;
                    }
                    mLastGuideTapTime = now;
                }
            }

            // Hit-test the lower D-pad before the left stick. Their old
            // 1.8x-radius capture circles overlapped, so D-pad touches were
            // incorrectly captured as joystick movement.
            final float dpadRadius = leftBaseRadius * 0.8f;
            final boolean overDpad = Math.hypot(tx - dpadX, ty - dpadY) <= dpadRadius;
            if (overDpad) {
                if (mDpadPointerId == -1) mDpadPointerId = pointerId;
            } else if (mLeftStickPointerId == -1 && mLeftThumbPointerId == -1) {
                final float leftDistance = (float) Math.hypot(tx - leftStickX, ty - leftStickY);
                if (leftDistance <= leftBaseRadius) {
                    if (leftDistance <= leftBaseRadius * 0.36f) {
                        mLeftThumbPointerId = pointerId;
                    } else {
                        mLeftStickPointerId = pointerId;
                    }
                }
            }

            // One touch pointer owns each physical stick at a time. This
            // prevents two fingers from fighting over the same analog axes.
            final float rightDistance = (float) Math.hypot(tx - rightStickX, ty - rightStickY);
            if (mRightStickPointerId == -1 && mRightThumbPointerId == -1
                    && rightDistance <= rightBaseRadius) {
                if (rightDistance <= rightBaseRadius * 0.36f) {
                    mRightThumbPointerId = pointerId;
                } else {
                    mRightStickPointerId = pointerId;
                }
            }
        }

        // Release locked pointer IDs on Up
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_CANCEL) {
            final int activeIndex = event.getActionIndex();
            final int pointerId = event.getPointerId(activeIndex);

            if (pointerId == mLeftThumbPointerId) {
                mLeftThumbPointerId = -1;
                if (mLeftStickPointerId == -1) {
                    mLeftStickTrackX = 0;
                    mLeftStickTrackY = 0;
                    mLX = 0;
                    mLY = 0;
                }
            }
            if (pointerId == mRightThumbPointerId) {
                mRightThumbPointerId = -1;
                if (mRightStickPointerId == -1) {
                    mRightStickTrackX = 0;
                    mRightStickTrackY = 0;
                    mRX = 0;
                    mRY = 0;
                }
            }
            if (pointerId == mLeftStickPointerId) {
                mLeftStickPointerId = -1;
                mLeftStickTrackX = 0;
                mLeftStickTrackY = 0;
                mLX = 0;
                mLY = 0;
            }
            if (pointerId == mRightStickPointerId) {
                mRightStickPointerId = -1;
                mRightStickTrackX = 0;
                mRightStickTrackY = 0;
                mRX = 0;
                mRY = 0;
            }
            if (pointerId == mDpadPointerId) mDpadPointerId = -1;
        }

        // Reset touch tracking button/triggers states for non-joystick buttons
        int newButtons = 0;
        int newLT = 0;
        int newRT = 0;

        // Perform evaluation of pointer coordinates
        final int pointerCount = event.getPointerCount();
        for (int i = 0; i < pointerCount; i++) {
            if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP)
                    && i == event.getActionIndex()) {
                continue;
            }

            final int pointerId = event.getPointerId(i);
            final float tx = event.getX(i);
            final float ty = event.getY(i);

            // L3 is held while its pointer is down; the same pointer also
            // continues to drive the analog left stick.
            if (pointerId == mLeftThumbPointerId) newButtons |= LEFT_THUMB;

            // Update Left Joystick if locked
            if (pointerId == mLeftStickPointerId || pointerId == mLeftThumbPointerId) {
                float dx = tx - leftStickX;
                float dy = leftStickY - ty;
                float dist = (float) Math.hypot(dx, dy);
                if (dist > leftBaseRadius) {
                    dx = (dx / dist) * leftBaseRadius;
                    dy = (dy / dist) * leftBaseRadius;
                }
                mLeftStickTrackX = dx;
                mLeftStickTrackY = dy;
                mLX = (int) ((dx / leftBaseRadius) * 32767);
                mLY = (int) ((dy / leftBaseRadius) * 32767);
                continue;
            }

            if (pointerId == mRightThumbPointerId) newButtons |= RIGHT_THUMB;

            // Update Right Joystick if locked
            if (pointerId == mRightStickPointerId || pointerId == mRightThumbPointerId) {
                float dx = tx - rightStickX;
                float dy = rightStickY - ty;
                float dist = (float) Math.hypot(dx, dy);
                if (dist > rightBaseRadius) {
                    dx = (dx / dist) * rightBaseRadius;
                    dy = (dy / dist) * rightBaseRadius;
                }
                mRightStickTrackX = dx;
                mRightStickTrackY = dy;
                mRX = (int) ((dx / rightBaseRadius) * 32767);
                mRY = (int) ((dy / rightBaseRadius) * 32767);
                continue;
            }

            // Update Dpad if locked
            if (pointerId == mDpadPointerId) {
                final float dpadRadius = leftBaseRadius * 0.8f;
                float dx = tx - dpadX;
                float dy = ty - dpadY;
                if (Math.abs(dx) > dpadRadius * 0.2f) {
                    if (dx > 0) newButtons |= DPAD_RIGHT;
                    else newButtons |= DPAD_LEFT;
                }
                if (Math.abs(dy) > dpadRadius * 0.2f) {
                    if (dy > 0) newButtons |= DPAD_DOWN;
                    else newButtons |= DPAD_UP;
                }
                continue;
            }

            // --- Action Buttons A, B, X, Y ---
            final float buttonRadius = rightBaseRadius * 0.35f;
            final float gap = rightBaseRadius * 0.8f;

            if (Math.hypot(tx-ax,ty-ay)<=buttonRadius) newButtons|=A;
            else if (Math.hypot(tx-bx,ty-by)<=buttonRadius) newButtons|=B;
            else if (Math.hypot(tx-xx,ty-xy)<=buttonRadius) newButtons|=X;
            else if (Math.hypot(tx-yx,ty-yy)<=buttonRadius) newButtons|=Y;

            // --- Middle / Upper Buttons ---
            // Guide, Back, Start
            final float midButtonRad = buttonRadius;
            if(Math.hypot(tx-guideX,ty-guideY)<=buttonRadius*1.3f)newButtons|=GUIDE;
            if(Math.hypot(tx-backX,ty-backY)<=midButtonRad)newButtons|=BACK;
            if(Math.hypot(tx-startX,ty-startY)<=midButtonRad)newButtons|=START;
            if(tx>=lbX&&tx<=lbX+bumperW&&ty>=lbY&&ty<=lbY+bumperH)newButtons|=LEFT_SHOULDER;
            if(tx>=rbX&&tx<=rbX+bumperW&&ty>=rbY&&ty<=rbY+bumperH)newButtons|=RIGHT_SHOULDER;
            if(tx>=ltX&&tx<=ltX+bumperW&&ty>=ltY&&ty<=ltY+bumperH)newLT=255;
            if(tx>=rtX&&tx<=rtX+bumperW&&ty>=rtY&&ty<=rtY+bumperH)newRT=255;
        }

        mButtonsState = newButtons;
        mLeftTrigger = newLT;
        mRightTrigger = newRT;

        // Dispatch input change to native layer
        if (mInputListener != null) {
            mInputListener.onInputChanged(mButtonsState, mLeftTrigger, mRightTrigger, mLX, mLY, mRX, mRY);
        }

        invalidate();
        return true;
    }

    private void handleEditModeTouch(final MotionEvent event, final int action, final int w, final int h) {
        if (action == MotionEvent.ACTION_DOWN) {
            final int index = event.getActionIndex();
            mEditPointerId = event.getPointerId(index);
            final float tx = event.getX(index);
            final float ty = event.getY(index);
            final boolean doneHit = tx >= w - 150f && tx <= w - 24f && ty >= 24f && ty <= 78f;
            mSelectedControl = doneHit ? -2 : findControl(tx, ty, w, h);
            mDragLastX = tx;
            mDragLastY = ty;
            mEditGestureMoved = false;
            return;
        }

        // Keep the original finger locked to one control. Extra fingers must
        // never steal the selection or move a second control accidentally.
        if (action == MotionEvent.ACTION_MOVE && mEditPointerId != -1) {
            final int index = event.findPointerIndex(mEditPointerId);
            if (index < 0) {
                if (mSelectedControl >= 0) saveLayoutSettings();
                mSelectedControl = -1;
                mEditPointerId = -1;
                invalidate();
                return;
            }
            if (mSelectedControl >= 0) {
                final float tx = event.getX(index);
                final float ty = event.getY(index);
                final float dx = tx - mDragLastX;
                final float dy = ty - mDragLastY;
                if (dx != 0f || dy != 0f) mEditGestureMoved = true;
                final float radius = controlRadius(mSelectedControl);
                final float targetX = Math.max(radius, Math.min(w - radius,
                        controlX(mSelectedControl, w) + dx));
                final float targetY = Math.max(radius, Math.min(h - radius,
                        controlY(mSelectedControl, h) + dy));
                mControlOffsetX[mSelectedControl] =
                        (targetX - baseControlX(mSelectedControl, w)) / w;
                mControlOffsetY[mSelectedControl] =
                        (targetY - baseControlY(mSelectedControl, h)) / h;
                invalidate();
            }
            mDragLastX = event.getX(index);
            mDragLastY = event.getY(index);
            return;
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
            final int index = event.getActionIndex();
            if (mEditPointerId == -1 || event.getPointerId(index) != mEditPointerId) return;
            if (mSelectedControl == -2) {
                mEditMode = false;
                saveLayoutSettings();
            } else if (mSelectedControl >= 0) {
                saveLayoutSettings();
            }
            mSelectedControl = -1;
            mEditPointerId = -1;
            mEditGestureMoved = false;
            invalidate();
        }
    }
}
