package br.com.laboon.party.gui;

import br.com.laboon.bukkit.api.gui.custom.core.GuiText;
import br.com.laboon.bukkit.api.gui.custom.core.Rect;
import br.com.laboon.bukkit.api.gui.custom.core.Slots;
import br.com.laboon.bukkit.api.gui.custom.core.Sprite;
import br.com.laboon.bukkit.api.gui.custom.menu.ClickContext;
import br.com.laboon.bukkit.api.gui.custom.menu.GuiService;
import br.com.laboon.bukkit.api.gui.custom.menu.Menu;
import br.com.laboon.bukkit.api.gui.custom.menu.MenuSession;
import br.com.laboon.bukkit.api.gui.custom.menu.RenderContext;
import br.com.laboon.bukkit.api.gui.custom.menu.Widget;
import br.com.laboon.bukkit.api.gui.custom.widget.Decor;
import br.com.laboon.bukkit.api.gui.custom.widget.Paginator;
import br.com.laboon.bukkit.api.gui.custom.widget.Text;
import br.com.laboon.bukkit.api.resourcepack.TextureResourceManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Moldura dos menus do Party no mesmo layout dos cosméticos do lobby e do Battle Royale: janela cinza com a
 * aba do título, fechar e informações nos cantos, uma aba por categoria (de 2 a 6), a lista paginada 9x3 na grade de
 * slots e a paginação embaixo. As texturas são as do lobby, em {@code resourcepack/gui/party} (as mesmas posições do
 * {@code MenuKit} do lobby).
 *
 * <p>Os glifos de cada altura são reservados em {@link #create}, no onEnable, antes de o Laboon exportar o pack.
 *
 * @param <T> o que cada célula da lista mostra (um bloco, um cosmético)
 */
public final class StyledMenu<T> {

    /** Uma aba: id guardado na sessão, glifo da textura ({@code ctab_<largura>_<glifo>}) e o item com a dica. */
    public record Tab(String id, String glyph, Function<Player, ItemStack> icon) {
    }

    /** O que o menu mostra; tudo recebe o jogador que está vendo. */
    public record Spec<T>(String id, String title, Function<Player, List<String>> info, List<Tab> tabs,
                          BiFunction<Player, String, List<T>> entries, BiFunction<Player, T, ItemStack> icon,
                          BiConsumer<ClickContext, T> click) {
    }

    private static final int ROWS = 6;
    private static final int TAB_Y = -2;
    private static final int TITLE_Y = 4;
    private static final int[] TAB_WIDTHS = {48, 64, 80, 96, 112, 128, 144, 160};
    /** Largura da aba de categoria para 2, 3, 4, 5 e 6 abas (a mesma divisão do lobby). */
    private static final int[] CATEGORY_TAB_W = {79, 52, 38, 30, 25};
    private static final int PAGER_W = 28;
    private static final int PAGE_BAR_W = 96;
    private static final Rect LIST_AREA = new Rect(0, 2, 9, 3);
    private static final int PAGER_ROW = 5;
    private static final TextColor DARK = TextColor.color(0x404040);
    private static final TextColor LIGHT = TextColor.color(0xFFFFFF);
    private static final MiniMessage MINI = MiniMessage.miniMessage();

    /** Uma célula vista por um jogador (o paginador só entrega o valor ao montar o ícone). */
    private record Row<T>(T value, Player viewer) {
    }

    private final GuiService gui;
    private final TextureResourceManager textures;
    private final String namespace;
    private final NamespacedKey blankModel;
    private final Spec<T> spec;
    private final String tabsKey;
    private final String listKey;
    private Menu menu;

    private StyledMenu(Plugin plugin, GuiService gui, TextureResourceManager textures, Spec<T> spec) {
        this.gui = gui;
        this.textures = textures;
        this.spec = spec;
        this.namespace = namespace(plugin);
        this.blankModel = new NamespacedKey(gui.glyphs().namespace(), "blank");
        this.tabsKey = "party-tab:" + spec.id();
        this.listKey = "party-list:" + spec.id();
    }

    /**
     * Monta o menu e reserva os glifos.
     *
     * @return {@code null} sem o Laboon completo ou sem alguma textura (quem chama usa o menu simples)
     */
    public static <T> StyledMenu<T> create(Plugin plugin, GuiService gui, TextureResourceManager textures, Spec<T> spec) {
        if (gui == null || textures == null) return null;
        if (spec.tabs().size() < 2 || spec.tabs().size() > 6) throw new IllegalArgumentException("de 2 a 6 abas");
        try {
            StyledMenu<T> out = new StyledMenu<>(plugin, gui, textures, spec);
            out.menu = out.build();
            gui.register(out.menu);
            gui.warmUp(out.menu);
            return out;
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().warning("[Menus] " + spec.id() + " indisponível, usando o menu simples: " + e);
            return null;
        }
    }

    /** Namespace das texturas: o nome do plugin em minúsculas (o mesmo que o Laboon usa no pack). */
    public static String namespace(Plugin plugin) {
        return plugin.getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
    }

    /** Abre o menu (a aba e a página voltam para o começo). */
    public void open(Player player) {
        gui.open(player, menu);
    }

    // ------------------------------------------------------------------ tela

    private Menu build() {
        List<Widget> decor = new ArrayList<>();
        List<Widget> widgets = new ArrayList<>();
        List<Widget> texts = new ArrayList<>();

        // cantos: fechar e informações
        decor.add(Decor.of(sprite("small_close"), cellX(0) + 1, cellY(0) + 2));
        widgets.add(new Cells(Rect.cell(0, 0), s -> item(Material.BARRIER, "<red>Fechar"), s -> true, ClickContext::close));
        decor.add(Decor.of(sprite("small_info"), cellX(8) + 1, cellY(0) + 2));
        widgets.add(new Cells(Rect.cell(8, 0), s -> item(Material.BOOK, "<white>" + spec.title(),
                spec.info().apply(s.player()).toArray(String[]::new)), s -> true, null));

        // abas de categoria (linha 1), dividindo a largura como no lobby
        List<Tab> tabs = spec.tabs();
        int n = tabs.size();
        int width = CATEGORY_TAB_W[n - 2];
        int[] owner = new int[9];
        for (int c = 0; c < 9; c++) {
            int center = 7 + 18 * c + 9;
            owner[c] = Math.max(0, Math.min(n - 1, (center - 8) / (width + 2)));
        }
        for (int i = 0; i < n; i++) {
            Tab tab = tabs.get(i);
            int index = i;
            int first = -1, last = -1;
            for (int c = 0; c < 9; c++) if (owner[c] == index) { if (first < 0) first = c; last = c; }
            if (first < 0) continue;
            Sprite off = sprite("ctab_" + width + "_" + tab.glyph());
            Sprite on = sprite("ctab_" + width + "_" + tab.glyph() + "_on");
            Predicate<MenuSession> selected = s -> openTab(s).equals(tab.id());
            decor.add(Decor.dynamic(s -> safeTest(selected, s) ? on : off, 8 + i * (width + 2), cellY(1) + 2, off, on));
            widgets.add(new Cells(new Rect(first, 1, last - first + 1, 1), s -> tab.icon().apply(s.player()), s -> true, ctx -> {
                ctx.state(tabsKey, (String) null).set(tab.id());
                ctx.state("paginator:" + listKey, 0).set(0);
                ctx.refresh();
            }));
        }

        // lista 9x3 na grade de slots
        decor.add(Decor.of(sprite("slots_9x3"), cellX(0), cellY(LIST_AREA.row())));
        Paginator<Row<T>> list = new Paginator<>(listKey, LIST_AREA, s -> {
            if (s == null || s.player() == null) return List.of();
            List<Row<T>> out = new ArrayList<>();
            for (T value : spec.entries().apply(s.player(), openTab(s))) out.add(new Row<>(value, s.player()));
            return out;
        }, row -> spec.icon().apply(row.viewer(), row.value()), (ctx, row) -> spec.click().accept(ctx, row.value()));
        widgets.add(list);

        // paginação: ‹ (colunas 0-1), página no meio, › (colunas 7-8)
        Predicate<MenuSession> hasPrev = s -> list.page(s) > 0;
        Predicate<MenuSession> hasNext = s -> list.page(s) + 1 < list.pages(s);
        int y = cellY(PAGER_ROW) + 5;
        int left = cellX(0) + 1;
        int right = 176 - left - PAGER_W;
        Sprite prevOn = sprite("pager_left"), prevOff = sprite("pager_left_off");
        Sprite nextOn = sprite("pager_right"), nextOff = sprite("pager_right_off");
        decor.add(Decor.dynamic(s -> safeTest(hasPrev, s) ? prevOn : prevOff, left, y, prevOn, prevOff));
        decor.add(Decor.dynamic(s -> safeTest(hasNext, s) ? nextOn : nextOff, right, y, nextOn, nextOff));
        int barX = left + PAGER_W + 4;
        decor.add(Decor.of(sprite("page_bar"), barX, y));
        texts.add(text(barX + PAGE_BAR_W / 2, y + 2, s -> (list.page(s) + 1) + "/" + Math.max(1, list.pages(s))));
        widgets.add(new Cells(new Rect(0, PAGER_ROW, 2, 1), s -> item(Material.ARROW, "<gray>Página anterior"), hasPrev,
                ctx -> list.prev(ctx.session())));
        widgets.add(new Cells(new Rect(7, PAGER_ROW, 2, 1), s -> item(Material.ARROW, "<gray>Próxima página"), hasNext,
                ctx -> list.next(ctx.session())));

        Menu.Builder builder = Menu.builder(spec.id()).rows(ROWS);
        builder.add(Decor.of(sprite("window_" + ROWS), 0, 0));
        Sprite tab = titleTab(GuiText.width(GuiText.Style.MINI, spec.title()));
        builder.add(Decor.of(tab, 88 - tab.pixelWidth() / 2, TAB_Y));
        decor.forEach(builder::add);
        widgets.forEach(builder::add);
        texts.forEach(builder::add);
        gui.glyphs().textFont(GuiText.Style.MINI, TITLE_Y);
        builder.add(Text.mini(88, TITLE_Y, Text.Align.CENTER, GuiText.fit(GuiText.Style.MINI, spec.title(), 150), DARK));
        return builder.build();
    }

    /** Aba aberta guardada na sessão, ou a primeira. */
    private String openTab(MenuSession s) {
        String open = s == null ? null : s.<String>state(tabsKey, null).get();
        for (Tab tab : spec.tabs()) if (tab.id().equals(open)) return tab.id();
        return spec.tabs().getFirst().id();
    }

    // ------------------------------------------------------------------ itens

    public static Component mini(String text) {
        return MINI.deserialize(text).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static ItemStack item(Material material, String name, String... lore) {
        return decorate(new ItemStack(material.isItem() ? material : Material.BARRIER), name, List.of(lore), false);
    }

    public static ItemStack decorate(ItemStack base, String name, List<String> lore, boolean glow) {
        ItemStack item = base.clone();
        item.setAmount(1);
        item.editMeta(meta -> {
            meta.displayName(mini(name));
            List<Component> lines = new ArrayList<>(lore.size());
            for (String line : lore) lines.add(line.isEmpty() ? Component.empty() : mini(line));
            meta.lore(lines);
            meta.addItemFlags(ItemFlag.values());
            if (glow) meta.setEnchantmentGlintOverride(true);
        });
        return item;
    }

    private Sprite sprite(String name) {
        return textures.guiSprite(namespace, "gui/party/" + name);
    }

    /** A aba de título mais estreita em que o texto cabe (6 px de folga de cada lado). */
    private Sprite titleTab(int textWidth) {
        for (int w : TAB_WIDTHS) if (textWidth + 12 <= w) return sprite("tab_" + w);
        return sprite("tab_" + TAB_WIDTHS[TAB_WIDTHS.length - 1]);
    }

    private Text text(int x, int y, Function<MenuSession, String> value) {
        gui.glyphs().textFont(GuiText.Style.MINI, y);
        return Text.dynamic(GuiText.Style.MINI, x, y, Text.Align.CENTER, s -> {
            try {
                String v = value.apply(s);
                return GuiText.fit(GuiText.Style.MINI, v == null ? "" : v, 90);
            } catch (RuntimeException e) {
                return "";
            }
        }, s -> LIGHT);
    }

    /** Canto superior esquerdo da moldura do slot. */
    private static int cellX(int col) { return Slots.x(Slots.slot(col, 0)) - 1; }

    private static int cellY(int row) { return Slots.y(Slots.slot(0, row)) - 1; }

    private static boolean safeTest(Predicate<MenuSession> p, MenuSession s) {
        try {
            return p.test(s);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Região clicável desenhada pela textura: em todas as células vai o item com o modelo vazio do Laboon (tooltip
     * sem ícone).
     */
    private final class Cells implements Widget {
        private final Rect rect;
        private final Function<MenuSession, ItemStack> icon;
        private final Predicate<MenuSession> visible;
        private final Consumer<ClickContext> click;

        Cells(Rect rect, Function<MenuSession, ItemStack> icon, Predicate<MenuSession> visible, Consumer<ClickContext> click) {
            this.rect = rect;
            this.icon = icon;
            this.visible = visible;
            this.click = click;
        }

        @Override
        public boolean visible(MenuSession session) {
            return safeTest(visible, session);
        }

        @Override
        public void render(RenderContext ctx) {
            if (ctx.titleOnly()) {
                for (int slot : rect.slots()) ctx.claim(slot);
                return;
            }
            ItemStack stack;
            try {
                stack = icon.apply(ctx.session());
            } catch (RuntimeException e) {
                stack = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
            }
            ItemStack blank = stack.clone();
            blank.setAmount(1);
            blank.editMeta(meta -> meta.setItemModel(blankModel));
            for (int slot : rect.slots()) ctx.item(slot, blank);
        }

        @Override
        public void onClick(ClickContext ctx) {
            if (click == null) return;
            if (!ctx.session().cooldownReady(this, 150)) return;
            ctx.sound(Sound.UI_BUTTON_CLICK, 0.6f, 1f);
            click.accept(ctx);
        }
    }
}
