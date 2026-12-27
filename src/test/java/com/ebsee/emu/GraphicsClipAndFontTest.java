package com.ebsee.emu;

import org.mini.awt.ClipMath;

import java.awt.image.BitmapFont;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * Verifies ClipMath overflow safety (LayerManager default Integer.MAX_VALUE view
 * window under positive/negative translation) and supplemental 1-bit bitmap font
 * (12txt_ext.bin) lookup and clipped blitting on both host JDK and native miniJVM.
 */
public final class GraphicsClipAndFontTest {
    private static void assertEq(String label, int actual, int expected) {
        if (actual != expected) {
            throw new AssertionError(label + ": expected=" + expected + " actual=" + actual);
        }
    }

    private static void verifyClipOverflow() {
        int[] clip = new int[4];
        ClipMath.setClip(0, 0, 240, 320, 0, 0, 240, 320, clip);
        assertEq("init w", clip[2], 240);
        assertEq("init h", clip[3], 320);

        // Exact LayerManager.paint(g, 32, 50) scenario with default Integer.MAX_VALUE view window.
        ClipMath.clipRect(clip[0], clip[1], clip[2], clip[3], 0, 0, Integer.MAX_VALUE, Integer.MAX_VALUE, 32, 50, clip);
        assertEq("translated clip x", clip[0], 32);
        assertEq("translated clip y", clip[1], 50);
        assertEq("translated clip w", clip[2], 208);
        assertEq("translated clip h", clip[3], 270);

        // setClip with Integer.MAX_VALUE under positive translation must clamp to image bounds.
        ClipMath.setClip(0, 0, Integer.MAX_VALUE, Integer.MAX_VALUE, 32, 50, 240, 320, clip);
        assertEq("setClip max x", clip[0], 32);
        assertEq("setClip max y", clip[1], 50);
        assertEq("setClip max w", clip[2], 208);
        assertEq("setClip max h", clip[3], 270);

        // Negative translation + Integer.MAX_VALUE width must keep full canvas clip.
        ClipMath.setClip(0, 0, 240, 320, 0, 0, 240, 320, clip);
        ClipMath.clipRect(clip[0], clip[1], clip[2], clip[3], 0, 0, Integer.MAX_VALUE, Integer.MAX_VALUE, -40, -60, clip);
        assertEq("neg translated clip x", clip[0], 0);
        assertEq("neg translated clip y", clip[1], 0);
        assertEq("neg translated clip w", clip[2], 240);
        assertEq("neg translated clip h", clip[3], 320);

        // Empty clip must remain empty after subsequent clipRect.
        ClipMath.clipRect(clip[0], clip[1], clip[2], clip[3], 0, 0, 0, 100, 0, 0, clip);
        assertEq("empty clip w", clip[2], 0);
        ClipMath.clipRect(clip[0], clip[1], clip[2], clip[3], 0, 0, 240, 320, 0, 0, clip);
        assertEq("empty clip stays empty", clip[2], 0);

        // Disjoint clipRect produces empty clip.
        ClipMath.setClip(10, 10, 50, 50, 0, 0, 240, 320, clip);
        ClipMath.clipRect(clip[0], clip[1], clip[2], clip[3], 60, 10, 20, 20, 0, 0, clip);
        assertEq("disjoint clip w", clip[2], 0);

        // Extreme negative coordinates must clamp cleanly without overflow.
        ClipMath.setClip(Integer.MIN_VALUE, Integer.MIN_VALUE, 100, 100, 0, 0, 240, 320, clip);
        assertEq("min int setClip w", clip[2], 0);
    }

    private static void verifyExtFontBinary() throws Exception {
        // Synthetic J2F1 buffer: 2 glyphs ('\u958b' adv=12, '\u95dc' adv=12).
        byte[] synthetic = new byte[8 + 2 * (4 + 24)];
        synthetic[0] = 'J'; synthetic[1] = '2'; synthetic[2] = 'F'; synthetic[3] = '1';
        synthetic[7] = 2;
        synthetic[8] = (byte) 0x95; synthetic[9] = (byte) 0x8b; synthetic[10] = 12;
        synthetic[12] = (byte) 0x95; synthetic[13] = (byte) 0xdc; synthetic[14] = 12;
        int bmpBase = 8 + 2 * 4;
        synthetic[bmpBase] = (byte) 0x80;
        synthetic[bmpBase + 1] = (byte) 0x10;

        int count = BitmapFont.parseExtHeaderCount(synthetic);
        assertEq("synthetic count", count, 2);
        int idx0 = BitmapFont.findExtIndex(synthetic, count, '\u958b');
        int idx1 = BitmapFont.findExtIndex(synthetic, count, '\u95dc');
        int miss = BitmapFont.findExtIndex(synthetic, count, '\u958c');
        assertEq("idx0", idx0, 0);
        assertEq("idx1", idx1, 1);
        assertEq("miss", miss, -1);

        int[] dst = new int[20 * 20];
        int adv = BitmapFont.blitExtGlyph(synthetic, count, idx0, dst, 20, 20, 2, 1, 0x00112233, 2, 0, 8, 20);
        assertEq("blit advance", adv, 12);
        assertEq("col0 drawn", dst[5 * 20 + 2], 0xff112233);
        assertEq("col11 clipped out", dst[5 * 20 + 13], 0);

        InputStream is = GraphicsClipAndFontTest.class.getResourceAsStream("/12txt_ext.bin");
        if (is == null) {
            throw new AssertionError("Expected packaged /12txt_ext.bin on classpath");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(65536);
        byte[] buf = new byte[16384];
        int n;
        while ((n = is.read(buf)) > 0) out.write(buf, 0, n);
        is.close();
        byte[] packaged = out.toByteArray();
        int pkgCount = BitmapFont.parseExtHeaderCount(packaged);
        if (pkgCount < 10000) {
            throw new AssertionError("Expected >= 10000 supplemental glyphs in /12txt_ext.bin, got " + pkgCount);
        }
        String traditional = "\u958b\u904a\u6232\u8b80\u9032\u7db2\u95dc\u78ba\u8a8d\u60e1";
        for (int i = 0; i < traditional.length(); i++) {
            char ch = traditional.charAt(i);
            if (BitmapFont.findExtIndex(packaged, pkgCount, ch) < 0) {
                throw new AssertionError("Missing Traditional Chinese glyph U+" + Integer.toHexString(ch));
            }
        }
    }

    public static void main(String[] args) throws Exception {
        verifyClipOverflow();
        verifyExtFontBinary();
        System.out.println("GRAPHICS_CLIP_AND_FONT_VERIFIED");
    }
}
