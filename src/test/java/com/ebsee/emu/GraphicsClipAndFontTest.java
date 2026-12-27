package com.ebsee.emu;

import org.mini.awt.ClipMath;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BitmapFont;
import java.awt.image.BufferedImage;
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
        assertEq("col0 drawn", dst[1 * 20 + 2], 0xff112233);
        assertEq("col11 clipped out", dst[1 * 20 + 13], 0);

        // Synthetic J2F2 buffer with non-zero yOffset in header byte 11.
        byte[] syntheticV2 = new byte[12 + 1 * (4 + 32)];
        syntheticV2[0] = 'J'; syntheticV2[1] = '2'; syntheticV2[2] = 'F'; syntheticV2[3] = '2';
        syntheticV2[7] = 1;
        syntheticV2[8] = 16;
        syntheticV2[9] = 15;
        syntheticV2[10] = 5;
        syntheticV2[11] = 2;
        syntheticV2[12] = 0x00; syntheticV2[13] = 'A'; syntheticV2[14] = 9;
        int[] metaV2 = BitmapFont.parsePackHeader(syntheticV2);
        if (metaV2 == null || metaV2.length < 6) {
            throw new AssertionError("Expected 6-element J2F2 header metadata");
        }
        assertEq("v2 count", metaV2[0], 1);
        assertEq("v2 headerBytes", metaV2[1], 12);
        assertEq("v2 glyphSize", metaV2[2], 16);
        assertEq("v2 ascent", metaV2[3], 15);
        assertEq("v2 descent", metaV2[4], 5);
        assertEq("v2 yOffset", metaV2[5], 2);

        // Signed yOffset (negative) and malformed/truncated J2F2 headers.
        syntheticV2[11] = (byte) -2;
        int[] metaNeg = BitmapFont.parsePackHeader(syntheticV2);
        if (metaNeg == null) throw new AssertionError("Expected valid J2F2 header with negative yOffset");
        assertEq("v2 negative yOffset", metaNeg[5], -2);
        byte[] truncatedV2 = new byte[12 + 10];
        System.arraycopy(syntheticV2, 0, truncatedV2, 0, truncatedV2.length);
        if (BitmapFont.parsePackHeader(truncatedV2) != null) {
            throw new AssertionError("Expected null for truncated J2F2 pack");
        }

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

    private static void verifyIndependentGraphicsContexts() {
        BufferedImage img = new BufferedImage(64, 80, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g1 = img.createGraphics();
        g1.translate(5, 40);
        g1.setClip(0, 0, 20, 20);
        g1.setColor(new Color(0xff112233, true));
        g1.fillRect(1, 2, 4, 4);

        Graphics2D g2 = img.createGraphics();
        if (g1 == g2) {
            throw new AssertionError("BufferedImage.createGraphics() must return a new independent context");
        }
        Rectangle clip2 = g2.getClipBounds();
        assertEq("g2 initial clip x", clip2.x, 0);
        assertEq("g2 initial clip y", clip2.y, 0);
        assertEq("g2 initial clip w", clip2.width, 64);
        assertEq("g2 initial clip h", clip2.height, 80);

        g2.setColor(new Color(0xff445566, true));
        g2.fillRect(2, 3, 2, 2);
        // g2 must draw at unshifted (2, 3), not shifted by g1's (5, 40) translation or clipped to g1's clip.
        assertEq("g2 unshifted pixel", img.getRGB(2, 3), 0xff445566);
        assertEq("g1 shifted pixel preserved", img.getRGB(6, 42), 0xff112233);
        // g2 must also be able to draw near the bottom of the image unaffected by g1's clip/translation.
        g2.fillRect(0, 75, 10, 2);
        assertEq("g2 bottom bar pixel", img.getRGB(5, 76), 0xff445566);
    }

    private static int[] findInkBounds(BufferedImage img, int x0, int y0, int x1, int y1) {
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                if ((img.getRGB(x, y) & 0x00ffffff) != 0) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        return new int[]{minX, maxX, minY, maxY};
    }

    private static int[] findInkYBounds(BufferedImage img, int x0, int x1) {
        int[] b = findInkBounds(img, x0, 0, x1, img.getHeight());
        return new int[]{b[2], b[3]};
    }

    private static void verifyFontBaselineAndAnchors() {
        BufferedImage img = new BufferedImage(80, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        Font f = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
        g.setFont(f);
        FontMetrics fm = g.getFontMetrics();
        int ascent = fm.getAscent();
        int descent = fm.getDescent();
        int height = fm.getHeight();
        assertEq("ascent", ascent, 10);
        assertEq("descent", descent, 4);
        assertEq("height", height, 14);
        assertEq("ascent+descent=height", ascent + descent, height);

        // '\u958b' is rendered via pure-Java 12txt_ext.bin (12x12 CJK glyph).
        g.setColor(new Color(0xffffffff, true));
        // TOP anchor at Y=20 -> PlatformGraphics passes baselineY = Y + ascent.
        g.drawString("\u958b", 4, 20 + ascent);
        int[] topBounds = findInkYBounds(img, 4, 20);
        if (topBounds[0] < 20 || topBounds[1] >= 20 + 12) {
            throw new AssertionError("TOP glyph out of [20, 32): [" + topBounds[0] + ", " + topBounds[1] + "]");
        }

        // BOTTOM anchor at Y=40 -> PlatformGraphics passes baselineY = Y + ascent - height.
        // Ink must sit inside [40 - 14, 40 - 2) leaving 2px descent margin above Y=40.
        g.drawString("\u958b", 32, 40 + ascent - height);
        int[] bottomBounds = findInkYBounds(img, 32, 48);
        if (bottomBounds[0] < 40 - height || bottomBounds[1] >= 40 - 2) {
            throw new AssertionError("BOTTOM glyph out of [26, 38): [" + bottomBounds[0] + ", " + bottomBounds[1] + "]");
        }

        // Switching to a >=14pt Font on the SAME Graphics must invalidate cached FontMetrics
        // and switch to the standalone 16px J2F2 pack (/16txt.bin) with authentic metrics
        // including vertical leading (yOffset=2 -> ascent=15, descent=5, height=20).
        Font medium = new Font(Font.SANS_SERIF, Font.PLAIN, 15);
        g.setFont(medium);
        FontMetrics fmMed = g.getFontMetrics();
        assertEq("medium ascent", fmMed.getAscent(), 15);
        assertEq("medium descent", fmMed.getDescent(), 5);
        assertEq("medium height", fmMed.getHeight(), 20);
        if (fmMed.stringWidth("\u597d\u7684") < 28) {
            throw new AssertionError("Expected 16px width for CJK pair, got " + fmMed.stringWidth("\u597d\u7684"));
        }
        BufferedImage img16 = new BufferedImage(120, 80, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g16 = img16.createGraphics();
        g16.setFont(medium);
        g16.setColor(new Color(0xffffffff, true));
        // BOTTOM anchor at Y=42 (Kairosoft 20px button [20..39] with gy=+2) -> baselineY = 42 - 5 = 37
        g16.drawString("\u597d", 10, 42 + fmMed.getAscent() - fmMed.getHeight());
        int[] medBounds = findInkBounds(img16, 10, 0, 30, 64);
        // Full-width CJK left-bearing normalization must keep >=1px gap from x=10.
        if (medBounds[0] < 11) {
            throw new AssertionError("16px '好' missing left bearing (fused to x=10): minX=" + medBounds[0]);
        }
        // Must leave >=2px solid margin inside [20..39] (maxY <= 37).
        if (medBounds[2] < 23 || medBounds[3] > 37) {
            throw new AssertionError("16px BOTTOM glyph out of [23, 37]: [" + medBounds[2] + ", " + medBounds[3] + "]");
        }
        // TOP anchor at Y=10 -> baselineY = 10 + ascent; yOffset=2 keeps '返' strictly below Y=10 (>=12).
        g16.drawString("\u8fd4", 40, 10 + fmMed.getAscent());
        int[] retBounds = findInkBounds(img16, 40, 0, 60, 64);
        if (retBounds[2] < 12 || retBounds[3] > 26) {
            throw new AssertionError("16px TOP '返' out of [12, 26]: [" + retBounds[2] + ", " + retBounds[3] + "]");
        }
        // BASELINE anchor at Y=40 -> ASCII descender 'g' must extend to Y+2=42 with intact closed bottom loop.
        g16.drawString("g", 70, 40);
        int[] gBounds = findInkBounds(img16, 70, 0, 90, 64);
        if (gBounds[3] != 42) {
            throw new AssertionError("16px 'g' descender expected maxY=42, got " + gBounds[3]);
        }
        int bottomLoopPixels = 0;
        for (int x = gBounds[0]; x <= gBounds[1]; x++) {
            if ((img16.getRGB(x, gBounds[3]) & 0x00ffffff) != 0) bottomLoopPixels++;
        }
        if (bottomLoopPixels < 4) {
            throw new AssertionError("16px 'g' bottom loop clipped/broken: bottomRowPixels=" + bottomLoopPixels);
        }

        // Small-screen (screenType=0, pad=1, /12txt.fnt height=14) command bar placement:
        // barHeight = 15, barTop = 50 (divider), interior [51..64], cmdTextY = barTop + max(2, pad) = 52.
        // CJK 12x12 glyph ('\u958b' from 12txt_ext.bin) must keep >=1px gap below divider and >=1px bottom margin.
        BufferedImage barSmall = new BufferedImage(96, 65, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gs = barSmall.createGraphics();
        gs.setFont(f);
        gs.setColor(new Color(0xffffffff, true));
        int smallBarTop = 65 - (height + 1); // 50
        int smallCmdTextY = smallBarTop + Math.max(2, 1); // 52
        gs.drawString("\u958b", 10, smallCmdTextY + ascent);
        int[] smallBarInk = findInkBounds(barSmall, 10, smallBarTop + 1, 30, 65);
        if (smallBarInk[2] <= smallBarTop + 1 || smallBarInk[3] >= 64) {
            throw new AssertionError("screenType=0 CJK bar glyph fused to divider or bottom edge: ["
                    + smallBarInk[2] + ".." + smallBarInk[3] + "] in interior [" + (smallBarTop + 1) + "..64]");
        }

        // Large-screen (screenType=3, pad=3, /16txt.bin height=20) command bar placement:
        // barHeight = 23, barTop = 297 (divider), interior [298..319], cmdTextY = 300.
        // CJK "\u8fd4\u56de" ('返回') must sit symmetrically with >=4px top and bottom gaps.
        BufferedImage barLarge = new BufferedImage(120, 320, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gl = barLarge.createGraphics();
        gl.setFont(medium);
        gl.setColor(new Color(0xffffffff, true));
        int largeBarTop = 320 - (fmMed.getHeight() + 3); // 297
        int largeCmdTextY = largeBarTop + Math.max(2, 3); // 300
        gl.drawString("\u8fd4\u56de", 10, largeCmdTextY + fmMed.getAscent());
        int[] largeBarInk = findInkBounds(barLarge, 10, largeBarTop + 1, 60, 320);
        int topGap = largeBarInk[2] - (largeBarTop + 1);
        int botGap = 319 - largeBarInk[3];
        if (topGap < 4 || botGap < 4 || Math.abs(topGap - botGap) > 1) {
            throw new AssertionError("screenType=3 '返回' command bar margins asymmetric: T=" + topGap + " B=" + botGap);
        }
    }

    public static void main(String[] args) throws Exception {
        verifyClipOverflow();
        verifyExtFontBinary();
        verifyIndependentGraphicsContexts();
        verifyFontBaselineAndAnchors();
        System.out.println("GRAPHICS_CLIP_AND_FONT_VERIFIED");
    }
}
