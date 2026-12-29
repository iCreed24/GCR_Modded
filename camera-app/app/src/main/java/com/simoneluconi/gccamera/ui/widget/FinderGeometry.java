package com.simoneluconi.gccamera.ui.widget;

/** Pure integer geometry: reserve the user's bottom band, then fit the entire 4:3 frame. */
public final class FinderGeometry {
    private FinderGeometry() {}
    /** Returns left, top, width, height in unrotated screen coordinates. */
    public static int[] imageRect(int width, int height, int strip, int quarter) {
        int q = ((quarter % 4) + 4) % 4;
        int band = Math.max(0, Math.min(strip, (q % 2 == 0 ? height : width) - 4));
        int left = q == 1 ? band : 0, top = q == 2 ? band : 0;
        int availableW = width - (q % 2 == 1 ? band : 0);
        int availableH = height - (q % 2 == 0 ? band : 0);
        int unit = Math.max(0, Math.min(availableW / 4, availableH / 3));
        int w = unit * 4, h = unit * 3;
        return new int[] {left + (availableW - w) / 2, top + (availableH - h) / 2, w, h};
    }
}
