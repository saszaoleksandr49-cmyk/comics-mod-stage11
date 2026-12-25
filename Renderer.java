package dev.comics.core;

import dev.comics.core.Model.Page;
import dev.comics.core.Model.Panel;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/** Один растеризатор для предпросмотра и экспорта: что видно на холсте, то и в PNG. */
public final class Renderer {
    public record Img(int w, int h, int[] argb) { }

    private interface Span { void run(int y, int x0, int x1); }

    private static void scan(List<double[]> p, double s, int w, int h, Span span) {
        double[] b = Geometry.bounds(p);
        int top = Math.max(0, (int) Math.floor(b[1] * s)), bottom = Math.min(h, (int) Math.ceil(b[3] * s));
        double[] xs = new double[p.size()];
        for (int y = top; y < bottom; y++) {
            double py = (y + 0.5) / s;
            int n = 0;
            for (int i = 0, j = p.size() - 1; i < p.size(); j = i++) {
                double[] a = p.get(i), c = p.get(j);
                if ((a[1] > py) != (c[1] > py)) xs[n++] = (c[0] - a[0]) * (py - a[1]) / (c[1] - a[1]) + a[0];
            }
            Arrays.sort(xs, 0, n);
            for (int i = 0; i + 1 < n; i += 2) {
                int x0 = Math.max(0, (int) Math.round(xs[i] * s)), x1 = Math.min(w, (int) Math.round(xs[i + 1] * s));
                if (x1 > x0) span.run(y, x0, x1);
            }
        }
    }

    static int mix(int under, int over, double a) {
        int r = 0xFF000000;
        for (int sh = 0; sh <= 16; sh += 8)
            r |= (int) (((under >> sh) & 255) * (1 - a) + ((over >> sh) & 255) * a + 0.5) << sh;
        return r;
    }

    private static int sample(Img im, double x, double y) {
        x = Math.max(0, Math.min(im.w - 1, x - 0.5));
        y = Math.max(0, Math.min(im.h - 1, y - 0.5));
        int x0 = (int) x, y0 = (int) y, x1 = Math.min(x0 + 1, im.w - 1), y1 = Math.min(y0 + 1, im.h - 1);
        int top = mix(im.argb[y0 * im.w + x0], im.argb[y0 * im.w + x1], x - x0);
        int bot = mix(im.argb[y1 * im.w + x0], im.argb[y1 * im.w + x1], x - x0);
        return mix(top, bot, y - y0);
    }

    /** selected = -1 при экспорте: тогда никаких подсветок. */
    public static int[] render(Page page, int w, int h, Function<String, Img> images, int selected) {
        double s = (double) w / Model.PAGE_W;
        int[] out = new int[w * h];
        Arrays.fill(out, 0xFFFFFFFF);
        for (int i = 0; i < page.panels.size(); i++) {
            Panel p = page.panels.get(i);
            Img im = p.image.isEmpty() ? null : images.apply(p.image);
            boolean sel = i == selected;
            scan(p.pts, s, w, h, (y, x0, x1) -> {
                for (int x = x0; x < x1; x++) {
                    int color = p.bg;
                    if (im != null) {
                        double u = ((x + 0.5) / s - p.ix) / p.scale + im.w / 2.0;
                        double v = ((y + 0.5) / s - p.iy) / p.scale + im.h / 2.0;
                        if (u >= 0 && v >= 0 && u < im.w && v < im.h) color = sample(im, u, v);
                    }
                    out[y * w + x] = sel ? mix(color, 0xFFFF4FA3, 0.28) : color;
                }
            });
            for (int k = 0; k < p.pts.size(); k++)
                line(out, w, h, s, p.pts.get(k), p.pts.get((k + 1) % p.pts.size()),
                        Model.BORDER, sel ? 0xFFFF2E93 : 0xFF000000);
        }
        if (selected >= 0 && selected < page.panels.size()) cropOverlay(out, w, h, s, page.panels.get(selected), images);
        return out;
    }

    /** Жёлтым: то, что отрезано маской панели. */
    private static void cropOverlay(int[] out, int w, int h, double s, Panel p, Function<String, Img> images) {
        Img im = p.image.isEmpty() ? null : images.apply(p.image);
        if (im == null) return;
        double left = p.ix - im.w * p.scale / 2, top = p.iy - im.h * p.scale / 2;
        int x0 = (int) (left * s), y0 = (int) (top * s);
        int x1 = (int) ((left + im.w * p.scale) * s), y1 = (int) ((top + im.h * p.scale) * s);
        for (int y = Math.max(0, y0); y < Math.min(h, y1); y++)
            for (int x = Math.max(0, x0); x < Math.min(w, x1); x++) {
                double px = (x + 0.5) / s, py = (y + 0.5) / s;
                if (Geometry.contains(p.pts, px, py)) continue;
                int ghost = mix(out[y * w + x], sample(im, (px - left) / p.scale, (py - top) / p.scale), 0.3);
                boolean edge = x - x0 < 2 || y - y0 < 2 || x1 - x <= 2 || y1 - y <= 2;
                out[y * w + x] = edge ? 0xFFFFD400 : mix(ghost, 0xFFFFD400, 0.45);
            }
    }

    private static void line(int[] out, int w, int h, double s, double[] a, double[] b, double width, int color) {
        double dx = b[0] - a[0], dy = b[1] - a[1], len = Math.hypot(dx, dy);
        if (len < 0.01) return;
        double half = Math.max(width, 1.2 / s) / 2, tx = dx / len * half, ty = dy / len * half;
        List<double[]> quad = List.of(
                new double[]{a[0] - tx - ty, a[1] - ty + tx}, new double[]{b[0] + tx - ty, b[1] + ty + tx},
                new double[]{b[0] + tx + ty, b[1] + ty - tx}, new double[]{a[0] - tx + ty, a[1] - ty - tx});
        scan(quad, s, w, h, (y, x0, x1) -> Arrays.fill(out, y * w + x0, y * w + x1, color));
    }

    /** Картинка заполняет габарит панели целиком (cover). */
    public static void place(Panel p, String name, int iw, int ih) {
        double[] b = Geometry.bounds(p.pts);
        p.image = name;
        p.ix = (b[0] + b[2]) / 2;
        p.iy = (b[1] + b[3]) / 2;
        p.scale = Math.max((b[2] - b[0]) / iw, (b[3] - b[1]) / ih);
    }
}
