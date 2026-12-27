package org.mini.awt;

/**
 * Overflow-safe 64-bit clip rectangle clamping and intersection helpers shared by
 * {@code java.awt.Graphics} and {@code java.awt.image.BufferedImageGraphics}.
 */
public final class ClipMath {
    private ClipMath() {
    }

    /**
     * Clamps {@code [x + transX, x + transX + w) x [y + transY, y + transY + h)} to
     * {@code [0, imgW) x [0, imgH)} and writes {@code {clipX, clipY, clipW, clipH}} into {@code out}.
     */
    public static void setClip(int x, int y, int w, int h, int transX, int transY, int imgW, int imgH, int[] out) {
        if (w <= 0 || h <= 0 || imgW <= 0 || imgH <= 0) {
            out[0] = 0;
            out[1] = 0;
            out[2] = 0;
            out[3] = 0;
            return;
        }
        long x1 = (long) x + transX;
        long y1 = (long) y + transY;
        long x2 = x1 + w;
        long y2 = y1 + h;

        if (x1 < 0) x1 = 0;
        if (y1 < 0) y1 = 0;
        if (x1 > imgW) x1 = imgW;
        if (y1 > imgH) y1 = imgH;
        if (x2 < 0) x2 = 0;
        if (y2 < 0) y2 = 0;
        if (x2 > imgW) x2 = imgW;
        if (y2 > imgH) y2 = imgH;

        out[0] = (int) x1;
        out[1] = (int) y1;
        out[2] = x2 > x1 ? (int) (x2 - x1) : 0;
        out[3] = y2 > y1 ? (int) (y2 - y1) : 0;
    }

    /**
     * Intersects an already clamped device-space clip {@code [clipX, clipX + clipW) x [clipY, clipY + clipH)}
     * with {@code [x + transX, x + transX + w) x [y + transY, y + transY + h)} without 32-bit overflow
     * (critical for MIDP 2.0 {@code LayerManager}'s default {@code Integer.MAX_VALUE} view window).
     */
    public static void clipRect(int curX, int curY, int curW, int curH,
                                int x, int y, int w, int h, int transX, int transY, int[] out) {
        if (w <= 0 || h <= 0 || curW <= 0 || curH <= 0) {
            out[0] = curX;
            out[1] = curY;
            out[2] = 0;
            out[3] = 0;
            return;
        }
        long x1 = (long) x + transX;
        long y1 = (long) y + transY;
        long x2 = x1 + w;
        long y2 = y1 + h;

        long cx1 = curX;
        long cy1 = curY;
        long cx2 = cx1 + curW;
        long cy2 = cy1 + curH;

        if (cx1 >= x2 || cy1 >= y2 || cx2 <= x1 || cy2 <= y1) {
            out[0] = curX;
            out[1] = curY;
            out[2] = 0;
            out[3] = 0;
            return;
        }

        if (x1 > cx1) cx1 = x1;
        if (y1 > cy1) cy1 = y1;
        if (x2 < cx2) cx2 = x2;
        if (y2 < cy2) cy2 = y2;

        long cw = cx2 - cx1;
        long ch = cy2 - cy1;
        if (cw <= 0 || ch <= 0) {
            out[0] = curX;
            out[1] = curY;
            out[2] = 0;
            out[3] = 0;
            return;
        }

        out[0] = (int) cx1;
        out[1] = (int) cy1;
        out[2] = (int) cw;
        out[3] = (int) ch;
    }
}
