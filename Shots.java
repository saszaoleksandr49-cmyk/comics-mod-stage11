package dev.comics.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.comics.core.Renderer.Img;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/** Скриншоты игры: список, кэш декодированных картинок и миниатюр. */
final class Shots implements AutoCloseable {
    final Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots");
    final List<String> names = new ArrayList<>();
    private final Map<String, Img> full = new LinkedHashMap<>(16, 0.75f, true) {
        protected boolean removeEldestEntry(Map.Entry<String, Img> e) { return size() > 24; }
    };
    private final Map<String, Tex> thumbs = new HashMap<>();

    Shots() {
        if (!Files.isDirectory(dir)) return;
        try (Stream<Path> files = Files.list(dir)) {
            files.map(f -> f.getFileName().toString())
                    .filter(n -> n.endsWith(".png") && !n.startsWith("comic_"))
                    .sorted(Comparator.reverseOrder()).forEach(names::add);
        } catch (IOException ignored) { }
    }

    Img get(String name) {
        if (full.containsKey(name)) return full.get(name);
        Img img = null;
        try (InputStream in = Files.newInputStream(dir.resolve(name)); NativeImage n = NativeImage.read(in)) {
            int[] px = new int[n.getWidth() * n.getHeight()];
            for (int y = 0; y < n.getHeight(); y++)
                for (int x = 0; x < n.getWidth(); x++) px[y * n.getWidth() + x] = n.getPixel(x, y) | 0xFF000000;
            img = new Img(n.getWidth(), n.getHeight(), px);
        } catch (IOException ignored) { } // файл удалён или повреждён: панель останется пустой
        full.put(name, img);
        return img;
    }

    Tex thumb(String name) {
        if (thumbs.containsKey(name)) return thumbs.get(name);
        Img src = get(name);
        Tex t = null;
        if (src != null) {
            int w = 160, h = Math.max(1, src.h() * w / src.w());
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) px[y * w + x] = src.argb()[y * src.h() / h * src.w() + x * src.w() / w];
            t = new Tex(w, h, px);
        }
        thumbs.put(name, t);
        return t;
    }

    boolean hasThumb(String name) { return thumbs.containsKey(name); }

    @Override
    public void close() {
        thumbs.values().forEach(t -> { if (t != null) t.close(); });
        thumbs.clear();
    }
}
