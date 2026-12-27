package java.awt;

import org.mini.gui.GGraphics;
import org.mini.gui.GObject;
import org.mini.nanovg.Nanovg;

import java.awt.geom.AffineTransform;
import java.awt.image.ImageObserver;

public abstract class Graphics {
    protected int clipX;
    protected int clipY;
    protected int clipW;
    protected int clipH;
    protected int transX, transY;
    protected final int[] clipScratch = new int[4];

    protected Color awtColor;
    protected Color backgroundColor;

    GGraphics gPeer;
    protected Font font;
    protected FontMetrics fontMetrics;

    public Graphics(GObject master, long context) {
        gPeer = new GGraphics(master, context);
    }

    public boolean drawImage(Image img, AffineTransform transform,
                             ImageObserver observer) {
        gPeer.drawImage(img.peer, (int) transform.getScaleX(), (int) transform.getScaleY(), Nanovg.NVG_ALIGN_LEFT | Nanovg.NVG_ALIGN_TOP);
        return true;
    }

    public boolean drawImage(Image img, int x, int y,
                             ImageObserver observer) {
        gPeer.drawImage(img.peer, x, y, Nanovg.NVG_ALIGN_LEFT | Nanovg.NVG_ALIGN_TOP);
        return true;
    }

    public boolean drawImage(Image img, int x, int y, int width, int height,
                             ImageObserver observer) {
        gPeer.drawImage(img.peer, x, y, width, height, Nanovg.NVG_ALIGN_LEFT | Nanovg.NVG_ALIGN_TOP);
        return true;
    }

    public void setFont(Font awtFont) {
        if (this.font != awtFont) {
            this.font = awtFont;
            this.fontMetrics = null;
        }
    }

    public Font getFont() {
        return font;
    }

    public FontMetrics getFontMetrics() {
        if (fontMetrics == null || fontMetrics.font != font) {
            fontMetrics = new FontMetrics(font);
        }
        return fontMetrics;
    }


    public void drawChars(char[] data, int offset, int length, int x, int y) {
        drawString(new String(data, offset, length), x, y);
    }

    public void drawString(String str, int x, int y) {
        x += transX;
        y += transY;
        gPeer.drawString(str, x, y, GGraphics.LEFT | GGraphics.BASELINE);
    }

    public void setColor(Color color) {
        if (color == null) return;
        awtColor = color;

        gPeer.setColor(color.getRed(), color.getGreen(), color.getBlue());
        gPeer.setAlpha(color.getAlpha());
    }

    public void drawLine(int x1, int y1, int x2, int y2) {
        x1 += transX;
        y1 += transY;
        x2 += transX;
        y2 += transY;
        gPeer.drawLine(x1, y1, x2, y2);
    }

    public void drawRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight) {
        x += transX;
        y += transY;
        gPeer.drawRoundRect(x, y, width, height, arcWidth, arcHeight);
    }

    public void drawRect(int x, int y, int w, int h) {
        x += transX;
        y += transY;
        gPeer.drawRect(x, y, w, h);
    }

    public void drawArc(int x, int y, int w, int h, int startAngle, int arcAngle) {
        x += transX;
        y += transY;
        gPeer.drawArc(x, y, w, h, startAngle, arcAngle);
    }

    public void fillArc(int x, int y, int w, int h, int startAngle, int arcAngle) {
        x += transX;
        y += transY;
        gPeer.fillArc(x, y, w, h, startAngle, arcAngle);
    }

    public void fillOval(int x, int y, int width, int height) {
        fillArc(x, y, width, height, 0, 360);
    }


    public void fillRect(int x, int y, int w, int h) {
        x += transX;
        y += transY;
        gPeer.fillRect(x, y, w, h);
    }

    public void fillRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight) {
        x += transX;
        y += transY;
        gPeer.fillRoundRect(x, y, width, height, arcWidth, arcHeight);
    }

    public void drawPolygon(int[] x, int[] y, int nPoints) {
        throw new RuntimeException("not implementation yet.");
    }

    public void fillPolygon(int[] x, int[] y, int nPoints) {
        throw new RuntimeException("not implementation yet.");
    }

    public void clearRect(int x, int y, int width, int height) {
        x += transX;
        y += transY;
        int c = gPeer.getColor();
        gPeer.setColor(backgroundColor.getRed(), backgroundColor.getGreen(), backgroundColor.getBlue());
        gPeer.fillRect(x, y, width, height);
        gPeer.setColor(c);
    }

    public void setBackground(Color color) {
        backgroundColor = color;
    }

    public Color getBackgroundColor() {
        return backgroundColor;
    }

    public synchronized void setClip(int x, int y, int w, int h) {
        int imgW = (int) getPeer().getMaster().getW();
        int imgH = (int) getPeer().getMaster().getH();
        org.mini.awt.ClipMath.setClip(x, y, w, h, transX, transY, imgW, imgH, clipScratch);
        clipX = clipScratch[0];
        clipY = clipScratch[1];
        clipW = clipScratch[2];
        clipH = clipScratch[3];
    }


    public synchronized void clipRect(int x, int y, int w, int h) {
        org.mini.awt.ClipMath.clipRect(clipX, clipY, clipW, clipH, x, y, w, h, transX, transY, clipScratch);
        clipX = clipScratch[0];
        clipY = clipScratch[1];
        clipW = clipScratch[2];
        clipH = clipScratch[3];
    }


    public int getClipX() {
        return clipX - transX;
    }

    public int getClipY() {
        return clipY - transY;
    }

    public int getClipWidth() {
        return clipW;
    }

    public int getClipHeight() {
        return clipH;
    }

    public void setClip(Rectangle clip) {
        setClip(clip.x, clip.y, clip.width, clip.height);
    }

    public void setClip(Shape clip) {
        setClip(clip.getBounds());
    }

    public Rectangle getClipBounds(Rectangle r) {
        if (r == null) r = new Rectangle();
        r.x = getClipX();
        r.y = getClipY();
        r.width = getClipWidth();
        r.height = getClipHeight();
        return r;
    }


    public Rectangle getClipBounds() {
        Rectangle r = new Rectangle();
        return getClipBounds(r);
    }

    public synchronized void translate(int x, int y) {
        transX += x;
        transY += y;
    }

    public int getTranslateX() {
        return transX;
    }

    public int getTranslateY() {
        return transY;
    }

    public Color getColor() {
        return awtColor;
    }

    public void setStroke(Stroke style) {
    }

    public Stroke getStroke() {
        return null;
    }


    protected GGraphics getPeer() {
        return gPeer;
    }

}
