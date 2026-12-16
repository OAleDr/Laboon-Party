package br.com.laboon.party.gui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Toda textura que os menus pedem está no jar e listada em resourcepack/files.txt (senão o menu cai para o chat). */
class MenuTexturesTest {

    private static final int[] CATEGORY_TAB_W = {79, 52, 38, 30, 25};
    private static final String[] GLYPHS = {"all", "skull", "leaf", "gem"};
    private static final int[] TAB_W = {48, 64, 80, 96, 112, 128, 144, 160};

    @Test
    void everySpriteIsPackaged() throws IOException {
        Set<String> listed = new HashSet<>();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("resourcepack/files.txt")) {
            assertNotNull(in, "files.txt");
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) if (!l.isBlank()) listed.add(l.trim());
        }
        List<String> need = new ArrayList<>(List.of("small_close", "small_info", "slots_9x3", "page_bar", "window_6",
                "pager_left", "pager_left_off", "pager_right", "pager_right_off"));
        for (int w : TAB_W) need.add("tab_" + w);
        for (int w : CATEGORY_TAB_W) for (String g : GLYPHS) { need.add("ctab_" + w + "_" + g); need.add("ctab_" + w + "_" + g + "_on"); }
        for (String n : need) {
            String path = "resourcepack/gui/party/" + n + ".png";
            assertTrue(listed.contains(path), "fora do files.txt: " + path);
            assertNotNull(getClass().getClassLoader().getResource(path), "fora do jar: " + path);
        }
    }
}
