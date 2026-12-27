package java.awt;

import java.awt.image.BitmapFont;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.Map;

public class Font {

    public static final int PLAIN = 0;

    public static final int BOLD = 1;

    public static final int ITALIC = 2;

    public static final int ROMAN_BASELINE = 0;

    public static final int CENTER_BASELINE = 1;

    public static final int HANGING_BASELINE = 2;


    public static final int TRUETYPE_FONT = 0;

    public static final String DIALOG = "Dialog";
    public static final String DIALOG_INPUT = "DialogInput";
    public static final String SANS_SERIF = "SansSerif";
    public static final String SERIF = "Serif";
    public static final String MONOSPACED = "Monospaced";

    protected String name;

    protected int style;

    protected int size;

    protected float pointSize;

    private Hashtable fRequestedAttributes = new Hashtable();

    boolean createdFont = true;
    BitmapFont bitmapfont;
    static Map<String, BitmapFont> fonts = new HashMap<>();


    static final int LARGE_BITMAP_THRESHOLD = 14;
    static final String SMALL_FONT_RESOURCE = "/12txt.fnt";
    static final String LARGE_FONT_RESOURCE = "/16txt.bin";

    public Font(String name, int style, int size) {
        this.name = name;
        this.style = (style & ~0x03) == 0 ? style : 0;
        this.size = size;
        this.pointSize = size;
        bitmapfont = resolveBitmapFont(size);
        if (bitmapfont == null) throw new RuntimeException("Create font error " + name);
    }

    private static BitmapFont resolveBitmapFont(int size) {
        String key = (size >= LARGE_BITMAP_THRESHOLD) ? LARGE_FONT_RESOURCE : SMALL_FONT_RESOURCE;
        BitmapFont bf = fonts.get(key);
        if (bf != null) {
            return bf;
        }
        bf = new BitmapFont(key);
        if (LARGE_FONT_RESOURCE.equals(key) && !bf.hasPackData()) {
            BitmapFont fallback = fonts.get(SMALL_FONT_RESOURCE);
            if (fallback == null) {
                fallback = new BitmapFont(SMALL_FONT_RESOURCE);
                fonts.put(SMALL_FONT_RESOURCE, fallback);
            }
            return fallback;
        }
        fonts.put(key, bf);
        return bf;
    }

    private Font(Map attributes, boolean created) {
        this(java.awt.Font.SANS_SERIF, java.awt.Font.PLAIN, 14);
        this.createdFont = created;
        fRequestedAttributes.putAll(attributes);
    }

    public Map getAttributes() {
        return (Map) fRequestedAttributes;
    }

    public Font deriveFont(int style, float size) {
        return new Font(this.name, style, Math.round(size));
    }

    public Font deriveFont(Map attributes) {
        if (attributes == null || attributes.size() == 0) {
            return this;
        }

        Font derived = new Font(this.name, this.style, this.size);
        derived.fRequestedAttributes.putAll(this.fRequestedAttributes);
        derived.fRequestedAttributes.putAll(attributes);
        return derived;
    }

    public int getSize() {
        return size;
    }

    public BitmapFont getBitmapfont() {
        return bitmapfont;
    }
}
