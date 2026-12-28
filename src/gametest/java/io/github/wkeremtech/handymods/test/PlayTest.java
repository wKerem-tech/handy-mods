package io.github.wkeremtech.handymods.test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;

/** Loads all mods at once and opens every screen. */
public final class PlayTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        List<String> ids;
        try {
            // The game runs in build/run/clientGameTest.
            ids = Files.readAllLines(Path.of("../../../mods.txt")).stream().filter(line -> !line.isBlank()).toList();
        } catch (java.io.IOException e) {
            throw new AssertionError("Failed: no mods.txt", e);
        }
        for (String id : ids) check(FabricLoader.getInstance().isModLoaded(id), id + " is loaded");
        context.runOnClient(mc -> {
            // The test machine has no graphics card: draw little until the world is there, or nothing is left to make it.
            mc.options.menuBackgroundBlurriness().set(0);
            mc.options.framerateLimit().set(10);
            mc.options.renderDistance().set(5);
            mc.options.simulationDistance().set(5);
        });
        List<KeyMapping> ours = context.computeOnClient(mc -> java.util.Arrays.stream(mc.options.keyMappings)
                .filter(key -> ids.stream().anyMatch(id -> key.getName().startsWith("key." + id + "."))).toList());
        Map<String, String> used = new HashMap<>();
        for (KeyMapping key : context.computeOnClient(mc -> mc.options.keyMappings)) {
            // Debug keys only count together with F3.
            if (key.isUnbound() || key.getName().startsWith("key.debug.")) continue;
            String other = used.put(key.saveString(), key.getName());
            check(other == null || !ours.contains(key), key.getName() + " has a key of its own, not that of " + other);
        }

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            context.runOnClient(mc -> {
                mc.options.menuBackgroundBlurriness().set(5);
                mc.options.framerateLimit().set(60);
            });
            world.getClientWorld().waitForChunksRender();
            world.getServer().runCommand("item replace entity @p hotbar.0 with diamond_pickaxe[damage=1550]");
            context.waitTicks(30);
            context.takeScreenshot("together");
            for (KeyMapping key : ours) {
                if (key.isUnbound() || KeyBindingHelper.getBoundKeyOf(key).getValue() > 300) continue;
                context.getInput().pressKey(key);
                context.waitTicks(4);
                Screen screen = context.computeOnClient(mc -> mc.screen);
                String mod = key.getName().split("\\.")[1].replace("-", "");
                check(screen != null && screen.getClass().getName().contains("." + mod + "."), key.getName() + " opens its own screen");
                context.setScreen(() -> null);
                context.waitTicks(2);
            }
        }
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError("Failed: " + what);
        System.out.println("PLAYTEST ok: " + what);
    }
}
