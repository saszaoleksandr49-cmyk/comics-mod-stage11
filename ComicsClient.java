package dev.comics.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;

public class ComicsClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            if (screen instanceof OptionsScreen) {
                Screens.getWidgets(screen).add(Button.builder(Component.literal("Комиксы"),
                        b -> mc.gui.setScreen(new ProjectsScreen(screen))).bounds(6, 6, 70, 20).build());
            }
        });
    }
}
