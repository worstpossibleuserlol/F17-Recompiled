package org.adars.xeo.emulator;
import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.SurfaceView;

/** SurfaceView that forwards redraw requests to Xenia's Android window bridge. */
public final class WindowSurfaceView extends SurfaceView {
    public WindowSurfaceView(Context c) { super(c); init(); }
    public WindowSurfaceView(Context c, AttributeSet a) { super(c, a); init(); }
    public WindowSurfaceView(Context c, AttributeSet a, int d) { super(c, a, d); init(); }
    private void init() { setWillNotDraw(false); }
    @Override protected void onDraw(Canvas canvas) {
        if (getContext() instanceof WindowedAppActivity)
            ((WindowedAppActivity) getContext()).onWindowSurfaceDraw(false);
    }
}
