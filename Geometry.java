package dev.comics.core;

import dev.comics.core.Model.Panel;
import java.util.ArrayList;
import java.util.List;

public final class Geometry {
    public enum Cut { HORIZONTAL, VERTICAL, DIAGONAL_DOWN, DIAGONAL_UP }

    /** {minX, minY, maxX, maxY} */
    public static double[] bounds(List<double[]> p) {
        double[] b = {1e9, 1e9, -1e9, -1e9};
        for (double[] v : p) {
            b[0] = Math.min(b[0], v[0]); b[1] = Math.min(b[1], v[1]);
            b[2] = Math.max(b[2], v[0]); b[3] = Math.max(b[3], v[1]);
        }
        return b;
    }

    public static boolean contains(List<double[]> p, double x, double y) {
        boolean in = false;
        for (int i = 0, j = p.size() - 1; i < p.size(); j = i++) {
            double[] a = p.get(i), b = p.get(j);
            if ((a[1] > y) != (b[1] > y) && x < (b[0] - a[0]) * (y - a[1]) / (b[1] - a[1]) + a[0]) in = !in;
        }
        return in;
    }

    public static double area(List<double[]> p) {
        double s = 0;
        for (int i = 0; i < p.size(); i++) {
            double[] a = p.get(i), b = p.get((i + 1) % p.size());
            s += a[0] * b[1] - b[0] * a[1];
        }
        return Math.abs(s) / 2;
    }

    public static boolean convex(List<double[]> p) {
        int sign = 0;
        for (int i = 0; i < p.size(); i++) {
            double[] a = p.get(i), b = p.get((i + 1) % p.size()), c = p.get((i + 2) % p.size());
            double z = (b[0] - a[0]) * (c[1] - b[1]) - (b[1] - a[1]) * (c[0] - b[0]);
            if (Math.abs(z) < 1e-6) continue;
            int s = z > 0 ? 1 : -1;
            if (sign != 0 && s != sign) return false;
            sign = s;
        }
        return sign != 0;
    }

    /** Отсекает многоугольник: остаётся часть, где nx*x + ny*y <= c. */
    static List<double[]> clip(List<double[]> p, double nx, double ny, double c) {
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < p.size(); i++) {
            double[] a = p.get(i), b = p.get((i + 1) % p.size());
            double da = nx * a[0] + ny * a[1] - c, db = nx * b[0] + ny * b[1] - c;
            if (da <= 1e-9) add(out, a[0], a[1]);
            if ((da < -1e-9 && db > 1e-9) || (da > 1e-9 && db < -1e-9)) {
                double t = da / (da - db);
                add(out, a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t);
            }
        }
        if (out.size() > 1) {
            double[] f = out.get(0), l = out.get(out.size() - 1);
            if (Math.hypot(f[0] - l[0], f[1] - l[1]) < 0.5) out.remove(out.size() - 1);
        }
        return out;
    }

    private static void add(List<double[]> out, double x, double y) {
        if (!out.isEmpty()) {
            double[] l = out.get(out.size() - 1);
            if (Math.hypot(x - l[0], y - l[1]) < 0.5) return;
        }
        out.add(new double[]{x, y});
    }

    /**
     * Разрез панели от края до края через точку (x, y). Диагональ идёт параллельно диагонали
     * габаритного прямоугольника и притягивается к углам, если точка рядом с ней.
     * @return две панели или null, если разрез невозможен
     */
    public static Panel[] cut(Panel src, Cut type, double x, double y, double gutter) {
        double[] b = bounds(src.pts);
        double w = b[2] - b[0], h = b[3] - b[1], nx, ny;
        if (type == Cut.HORIZONTAL) { nx = 0; ny = 1; }
        else if (type == Cut.VERTICAL) { nx = 1; ny = 0; }
        else {
            double len = Math.hypot(w, h);
            nx = h / len * (type == Cut.DIAGONAL_DOWN ? 1 : -1);
            ny = -w / len;
        }
        double c = nx * x + ny * y;
        if (type == Cut.DIAGONAL_DOWN || type == Cut.DIAGONAL_UP) {
            double mid = nx * (b[0] + w / 2) + ny * (b[1] + h / 2);
            if (Math.abs(c - mid) < 0.15 * Math.min(w, h)) c = mid;
        }
        Panel first = piece(src, clip(src.pts, nx, ny, c - gutter / 2));
        Panel second = piece(src, clip(src.pts, -nx, -ny, -c - gutter / 2));
        return first == null || second == null ? null : new Panel[]{first, second};
    }

    private static Panel piece(Panel src, List<double[]> pts) {
        if (pts.size() < 3 || area(pts) < 4000) return null;
        Panel p = new Panel();
        p.pts.addAll(pts);
        p.bg = src.bg; p.image = src.image; p.ix = src.ix; p.iy = src.iy; p.scale = src.scale;
        return p;
    }
}
