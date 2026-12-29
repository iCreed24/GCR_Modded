package com.simoneluconi.gccamera.ui.widget;

/** One release-to-wind gesture in the user's rotated coordinate system. No camera or UI state. */
public final class FilmWindGesture {
    private boolean tracking;
    private float startX, startY, threshold, crossSlop;
    private int quarter;

    public void start(float x, float y, int quarter, float userWidth, float density) {
        tracking = true;
        startX = x;
        startY = y;
        this.quarter = ((quarter % 4) + 4) % 4;
        threshold = Math.max(1f, Math.min(userWidth * .60f, 72f * density));
        crossSlop = 12f * density;
    }

    public boolean isTracking() { return tracking; }

    /** Returns normalized rightward travel, rejecting a primarily vertical gesture. */
    public float progress(float x, float y) {
        if (!tracking) return 0f;
        float dx = x - startX, dy = y - startY;
        float right, cross;
        switch (quarter) {
            case 1: right = dy; cross = -dx; break;
            case 2: right = -dx; cross = -dy; break;
            case 3: right = -dy; cross = dx; break;
            default: right = dx; cross = dy;
        }
        if (Math.abs(cross) > Math.max(crossSlop, Math.max(0f, right) * .75f)) {
            tracking = false;
            return 0f;
        }
        return Math.max(0f, Math.min(1f, right / threshold));
    }

    /** Only a completed rightward stroke on release can wind, and only once. */
    public boolean finish(float x, float y) {
        boolean success = progress(x, y) >= 1f;
        cancel();
        return success;
    }

    public void cancel() { tracking = false; }
}
