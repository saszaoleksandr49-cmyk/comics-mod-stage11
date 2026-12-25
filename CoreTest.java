import dev.comics.core.*;
import dev.comics.core.Geometry.Cut;
import dev.comics.core.Model.*;
import java.nio.file.Files;
import java.awt.image.BufferedImage;

public class CoreTest {
    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
        System.out.println("OK " + what);
    }

    public static void main(String[] args) throws Exception {
        Panel p = Templates.rect(0, 0, 1000, 1000);
        for (Cut c : Cut.values()) {
            Panel[] two = Geometry.cut(p, c, 500, 500, 30);
            boolean diag = c == Cut.DIAGONAL_DOWN || c == Cut.DIAGONAL_UP;
            check(two != null && two[0].pts.size() == (diag ? 3 : 4) && two[1].pts.size() == (diag ? 3 : 4), "разрез " + c);
        }
        check(Geometry.cut(p, Cut.HORIZONTAL, 0, 5000, 30) == null, "разрез мимо панели отклонён");
        int[] counts = {1, 2, 3, 2, 4, 6, 2, 4, 3, 4};
        for (int i = 0; i < counts.length; i++)
            check(Templates.create(i).panels.size() == counts[i], "шаблон " + Templates.NAMES[i]);

        var dir = Files.createTempDirectory("comics");
        Store s = new Store(dir);
        Project a = s.create("Бета");
        check(a != null && s.create(" бета ") == null && s.create("  ") == null, "имена уникальны");
        Thread.sleep(5);
        s.create("Альфа");
        check(s.sorted(Store.Sort.ALPHABET).get(0).name.equals("Альфа")
                && s.sorted(Store.Sort.OLD_FIRST).get(0) == a, "сортировка");
        check(new Store(dir).projects.size() == 2, "загрузка проектов");

        Page page = Templates.create(7);
        var img = new Renderer.Img(320, 180, new int[320 * 180]);
        for (int i = 0; i < img.argb().length; i++) img.argb()[i] = 0xFF000000 | (i % 320 * 255 / 320) << 16 | 0x80C0;
        Renderer.place(page.panels.get(0), "a", 320, 180);
        check(Store.restore(Store.snapshot(page)).panels.size() == 4, "снимок для отмены");
        long t = System.currentTimeMillis();
        int[] px = Renderer.render(page, 2482, 3840, n -> img, -1);
        System.out.println("экспорт 4K: " + (System.currentTimeMillis() - t) + " мс");
        check(px[0] == 0xFFFFFFFF, "поле страницы белое");
        int[] prev = Renderer.render(page, 640, 990, n -> img, 0);
        BufferedImage out = new BufferedImage(640, 990, BufferedImage.TYPE_INT_ARGB);
        out.setRGB(0, 0, 640, 990, prev, 0, 640);
        javax.imageio.ImageIO.write(out, "png", new java.io.File("/home/claude/preview.png"));
    }
}
