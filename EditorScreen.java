package dev.comics.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import dev.comics.core.*;
import dev.comics.core.Model.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.*;

public class EditorScreen extends Screen {
    private static final int LEFT = 90, RIGHT = 100, BOTTOM = 52;
    private static final int[] COLORS = {0xFFFFFFFF, 0xFF1A1A1A, 0xFFE94F4F, 0xFFF5A623, 0xFFF8E45C,
            0xFF6CC24A, 0xFF4A90E2, 0xFF9B59B6, 0xFFF6C6D9, 0xFFBFD8E6};
    private static final int[] SIZES = {1920, 2560, 3840}; // длинная сторона

    private enum Drag { NONE, CUT, CORNER, EDGE, IMAGE, PANEL, SHOT }

    private final Screen parent;
    private final Store store;
    private final Project project;
    private int pageIndex;
    private Shots shots;
    private Tex canvas;
    private final Tex[] templateIcons = new Tex[Templates.NAMES.length];
    private final Deque<byte[]> undo = new ArrayDeque<>();
    private boolean knife, dirty = true, changed;
    private int selected = -1, size = 2, galleryScroll, templateScroll;
    private int cx, cy, cw, ch;               // холст в координатах GUI
    private Drag drag = Drag.NONE;
    private int handle;
    private double startX, startY, lastX, lastY; // в координатах страницы
    private String dragShot, message = "";

    EditorScreen(Screen parent, Store store, Project project, int pageIndex) {
        super(Component.literal("Редактор комикса"));
        this.parent = parent;
        this.store = store;
        this.project = project;
        this.pageIndex = pageIndex;
    }

    private Page page() { return project.pages.get(pageIndex); }

    @Override
    protected void init() {
        if (shots == null) shots = new Shots();
        ch = height - BOTTOM - 8;
        cw = ch * Model.PAGE_W / Model.PAGE_H;
        if (cw > width - LEFT - RIGHT - 8) {
            cw = width - LEFT - RIGHT - 8;
            ch = cw * Model.PAGE_H / Model.PAGE_W;
        }
        cx = LEFT + (width - LEFT - RIGHT - cw) / 2;
        cy = 4;
        dirty = true;

        int y = height - 46, x = 4;
        x = button(knife ? "[Нож]" : "Нож", x, y, 40, () -> { knife = true; selected = -1; });
        x = button(knife ? "Рука" : "[Рука]", x, y, 44, () -> knife = false);
        x = button("Отмена", x, y, 46, this::undo);
        x = button("<", x, y, 16, () -> turn(-1));
        x = button((pageIndex + 1) + "/" + project.pages.size(), x, y, 34, () -> {});
        x = button(">", x, y, 16, () -> turn(1));
        x = button(SIZES[size] == 3840 ? "4K" : SIZES[size] + "p", x, y, 36, () -> size = (size + 1) % SIZES.length);
        x = button("PNG", x, y, 30, this::export);
        x = button("Сохранить", x, y, 62, this::save);
        button("Назад", x, y, 40, this::onClose);
    }

    private int button(String text, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> {
            action.run();
            dirty = true;
            rebuildWidgets();
        }).bounds(x, y, w, 20).build());
        return x + w + 2;
    }

    private void remember() {
        undo.push(Store.snapshot(page()));
        if (undo.size() > 50) undo.removeLast();
        changed = true;
    }

    private void undo() {
        if (undo.isEmpty()) return;
        project.pages.set(pageIndex, Store.restore(undo.pop()));
        selected = -1;
        changed = true;
    }

    private void turn(int step) {
        int next = Math.max(0, Math.min(project.pages.size() - 1, pageIndex + step));
        if (next == pageIndex) return;
        pageIndex = next;
        selected = -1;
        undo.clear();
    }

    private boolean save() {
        if (changed) project.edited = System.currentTimeMillis();
        try {
            store.save(project);
            changed = false;
            message = "Проект сохранён";
            return true;
        } catch (IOException e) {
            message = "Ошибка: " + e.getMessage();
            return false;
        }
    }

    private void export() {
        int h = SIZES[size], w = Math.round(h * (float) Model.PAGE_W / Model.PAGE_H);
        int[] px = Renderer.render(page(), w, h, shots::get, -1);
        String stamp = new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss_SSS").format(new Date());
        Path file = shots.dir.resolve("comic_" + stamp + ".png");
        try (NativeImage img = new NativeImage(w, h, false)) {
            Files.createDirectories(shots.dir);
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) img.setPixel(x, y, px[y * w + x]);
            img.writeToFile(file);
            message = "screenshots/" + file.getFileName() + " (" + w + "×" + h + ")";
        } catch (IOException e) {
            message = "Ошибка экспорта: " + e.getMessage();
        }
    }

    // ---------- отрисовка ----------

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0xFF202228);
        drawCanvas(g);
        drawTemplates(g);
        drawGallery(g);
        for (int i = 0; i < COLORS.length; i++) {
            g.fill(4 + i * 16, height - 20, 18 + i * 16, height - 6, 0xFF808080);
            g.fill(5 + i * 16, height - 19, 17 + i * 16, height - 7, COLORS[i]);
        }
        g.text(font, Component.literal(message), 170, height - 17, 0xFFB0FFB0, false);

        if (!knife && selected >= 0 && selected < page().panels.size())
            for (double[] v : page().panels.get(selected).pts) {
                int x = sx(v[0]), y = sy(v[1]);
                g.fill(x - 3, y - 3, x + 3, y + 3, 0xFFFF2E93);
            }
        if (drag == Drag.CUT) {
            int x0 = sx(startX), y0 = sy(startY), steps = (int) Math.max(1, Math.hypot(mx - x0, my - y0));
            for (int i = 0; i <= steps; i++) {
                int x = x0 + (mx - x0) * i / steps, y = y0 + (my - y0) * i / steps;
                g.fill(x, y, x + 1, y + 1, 0xFFFF2E93);
            }
        }
        if (drag == Drag.SHOT) {
            Tex t = shots.thumb(dragShot);
            if (t != null) t.draw(g, mx - 30, my - 17, 60, 60 * t.h / t.w);
        }
        super.extractRenderState(g, mx, my, delta);
    }

    private void drawCanvas(GuiGraphicsExtractor g) {
        double scale = minecraft.getWindow().getGuiScale();
        int w = Math.max(1, (int) (cw * scale)), h = Math.max(1, (int) (ch * scale));
        boolean fresh = canvas == null || canvas.w != w || canvas.h != h;
        if (fresh || dirty) {
            int[] px = Renderer.render(page(), w, h, shots::get, knife ? -1 : selected);
            if (fresh) {
                if (canvas != null) canvas.close();
                canvas = new Tex(w, h, px);
            } else canvas.update(px);
            dirty = false;
        }
        canvas.draw(g, cx, cy, cw, ch);
    }

    private void drawTemplates(GuiGraphicsExtractor g) {
        g.fill(0, 0, LEFT, height - BOTTOM, 0xFF2C2F38);
        g.enableScissor(0, 0, LEFT, height - BOTTOM);
        for (int i = 0; i < Templates.NAMES.length; i++) {
            if (templateIcons[i] == null)
                templateIcons[i] = new Tex(80, 124, Renderer.render(Templates.create(i), 80, 124, n -> null, -1));
            int x = 5 + i % 2 * 43, y = 6 + i / 2 * 72 - templateScroll;
            templateIcons[i].draw(g, x, y, 37, 57);
            g.pose().pushMatrix();
            g.pose().translate(x, y + 59);
            g.pose().scale(0.6f, 0.6f);
            g.text(font, Component.literal(Templates.NAMES[i]), 0, 0, 0xFFCCCCCC, false);
            g.pose().popMatrix();
        }
        g.disableScissor();
    }

    private void drawGallery(GuiGraphicsExtractor g) {
        int left = width - RIGHT;
        g.fill(left, 0, width, height - BOTTOM, 0xFF2C2F38);
        if (shots.names.isEmpty())
            g.text(font, Component.literal("Нет скриншотов"), left + 6, 8, 0xFFCCCCCC, false);
        g.enableScissor(left, 0, width, height - BOTTOM);
        boolean loaded = false;
        for (int i = 0; i < shots.names.size(); i++) {
            int y = 4 + i * 56 - galleryScroll;
            if (y + 52 < 0 || y > height - BOTTOM) continue;
            String name = shots.names.get(i);
            if (!shots.hasThumb(name)) {
                if (loaded) continue; // не больше одной новой миниатюры за кадр
                loaded = true;
            }
            Tex t = shots.thumb(name);
            if (t != null) t.draw(g, left + 4, y, RIGHT - 8, 52);
        }
        g.disableScissor();
    }

    // ---------- ввод ----------

    private int sx(double px) { return cx + (int) Math.round(px * cw / Model.PAGE_W); }
    private int sy(double py) { return cy + (int) Math.round(py * ch / Model.PAGE_H); }
    private double px(double x) { return (x - cx) * Model.PAGE_W / cw; }
    private double py(double y) { return (y - cy) * Model.PAGE_H / ch; }

    private int panelAt(double x, double y) {
        for (int i = page().panels.size() - 1; i >= 0; i--)
            if (Geometry.contains(page().panels.get(i).pts, x, y)) return i;
        return -1;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        if (super.mouseClicked(event, doubleClick)) return true;

        if (y >= height - 20 && x >= 4 && x < 4 + COLORS.length * 16 && selected >= 0) {
            remember();
            page().panels.get(selected).bg = COLORS[(int) (x - 4) / 16];
            dirty = true;
            return true;
        }
        if (y >= height - BOTTOM) return false;
        if (x < LEFT) {
            int row = ((int) y - 6 + templateScroll) / 72, i = row * 2 + (x < 46 ? 0 : 1);
            if (i >= 0 && i < Templates.NAMES.length) applyTemplate(i);
            return true;
        }
        if (x >= width - RIGHT) {
            int i = ((int) y - 4 + galleryScroll) / 56;
            if (i >= 0 && i < shots.names.size()) {
                drag = Drag.SHOT;
                dragShot = shots.names.get(i);
            }
            return true;
        }

        startX = lastX = px(x);
        startY = lastY = py(y);
        if (knife) {
            drag = Drag.CUT;
            return true;
        }
        if (selected >= 0 && selected < page().panels.size()) {
            List<double[]> pts = page().panels.get(selected).pts;
            double reach = 6.0 * Model.PAGE_W / cw;
            for (int i = 0; i < pts.size(); i++) {
                double[] a = pts.get(i), b = pts.get((i + 1) % pts.size());
                if (Math.hypot(a[0] - startX, a[1] - startY) < reach) return begin(Drag.CORNER, i);
                if (Math.hypot((a[0] + b[0]) / 2 - startX, (a[1] + b[1]) / 2 - startY) < reach) return begin(Drag.EDGE, i);
            }
        }
        selected = panelAt(startX, startY);
        dirty = true;
        if (selected >= 0) {
            boolean moveImage = !page().panels.get(selected).image.isEmpty() && !event.hasShiftDown();
            begin(moveImage ? Drag.IMAGE : Drag.PANEL, 0);
        }
        return true;
    }

    private boolean begin(Drag type, int index) {
        remember();
        drag = type;
        handle = index;
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (drag == Drag.NONE) return super.mouseDragged(event, dx, dy);
        if (drag == Drag.CUT || drag == Drag.SHOT) return true;
        double x = px(event.x()), y = py(event.y()), mx = x - lastX, my = y - lastY;
        Panel p = page().panels.get(selected);
        if (drag == Drag.IMAGE) {
            p.ix += mx;
            p.iy += my;
        } else {
            List<double[]> before = p.pts.stream().map(double[]::clone).toList();
            int n = p.pts.size();
            for (int i = 0; i < n; i++) {
                boolean moves = drag == Drag.PANEL || i == handle || (drag == Drag.EDGE && i == (handle + 1) % n);
                if (!moves) continue;
                p.pts.get(i)[0] += mx;
                p.pts.get(i)[1] += my;
            }
            if (drag == Drag.PANEL) {
                p.ix += mx;
                p.iy += my;
            } else if (!Geometry.convex(p.pts) || Geometry.area(p.pts) < 4000) { // не даём вывернуть панель
                p.pts.clear();
                p.pts.addAll(before);
            }
        }
        lastX = x;
        lastY = y;
        dirty = true;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        Drag done = drag;
        drag = Drag.NONE;
        double x = px(event.x()), y = py(event.y());
        if (done == Drag.CUT) cut(x, y);
        if (done == Drag.SHOT && event.x() >= cx && event.x() < cx + cw && event.y() < cy + ch) {
            int i = panelAt(x, y);
            var img = shots.get(dragShot);
            if (i >= 0 && img != null) {
                remember();
                Renderer.place(page().panels.get(i), dragShot, img.w(), img.h());
                selected = i;
                knife = false;
                rebuildWidgets();
            }
        }
        // клик без движения не должен засорять историю отмены
        if ((done == Drag.CORNER || done == Drag.EDGE || done == Drag.IMAGE || done == Drag.PANEL)
                && x == startX && y == startY) undo.poll();
        dirty = true;
        return done != Drag.NONE || super.mouseReleased(event);
    }

    /** Направление жеста задаёт тип разреза; режется панель под серединой жеста. */
    private void cut(double x, double y) {
        double dx = x - startX, dy = y - startY;
        if (Math.hypot(dx, dy) < 40) return;
        double mx = startX + dx / 2, my = startY + dy / 2;
        int i = panelAt(mx, my);
        if (i < 0) return;
        double angle = Math.toDegrees(Math.atan2(Math.abs(dy), Math.abs(dx)));
        Geometry.Cut type = angle < 22 ? Geometry.Cut.HORIZONTAL : angle > 68 ? Geometry.Cut.VERTICAL
                : dx * dy > 0 ? Geometry.Cut.DIAGONAL_DOWN : Geometry.Cut.DIAGONAL_UP;
        Panel[] two = Geometry.cut(page().panels.get(i), type, mx, my, Model.GUTTER);
        if (two == null) return;
        remember();
        page().panels.set(i, two[0]);
        page().panels.add(i + 1, two[1]);
    }

    private void applyTemplate(int id) {
        remember();
        Page next = Templates.create(id);
        int k = 0;
        for (Panel old : page().panels) {
            var img = old.image.isEmpty() ? null : shots.get(old.image);
            if (img != null && k < next.panels.size())
                Renderer.place(next.panels.get(k++), old.image, img.w(), img.h());
        }
        project.pages.set(pageIndex, next);
        selected = -1;
        dirty = true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        if (x < LEFT) {
            int max = Math.max(0, (Templates.NAMES.length + 1) / 2 * 72 - (height - BOTTOM));
            templateScroll = Math.max(0, Math.min(max, templateScroll - (int) (sy * 24)));
        } else if (x >= width - RIGHT) {
            int max = Math.max(0, shots.names.size() * 56 - (height - BOTTOM));
            galleryScroll = Math.max(0, Math.min(max, galleryScroll - (int) (sy * 28)));
        } else if (!knife && selected >= 0 && !page().panels.get(selected).image.isEmpty()) {
            remember();
            Panel p = page().panels.get(selected);
            p.scale = Math.max(0.05, Math.min(20, p.scale * Math.pow(1.08, sy)));
            dirty = true;
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.hasControlDown() && event.key() == InputConstants.KEY_Z) undo();
        else if (event.hasControlDown() && event.key() == InputConstants.KEY_S) save();
        else if (event.key() == InputConstants.KEY_DELETE && selected >= 0) {
            remember();
            page().panels.get(selected).image = ""; // Delete убирает картинку из панели
        } else return super.keyPressed(event);
        dirty = true;
        return true;
    }

    @Override
    public void onClose() {
        if (changed && !save()) return; // не теряем работу при ошибке записи
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void removed() {
        if (canvas != null) canvas.close();
        canvas = null;
        for (int i = 0; i < templateIcons.length; i++) {
            if (templateIcons[i] != null) templateIcons[i].close();
            templateIcons[i] = null;
        }
        if (shots != null) shots.close();
        super.removed();
    }
}
