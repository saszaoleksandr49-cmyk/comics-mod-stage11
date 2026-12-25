package dev.comics.client;

import dev.comics.core.*;
import dev.comics.core.Model.Project;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.List;

/** Слева «Общее» и проекты, справа: все проекты (с сортировкой) или страницы выбранного. */
public class ProjectsScreen extends Screen {
    private static final String[] SORTS = {"Старые → новые", "Новые → старые", "По алфавиту", "Последние правки"};
    private final Screen parent;
    private Store store;
    private Project current; // null = вкладка «Общее»
    private Store.Sort sort = Store.Sort.LAST_EDITED;
    private EditBox nameBox;
    private String message = "";
    private int leftScroll, rightScroll;

    public ProjectsScreen(Screen parent) {
        super(Component.literal("Комиксы"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        try {
            if (store == null) store = new Store(Minecraft.getInstance().gameDirectory.toPath().resolve("comics"));
        } catch (IOException e) {
            message = "Не удалось открыть папку comics: " + e.getMessage();
            button("Назад", 6, height - 26, 80, this::onClose);
            return;
        }
        if (!store.broken.isEmpty()) message = "Не прочитаны файлы: " + String.join(", ", store.broken);
        String typed = nameBox == null ? "" : nameBox.getValue();
        nameBox = new EditBox(font, 6, 22, 110, 18, Component.literal("Имя проекта"));
        nameBox.setMaxLength(40);
        nameBox.setValue(typed);
        addRenderableWidget(nameBox);
        button("+", 118, 21, 20, this::create);
        button((current == null ? "> " : "") + "Общее", 6, 46, 132, () -> select(null));

        int rows = Math.max(1, (height - 100) / 22);
        List<Project> names = store.sorted(Store.Sort.ALPHABET);
        leftScroll = Math.max(0, Math.min(leftScroll, names.size() - rows));
        for (int i = 0; i < rows && i + leftScroll < names.size(); i++) {
            Project p = names.get(i + leftScroll);
            button((p == current ? "> " : "") + p.name, 6, 70 + i * 22, 132, () -> select(p));
        }

        int x = 150, w = Math.min(260, width - x - 8);
        int count = current == null ? store.projects.size() : current.pages.size();
        rightScroll = Math.max(0, Math.min(rightScroll, count - rows));
        if (current == null) {
            button("Сортировка: " + SORTS[sort.ordinal()], x, 22, w, () -> {
                sort = Store.Sort.values()[(sort.ordinal() + 1) % 4];
                rebuildWidgets();
            });
            List<Project> list = store.sorted(sort);
            for (int i = 0; i < rows && i + rightScroll < list.size(); i++) {
                Project p = list.get(i + rightScroll);
                button(p.name + " · стр.: " + p.pages.size(), x, 46 + i * 22, w, () -> select(p));
            }
        } else {
            button("+ Новая страница", x, 22, w, () -> {
                current.pages.add(Templates.create(0));
                touch();
                rebuildWidgets();
            });
            for (int i = 0; i < rows && i + rightScroll < count; i++) {
                int page = i + rightScroll;
                button("Страница " + (page + 1), x, 46 + i * 22, w,
                        () -> minecraft.gui.setScreen(new EditorScreen(this, store, current, page)));
            }
        }
        button("Назад", 6, height - 26, 80, this::onClose);
    }

    private void button(String text, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 20).build());
    }

    private void select(Project p) {
        current = p;
        rightScroll = 0;
        rebuildWidgets();
    }

    private void create() {
        try {
            Project p = store.create(nameBox.getValue());
            if (p == null) {
                message = nameBox.getValue().isBlank() ? "Введите имя проекта" : "Проект с таким именем уже есть";
                return;
            }
            message = "";
            nameBox.setValue("");
            select(p);
        } catch (IOException e) {
            message = "Ошибка сохранения: " + e.getMessage();
        }
    }

    private void touch() {
        current.edited = System.currentTimeMillis();
        try { store.save(current); } catch (IOException e) { message = "Ошибка сохранения: " + e.getMessage(); }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx < 145) leftScroll -= (int) Math.signum(sy);
        else rightScroll -= (int) Math.signum(sy);
        rebuildWidgets();
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, 0xFF202228);
        super.extractRenderState(g, mouseX, mouseY, delta);
        g.text(font, Component.literal("Проекты"), 6, 8, 0xFFFFFFFF, false);
        g.text(font, Component.literal(message), 150, height - 20, 0xFFFF8080, false);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
