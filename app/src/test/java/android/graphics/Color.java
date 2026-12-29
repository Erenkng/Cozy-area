package android.graphics;

/**
 * Birim testte Android'in renk sınıfı boş bir iskelettir; androidx'in HCT hesabı ise bu birkaç işlevi çağırır. Burada
 * telefondakiyle aynı bit işlemleri var, hesabın kendisi gerçek kalır.
 */
public final class Color {
    private Color() {}

    public static int alpha(int color) { return color >>> 24; }
    public static int red(int color) { return (color >> 16) & 0xFF; }
    public static int green(int color) { return (color >> 8) & 0xFF; }
    public static int blue(int color) { return color & 0xFF; }
    public static int rgb(int red, int green, int blue) { return argb(0xFF, red, green, blue); }
    public static int argb(int alpha, int red, int green, int blue) { return (alpha << 24) | (red << 16) | (green << 8) | blue; }
}
