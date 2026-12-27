package java.awt.image;

import org.mini.gl.GLMath;
import org.mini.gui.callback.GCallBack;

import javax.imageio.ImageIO;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;

public class BitmapFont {
    static final int ARR_LEN = 8;
    static final int ARR_ID = 0, ARR_X = 1, ARR_Y = 2, ARR_W = 3, ARR_H = 4, ARR_XOFFSET = 5, ARR_YOFFSET = 6, ARR_XADVANCE = 7;

    static final String TAG_CHAR_COUNT = "chars count=";
    static final String TAG_PAGE_ID = "page id=";
    static final String TAG_FILE = "file=";
    static final String TAG_ID = "id=";

    static final int EXT_HEADER_BYTES = 8;
    static final int PACK_V2_HEADER_BYTES = 12;
    static final int EXT_ENTRY_BYTES = 4;
    static final int EXT_GLYPH_SIZE = 12;
    static final int EXT_GLYPH_BYTES = 24;

    short[][] charInfo;

    BufferedImage fontShap;

    private String extPath;
    private volatile boolean extLoaded;
    private boolean standalonePack;
    private byte[] extData;
    private int extHeaderBytes = EXT_HEADER_BYTES;
    private int extCount;
    private int extGlyphSize = EXT_GLYPH_SIZE;
    private int extYOffset = 0;
    private int ascent = 10;
    private int descent = 4;

    public BitmapFont(String fntPathInJar) {
        if (fntPathInJar != null && fntPathInJar.endsWith(".bin")) {
            standalonePack = true;
            extPath = fntPathInJar;
            ensureExtLoaded();
        } else {
            if (fntPathInJar != null && fntPathInJar.endsWith(".fnt")) {
                extPath = fntPathInJar.substring(0, fntPathInJar.length() - 4) + "_ext.bin";
            }
            load(fntPathInJar);
        }
    }

    public boolean hasPackData() {
        ensureExtLoaded();
        return extData != null && extCount > 0;
    }

    private static InputStream openResource(String path) {
        if (path == null) return null;
        InputStream is = BitmapFont.class.getResourceAsStream(path);
        if (is != null) return is;
        try {
            GCallBack cb = GCallBack.getInstance();
            if (cb != null) return cb.getResourceAsStream(path);
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void load(String fntPathInJar) {
        if (fntPathInJar == null) return;
        try {
            InputStream is = openResource(fntPathInJar);
            if (is == null) return;
            BufferedReader reader = new BufferedReader(new InputStreamReader(is));
            String line;
            int index = 0;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith(TAG_ID)) {
                    charInfo[index] = new short[ARR_LEN];
                    String[] ss = line.split(" ");
                    charInfo[index][ARR_ID] = (short) Integer.parseInt(ss[0].substring(ss[0].indexOf("=") + 1));
                    charInfo[index][ARR_X] = (short) Integer.parseInt(ss[1].substring(ss[1].indexOf("=") + 1));
                    charInfo[index][ARR_Y] = (short) Integer.parseInt(ss[2].substring(ss[2].indexOf("=") + 1));
                    charInfo[index][ARR_W] = (short) Integer.parseInt(ss[3].substring(ss[3].indexOf("=") + 1));
                    charInfo[index][ARR_H] = (short) Integer.parseInt(ss[4].substring(ss[4].indexOf("=") + 1));
                    charInfo[index][ARR_XOFFSET] = (short) Integer.parseInt(ss[5].substring(ss[5].indexOf("=") + 1));
                    charInfo[index][ARR_YOFFSET] = (short) Integer.parseInt(ss[6].substring(ss[6].indexOf("=") + 1));
                    charInfo[index][ARR_XADVANCE] = (short) Integer.parseInt(ss[7].substring(ss[7].indexOf("=") + 1));
                    index++;
                } else if (line.startsWith(TAG_CHAR_COUNT)) {
                    int count = Integer.parseInt(line.substring(line.indexOf('=') + 1));
                    charInfo = new short[count][];
                } else if (line.startsWith(TAG_PAGE_ID)) {
                    int pos = line.indexOf(TAG_FILE) + TAG_FILE.length();
                    String bitmapFile = line.substring(pos);
                    bitmapFile = bitmapFile.replace("\"", "");
                    bitmapFile = fntPathInJar.substring(0, fntPathInJar.lastIndexOf('/')) + "/" + bitmapFile;
                    InputStream pngStream = openResource(bitmapFile);
                    if (pngStream != null) {
                        fontShap = ImageIO.read(pngStream);
                    }
                }
            }

        } catch (Throwable e) {
            e.printStackTrace();
        }
    }

    private void ensureExtLoaded() {
        if (extLoaded) return;
        synchronized (this) {
            if (extLoaded) return;
            try {
                if (extPath != null) {
                    InputStream is = openResource(extPath);
                    if (is != null) {
                        try {
                            byte[] raw = readAllBytes(is);
                            int[] meta = parsePackHeader(raw);
                            if (meta != null && meta[0] > 0) {
                                extData = raw;
                                extCount = meta[0];
                                extHeaderBytes = meta[1];
                                extGlyphSize = meta[2];
                                if (standalonePack && meta[3] > 0 && meta[4] > 0) {
                                    ascent = meta[3];
                                    descent = meta[4];
                                    extYOffset = meta[5];
                                }
                            }
                        } finally {
                            is.close();
                        }
                    }
                }
            } catch (Throwable ignored) {
                extData = null;
                extCount = 0;
            } finally {
                extLoaded = true;
            }
        }
    }

    private static byte[] readAllBytes(InputStream is) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream(65536);
        byte[] buf = new byte[16384];
        int n;
        while ((n = is.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /**
     * Parses a J2F1 or J2F2 binary font pack header.
     * Returns {count, headerBytes, glyphSize, ascent, descent, yOffset}, or null if invalid.
     */
    public static int[] parsePackHeader(byte[] data) {
        if (data == null || data.length < EXT_HEADER_BYTES) return null;
        if (data[0] != 'J' || data[1] != '2' || data[2] != 'F') return null;
        int count = ((data[4] & 0xff) << 24)
                | ((data[5] & 0xff) << 16)
                | ((data[6] & 0xff) << 8)
                | (data[7] & 0xff);
        if (count <= 0) return null;
        if (data[3] == '1') {
            long expected = (long) EXT_HEADER_BYTES + (long) count * (EXT_ENTRY_BYTES + EXT_GLYPH_BYTES);
            if (expected != data.length) return null;
            return new int[]{count, EXT_HEADER_BYTES, EXT_GLYPH_SIZE, 10, 4, 0};
        }
        if (data[3] == '2' && data.length >= PACK_V2_HEADER_BYTES) {
            int glyphSize = data[8] & 0xff;
            int packAscent = data[9] & 0xff;
            int packDescent = data[10] & 0xff;
            int packYOffset = (byte) data[11];
            if (glyphSize <= 0 || glyphSize > 16) return null;
            int glyphBytes = glyphSize * 2;
            long expected = (long) PACK_V2_HEADER_BYTES + (long) count * (EXT_ENTRY_BYTES + glyphBytes);
            if (expected != data.length) return null;
            return new int[]{count, PACK_V2_HEADER_BYTES, glyphSize, packAscent, packDescent, packYOffset};
        }
        return null;
    }

    public static int parseExtHeaderCount(byte[] data) {
        int[] meta = parsePackHeader(data);
        return meta != null ? meta[0] : 0;
    }

    public static int findPackIndex(byte[] data, int headerBytes, int count, char ch) {
        if (data == null || count <= 0) return -1;
        int target = ch & 0xffff;
        int low = 0;
        int high = count - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            int off = headerBytes + mid * EXT_ENTRY_BYTES;
            int midVal = ((data[off] & 0xff) << 8) | (data[off + 1] & 0xff);
            if (midVal < target) {
                low = mid + 1;
            } else if (midVal > target) {
                high = mid - 1;
            } else {
                return mid;
            }
        }
        return -1;
    }

    public static int findExtIndex(byte[] data, int count, char ch) {
        return findPackIndex(data, EXT_HEADER_BYTES, count, ch);
    }

    public static int packAdvance(byte[] data, int headerBytes, int idx) {
        return data[headerBytes + idx * EXT_ENTRY_BYTES + 2] & 0xff;
    }

    public static int extAdvance(byte[] data, int idx) {
        return packAdvance(data, EXT_HEADER_BYTES, idx);
    }

    public static int blitPackGlyph(byte[] data, int headerBytes, int count, int glyphSize, int idx,
                                    int[] dst, int imgW, int imgH,
                                    int x, int y, int rgb, int clipX, int clipY, int clipW, int clipH) {
        int advance = packAdvance(data, headerBytes, idx);
        if (dst == null || imgW <= 0 || imgH <= 0 || clipW <= 0 || clipH <= 0) {
            return advance;
        }

        long minX = clipX > 0 ? clipX : 0;
        long minY = clipY > 0 ? clipY : 0;
        long clipEndX = (long) clipX + clipW;
        long clipEndY = (long) clipY + clipH;
        long maxX = clipEndX < imgW ? clipEndX : imgW;
        long maxY = clipEndY < imgH ? clipEndY : imgH;

        long gx0 = x > minX ? x : minX;
        long gy0 = y > minY ? y : minY;
        long gx1 = (long) x + glyphSize < maxX ? (long) x + glyphSize : maxX;
        long gy1 = (long) y + glyphSize < maxY ? (long) y + glyphSize : maxY;
        if (gx0 >= gx1 || gy0 >= gy1) {
            return advance;
        }

        int glyphBytes = glyphSize * 2;
        int bitmapBase = headerBytes + count * EXT_ENTRY_BYTES + idx * glyphBytes;
        int argb = 0xff000000 | (rgb & 0x00ffffff);
        int startX = (int) gx0;
        int endX = (int) gx1;
        int startY = (int) gy0;
        int endY = (int) gy1;
        for (int py = startY; py < endY; py++) {
            int row = py - y;
            int rowOff = bitmapBase + (row << 1);
            int rowBits = ((data[rowOff] & 0xff) << 8) | (data[rowOff + 1] & 0xff);
            if (rowBits == 0) continue;
            int dstRow = py * imgW;
            for (int px = startX; px < endX; px++) {
                int col = px - x;
                if ((rowBits & (0x8000 >>> col)) != 0) {
                    dst[dstRow + px] = argb;
                }
            }
        }
        return advance;
    }

    public static int blitExtGlyph(byte[] data, int count, int idx, int[] dst, int imgW, int imgH,
                                   int x, int y, int rgb, int clipX, int clipY, int clipW, int clipH) {
        return blitPackGlyph(data, EXT_HEADER_BYTES, count, EXT_GLYPH_SIZE, idx,
                dst, imgW, imgH, x, y, rgb, clipX, clipY, clipW, clipH);
    }

    /**
     * binary search to find the char info
     *
     * @param ch
     * @return
     */
    public short[] findCharInfo(char ch) {
        short[] exact = lookupCharInfo(ch);
        if (exact != null) return exact;
        char fallback = latinFallback(ch);
        return fallback != 0 ? lookupCharInfo(fallback) : null;
    }

    private short[] lookupCharInfo(char ch) {
        if (charInfo == null || charInfo.length == 0) return null;
        int low = 0;
        int high = charInfo.length - 1;

        while (low <= high) {
            int mid = (low + high) >> 1;
            int midVal = charInfo[mid][ARR_ID] & 0xffff; //convert short to unsigned short

            if (midVal < ch)
                low = mid + 1;
            else if (midVal > ch)
                high = mid - 1;
            else
                return charInfo[mid]; // key found
        }
        return null;  // key not found.
    }

    private int lookupExtIndex(char ch) {
        ensureExtLoaded();
        return findPackIndex(extData, extHeaderBytes, extCount, ch);
    }

    private static char latinFallback(char ch) {
        switch (ch) {
            case '\u00c0': case '\u00c1': case '\u00c2': case '\u00c3': case '\u00c4': case '\u00c5': return 'A';
            case '\u00c7': return 'C';
            case '\u00c8': case '\u00c9': case '\u00ca': case '\u00cb': return 'E';
            case '\u00cc': case '\u00cd': case '\u00ce': case '\u00cf': return 'I';
            case '\u00d1': return 'N';
            case '\u00d2': case '\u00d3': case '\u00d4': case '\u00d5': case '\u00d6': return 'O';
            case '\u00d9': case '\u00da': case '\u00db': case '\u00dc': return 'U';
            case '\u00dd': return 'Y';
            case '\u00e0': case '\u00e1': case '\u00e2': case '\u00e3': case '\u00e4': case '\u00e5': return 'a';
            case '\u00e7': return 'c';
            case '\u00e8': case '\u00e9': case '\u00ea': case '\u00eb': return 'e';
            case '\u00ec': case '\u00ed': case '\u00ee': case '\u00ef': return 'i';
            case '\u00f1': return 'n';
            case '\u00f2': case '\u00f3': case '\u00f4': case '\u00f5': case '\u00f6': return 'o';
            case '\u00f9': case '\u00fa': case '\u00fb': case '\u00fc': return 'u';
            case '\u00fd': case '\u00ff': return 'y';
            default: return 0;
        }
    }

    public int charWidth(char ch) {
        if (standalonePack) {
            int extIdx = lookupExtIndex(ch);
            if (extIdx >= 0) return packAdvance(extData, extHeaderBytes, extIdx);
            char fallback = latinFallback(ch);
            if (fallback != 0) {
                extIdx = lookupExtIndex(fallback);
                if (extIdx >= 0) return packAdvance(extData, extHeaderBytes, extIdx);
            }
            return ch < 0x20 ? 0 : extGlyphSize;
        }
        short[] chinfo = lookupCharInfo(ch);
        if (chinfo != null) return chinfo[ARR_XADVANCE];
        int extIdx = lookupExtIndex(ch);
        if (extIdx >= 0) return packAdvance(extData, extHeaderBytes, extIdx);
        char fallback = latinFallback(ch);
        if (fallback != 0) {
            chinfo = lookupCharInfo(fallback);
            if (chinfo != null) return chinfo[ARR_XADVANCE];
        }
        return ch < 0x20 ? 0 : EXT_GLYPH_SIZE;
    }


    /**
     * draw char  without scale and translate
     * M00=1.0f M11=1.0f
     *
     * @param canvas
     * @param ch
     * @param x
     * @param y
     */
    public int drawChar(BufferedImage canvas, char ch, int x, int y, int rgb, int clipX, int clipY, int clipW, int clipH) {
        if (standalonePack) {
            int extIdx = lookupExtIndex(ch);
            if (extIdx < 0) {
                char fallback = latinFallback(ch);
                if (fallback != 0) {
                    extIdx = lookupExtIndex(fallback);
                }
            }
            if (extIdx >= 0) {
                return blitPackGlyph(extData, extHeaderBytes, extCount, extGlyphSize, extIdx,
                        canvas.getRasterData(), canvas.getWidth(), canvas.getHeight(),
                        x, y + extYOffset, rgb, clipX, clipY, clipW, clipH);
            }
            return ch < 0x20 ? 0 : extGlyphSize;
        }
        short[] chinfo = lookupCharInfo(ch);
        if (chinfo == null) {
            int extIdx = lookupExtIndex(ch);
            if (extIdx >= 0) {
                return blitPackGlyph(extData, extHeaderBytes, extCount, extGlyphSize, extIdx,
                        canvas.getRasterData(), canvas.getWidth(), canvas.getHeight(),
                        x, y + extYOffset, rgb, clipX, clipY, clipW, clipH);
            }
            char fallback = latinFallback(ch);
            if (fallback != 0) {
                chinfo = lookupCharInfo(fallback);
            }
        }
        if (chinfo != null && fontShap != null) {
            int cx = x + chinfo[ARR_XOFFSET];
            int cy = y + chinfo[ARR_YOFFSET];
            int cw = chinfo[ARR_W];
            int chh = chinfo[ARR_H];

            int tx1 = cx;
            int ty1 = cy;
            int rx1 = clipX;
            int ry1 = clipY;
            int tx2 = tx1 + cw;
            int ty2 = ty1 + chh;
            int rx2 = rx1 + clipW;
            int ry2 = ry1 + clipH;
            if (tx1 < rx1) tx1 = rx1;
            if (ty1 < ry1) ty1 = ry1;
            if (tx2 > rx2) tx2 = rx2;
            if (ty2 > ry2) ty2 = ry2;
            tx2 -= tx1;
            ty2 -= ty1;

            GLMath.img_draw(canvas.getData().array(), canvas.getWidth(),
                    fontShap.getData().array(), fontShap.getWidth(),
                    tx1, ty1, tx2, ty2,
                    1.0f, 0.0f, -(chinfo[ARR_X] - x) + chinfo[ARR_XOFFSET], 0.0f, 1.0f, -(chinfo[ARR_Y] - y) + chinfo[ARR_YOFFSET],
                    1.0f,
                    true, rgb
            );
            canvas.syncPixelsFromNative();
            return chinfo[ARR_XADVANCE];
        }
        return ch < 0x20 ? 0 : EXT_GLYPH_SIZE;
    }

    public int stringWidth(String str) {
        if (str == null) return 0;
        return substringWidth(str, 0, str.length());
    }

    public int substringWidth(String str, int offset, int end) {
        if (str == null) return 0;
        if (offset < 0) offset = 0;
        if (end > str.length()) end = str.length();
        int w = 0;
        for (int i = offset; i < end; i++) {
            w += charWidth(str.charAt(i));
        }
        return w;
    }

    public int charsWidth(char[] str) {
        if (str == null) return 0;
        return charsWidth(str, 0, str.length);
    }

    public int charsWidth(char[] str, int offset, int end) {
        if (str == null) return 0;
        if (offset < 0) offset = 0;
        if (end > str.length) end = str.length;
        int w = 0;
        for (int i = offset; i < end; i++) {
            w += charWidth(str[i]);
        }
        return w;
    }

    public int charHeight(char ch) {
        return getHeight();
    }

    public int getAscent() {
        return ascent;
    }

    public int getDescent() {
        return descent;
    }

    public int getHeight() {
        return ascent + descent;
    }
}
