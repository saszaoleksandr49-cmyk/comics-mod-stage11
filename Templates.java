package dev.comics.core;

import dev.comics.core.Geometry.Cut;
import dev.comics.core.Model.Page;
import dev.comics.core.Model.Panel;
import java.util.List;

public final class Templates {
    public static final String[] NAMES = {"Целая", "2 полосы", "3 полосы", "2 колонки",
            "4 квадрата", "6 кадров", "Диагональ", "4 треуг.", "Герой+2", "Экшен"};

    public static Panel rect(double x0, double y0, double x1, double y1) {
        Panel p = new Panel();
        for (double[] v : new double[][]{{x0, y0}, {x1, y0}, {x1, y1}, {x0, y1}}) p.pts.add(v);
        return p;
    }

    public static Page create(int id) {
        Page page = new Page();
        List<Panel> l = page.panels;
        double x0 = Model.MARGIN, y0 = Model.MARGIN, x1 = Model.PAGE_W - x0, y1 = Model.PAGE_H - y0;
        double cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
        l.add(rect(x0, y0, x1, y1));
        switch (id) {
            case 1 -> grid(page, 1, 2);
            case 2 -> grid(page, 1, 3);
            case 3 -> grid(page, 2, 1);
            case 4 -> grid(page, 2, 2);
            case 5 -> grid(page, 2, 3);
            case 6 -> split(page, 0, Cut.DIAGONAL_UP, cx, cy);
            case 7 -> {
                split(page, 0, Cut.DIAGONAL_UP, cx, cy);
                Panel a = l.remove(1), b = l.remove(0);
                for (Panel half : new Panel[]{b, a}) {
                    Panel[] two = Geometry.cut(half, Cut.DIAGONAL_DOWN, cx, cy, Model.GUTTER);
                    if (two == null) l.add(half); else { l.add(two[0]); l.add(two[1]); }
                }
            }
            case 8 -> {
                split(page, 0, Cut.HORIZONTAL, cx, y0 + (y1 - y0) * 0.62);
                split(page, 1, Cut.VERTICAL, cx, y1 - 10);
            }
            case 9 -> {
                split(page, 0, Cut.HORIZONTAL, cx, y0 + (y1 - y0) / 3);
                split(page, 1, Cut.HORIZONTAL, cx, y0 + (y1 - y0) * 2 / 3);
                split(page, 1, Cut.DIAGONAL_UP, cx, cy);
            }
            default -> { }
        }
        return page;
    }

    private static void split(Page page, int index, Cut type, double x, double y) {
        Panel[] two = Geometry.cut(page.panels.get(index), type, x, y, Model.GUTTER);
        if (two == null) return;
        page.panels.set(index, two[0]);
        page.panels.add(index + 1, two[1]);
    }

    private static void grid(Page page, int cols, int rows) {
        page.panels.clear();
        double g = Model.GUTTER, m = Model.MARGIN;
        double w = (Model.PAGE_W - 2 * m - g * (cols - 1)) / cols, h = (Model.PAGE_H - 2 * m - g * (rows - 1)) / rows;
        for (int r = 0; r < rows; r++)
            for (int c = 0; c < cols; c++) {
                double x = m + c * (w + g), y = m + r * (h + g);
                page.panels.add(rect(x, y, x + w, y + h));
            }
    }
}
