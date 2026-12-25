package dev.comics.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** Текстура из массива ARGB. */
final class Tex implements AutoCloseable {
    private static int counter;
    final int w, h;
    private final Identifier id = Identifier.fromNamespaceAndPath("comics", "dyn/" + counter++);
    private final DynamicTexture texture;

    Tex(int w, int h, int[] argb) {
        this.w = w;
        this.h = h;
        texture = new DynamicTexture(() -> "comics", new NativeImage(w, h, false));
        Minecraft.getInstance().getTextureManager().register(id, texture);
        update(argb);
    }

    void update(int[] argb) {
        NativeImage img = texture.getPixels();
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) img.setPixel(x, y, argb[y * w + x]);
        texture.upload();
    }

    void draw(GuiGraphicsExtractor g, int x, int y, int dw, int dh) {
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, dw, dh, w, h, w, h);
    }

    @Override
    public void close() {
        Minecraft.getInstance().getTextureManager().release(id);
    }
}
