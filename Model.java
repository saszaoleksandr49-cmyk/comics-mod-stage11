package dev.comics.core;

import java.util.ArrayList;
import java.util.List;

public final class Model {
    public static final int PAGE_W = 1988, PAGE_H = 3075; // формат US comic, 300 dpi
    public static final int MARGIN = 70, GUTTER = 30, BORDER = 9;

    public static final class Panel {
        public final List<double[]> pts = new ArrayList<>();
        public int bg = 0xFFFFFFFF;
        public String image = "";          // имя файла из папки screenshots
        public double ix, iy, scale = 1;   // центр картинки и масштаб (в единицах страницы)
    }

    public static final class Page {
        public final List<Panel> panels = new ArrayList<>();
    }

    public static final class Project {
        public String id, name;
        public long created, edited;
        public final List<Page> pages = new ArrayList<>();
    }
}
