package com.marcsanz.dev.solsticevigil.client;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.net.OpenVigilPayload;
import com.marcsanz.dev.solsticevigil.net.StartVigilPayload;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.marcsanz.dev.solsticevigil.vigil.VigilManager;
import com.marcsanz.dev.solsticevigil.vigil.VigilMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

/** Guía por páginas, con una pestaña para saltar a cualquiera. La última, si se abrió desde el Hogar, elige el nivel y empieza la Vigil. */
final class VigilScreen extends Screen {
    private static final int WIDTH = 300;
    private static final int HEIGHT = 236;
    private static VigilMode chosen = VigilMode.SNUFFERS;

    /** Cada página: título y tres consejos con su icono. */
    private record Page(String key, List<ItemLike> icons) {}

    private static final List<Page> PAGES = List.of(
        new Page("goal", List.of(Items.CLOCK, ModContent.SOLSTICE_HEARTH_ITEM, ModContent.VIGIL_BRAZIER_ITEM)),
        new Page("embers", List.of(ModContent.SOLSTICE_HEARTH_ITEM, ModContent.LIVING_EMBER, ModContent.VIGIL_BRAZIER_ITEM)),
        new Page("fuel", List.of(Items.COAL, Items.CLOCK, ModContent.LIVING_EMBER)),
        new Page("enemies", List.of()),
        new Page("others", List.of()),
        new Page("rewards", List.of()));

    /** Retrato: criatura, tamaño del dibujo y altura (en bloques) a la que mira el marco. */
    private record Portrait(Supplier<? extends EntityType<? extends LivingEntity>> type, float size, float focus) {}

    private static final Portrait SNUFFER = new Portrait(ModContent.WICKSNUFFER, 68, 0.72F);
    private static final List<Portrait> OTHERS = List.of(new Portrait(ModContent.CINDERTHIEF, 40, 0.58F),
        new Portrait(ModContent.RIMEHAULER, 20, 1.1F), new Portrait(ModContent.OLD_MOTHER_RIME, 24, 2.55F));

    private final Map<EntityType<?>, LivingEntity> models = new HashMap<>();
    private final @Nullable OpenVigilPayload data;
    private int page;

    /** Sin datos solo se enseña la guía. */
    VigilScreen(@Nullable OpenVigilPayload data) {
        super(Component.translatable("guide.solsticevigil.title"));
        this.data = data;
        if (data != null) {
            if (data.completed() != 0) page = PAGES.size();   // ya sabe jugar: directo a elegir
            // Propone el primer nivel sin superar; con todos hechos, el último que se eligió.
            for (VigilMode mode : VigilMode.values()) {
                if ((data.completed() & 1 << mode.ordinal()) == 0) {
                    chosen = mode;
                    break;
                }
            }
        }
    }

    private int pages() {
        return PAGES.size() + (data == null ? 0 : 1);
    }

    private boolean isStartPage() {
        return page >= PAGES.size();
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return Math.max(4, (height - HEIGHT) / 2);
    }

    /** Las flechas del teclado pasan de página. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isLeft() || event.isRight()) {
            go(page + (event.isRight() ? 1 : -1));
            return true;
        }
        return super.keyPressed(event);
    }

    private void go(int target) {
        page = Math.clamp(target, 0, pages() - 1);
        rebuildWidgets();
    }

    @Override
    protected void init() {
        int left = left(), top = top(), bottom = top + HEIGHT - 26;
        int tabs = pages(), tabWidth = 26, first = (width - tabs * (tabWidth + 4) + 4) / 2;
        for (int i = 0; i < tabs; i++) {
            int target = i;
            Component name = i == PAGES.size() ? Component.literal("▶") : Component.literal(Integer.toString(i + 1));
            Button tab = Button.builder(name, b -> go(target)).bounds(first + i * (tabWidth + 4), bottom - 21, tabWidth, 16).build();
            tab.setTooltip(Tooltip.create(Component.translatable("guide.solsticevigil." + (i == PAGES.size() ? "start" : PAGES.get(i).key) + ".title")));
            tab.active = i != page;
            addRenderableWidget(tab);
        }
        if (isStartPage() && data != null) {
            VigilMode[] modes = VigilMode.values();
            for (int i = 0; i < modes.length; i++) {
                VigilMode mode = modes[i];
                MutableComponent name = Component.translatable("mode.solsticevigil." + mode.getSerializedName());
                Button button = Button.builder(mode == chosen ? name.withStyle(ChatFormatting.GOLD) : name, b -> {
                    chosen = mode;
                    rebuildWidgets();
                }).bounds(left + 10 + i % 2 * 142, top + 30 + i / 2 * 24, 116, 20).build();
                boolean unlocked = VigilManager.isUnlocked(data.completed(), mode);
                button.active = unlocked && mode != chosen;
                if (!unlocked) button.setTooltip(Tooltip.create(Component.translatable("message.solsticevigil.start.locked")));
                addRenderableWidget(button);
            }
            Button start = Button.builder(Component.translatable("guide.solsticevigil.start"), b -> {
                ClientPacketDistributor.sendToServer(new StartVigilPayload(data.hearth(), chosen));
                onClose();
            }).bounds(left + 106, bottom, 184, 20).build();
            start.active = data.failure().isEmpty();
            addRenderableWidget(start);
            addRenderableWidget(Button.builder(Component.translatable("guide.solsticevigil.back"), b -> go(page - 1)).bounds(left + 10, bottom, 90, 20).build());
            return;
        }
        Button back = Button.builder(page == 0 ? Component.translatable("guide.solsticevigil.close") : Component.translatable("guide.solsticevigil.back"),
            b -> {
                if (page == 0) onClose();
                else go(page - 1);
            }).bounds(left + 10, bottom, 90, 20).build();
        addRenderableWidget(back);
        boolean last = page == pages() - 1;
        addRenderableWidget(Button.builder(last ? CommonComponents.GUI_DONE : Component.translatable("guide.solsticevigil.next"), b -> {
            if (last) onClose();
            else go(page + 1);
        }).bounds(left + WIDTH - 100, bottom, 90, 20).build());
        if (data != null) {
            addRenderableWidget(Button.builder(Component.translatable("guide.solsticevigil.skip"), b -> go(PAGES.size())).bounds(left + 105, bottom, 90, 20).build());
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        super.extractBackground(graphics);
        int left = left(), top = top();
        graphics.fillGradient(left, top, left + WIDTH, top + HEIGHT, 0xF0141A2C, 0xF00A0D18);
        graphics.outline(left, top, WIDTH, HEIGHT, 0xFFB9793A);
        graphics.fill(left + 10, top + 24, left + WIDTH - 10, top + 25, 0x80B9793A);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        int left = left(), top = top();
        String key = isStartPage() ? "start" : PAGES.get(page).key;
        graphics.centeredText(font, Component.translatable("guide.solsticevigil." + key + ".title"), width / 2, top + 10, 0xFFFFC36B);
        graphics.text(font, Component.literal(page + 1 + "/" + pages()), left + WIDTH - 28, top + 10, 0xFF8890A8);
        if (isStartPage()) {
            startPage(graphics, left, top);
            return;
        }
        if (key.equals("enemies")) {
            portrait(graphics, SNUFFER, left + 14, top + 36, 84, 144);
            for (int i = 0; i < 3; i++) {
                paragraph(graphics, Component.translatable("guide.solsticevigil.enemies." + (i + 1)), left + 108, top + 36 + i * 50, WIDTH - 120, 46, 0xFFE8EAF2);
            }
            return;
        }
        if (key.equals("others")) {
            for (int i = 0; i < OTHERS.size(); i++) {
                int y = top + 31 + i * 52;
                portrait(graphics, OTHERS.get(i), left + 12, y, 48, 49);
                graphics.text(font, OTHERS.get(i).type.get().getDescription(), left + 68, y + 1, 0xFFFFC36B);
                paragraph(graphics, Component.translatable("guide.solsticevigil.others." + (i + 1)), left + 68, y + 12, WIDTH - 78, 40, 0xFFE8EAF2);
            }
            return;
        }
        if (key.equals("rewards")) {
            rewards(graphics, left, top);
            return;
        }
        List<ItemLike> icons = PAGES.get(page).icons;
        int y = top + 33;
        for (int i = 0; i < icons.size(); i++) {
            graphics.item(new ItemStack(icons.get(i)), left + 14, y + 6);
            paragraph(graphics, Component.translatable("guide.solsticevigil." + key + "." + (i + 1)), left + 40, y, WIDTH - 54, 45, 0xFFE8EAF2);
            y += 48;
        }
    }

    /** Un párrafo que nunca pisa lo de abajo: si en algún idioma ocupa de más, se encoge. En los que se leen al revés, va a la derecha. */
    private void paragraph(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int height, int color) {
        boolean rightToLeft = Language.getInstance().isDefaultRightToLeft();
        // Las letras árabes unidas ocupan más de lo que calcula el reparto en líneas
        double room = rightToLeft ? width * 0.86 : width;
        float scale = 1;
        var lines = font.split(text, (int) room);
        while (lines.size() * 9 * scale > height + 1 && scale > 0.6F) {
            scale -= 0.05F;
            lines = font.split(text, (int) (room / scale));
        }
        graphics.pose().pushMatrix().translate(x, y).scale(scale);
        for (int i = 0; i < lines.size(); i++) {
            graphics.text(font, lines.get(i), rightToLeft ? (int) (width / scale) - font.width(lines.get(i)) : 0, i * 9, color);
        }
        graphics.pose().popMatrix();
    }

    /** Qué pieza da cada nivel y cómo se colocan en la mesa. */
    private void rewards(GuiGraphicsExtractor graphics, int left, int top) {
        ItemLike dawn = ModContent.DAWNCOAL, none = Items.AIR;
        List<ItemLike> grid = List.of(ModContent.EVERWICK, dawn, ModContent.STOLEN_SPARK, dawn, none, dawn, ModContent.GLACIER_SHARD, dawn, ModContent.FROSTHEART);
        paragraph(graphics, Component.translatable("guide.solsticevigil.rewards.1"), left + 14, top + 32, WIDTH - 28, 38, 0xFFE8EAF2);
        for (VigilMode mode : VigilMode.values()) {
            int y = top + 72 + mode.ordinal() * 20;
            graphics.item(new ItemStack(mode.piece()), left + 14, y);
            graphics.text(font, Component.translatable("mode.solsticevigil." + mode.getSerializedName()), left + 36, y + 4, 0xFFFFC36B);
        }
        int x = left + 150, y = top + 82;
        for (int i = 0; i < grid.size(); i++) {
            slot(graphics, grid.get(i), x + i % 3 * 20, y + i / 3 * 20);
        }
        graphics.text(font, Component.literal("→"), x + 68, y + 26, 0xFFFFC36B);
        slot(graphics, ModContent.FROSTHEART_TROPHY_ITEM, x + 88, y + 20);
        paragraph(graphics, Component.translatable("guide.solsticevigil.rewards.2"), left + 14, top + 156, WIDTH - 28, 29, 0xFFE8EAF2);
    }

    private static void slot(GuiGraphicsExtractor graphics, ItemLike item, int x, int y) {
        graphics.fill(x, y, x + 18, y + 18, 0xFF2C3E63);
        graphics.outline(x, y, 18, 18, 0x80B9793A);
        graphics.item(new ItemStack(item), x + 1, y + 1);
    }

    /** La criatura de verdad, en un marco, siguiendo el ratón con la mirada. */
    private void portrait(GuiGraphicsExtractor graphics, Portrait portrait, int x, int y, int width, int height) {
        graphics.fillGradient(x, y, x + width, y + height, 0xFF2C3E63, 0xFF141B2E);
        graphics.outline(x, y, width, height, 0xFFB9793A);
        if (minecraft.level == null) return;
        LivingEntity model = models.computeIfAbsent(portrait.type.get(), type -> {
            LivingEntity created = portrait.type.get().create(minecraft.level, EntitySpawnReason.EVENT);
            // No está en el mundo, pero para dibujarla necesita un número: uno que ninguna criatura real use.
            if (created != null) created.setId(-1000 - models.size());
            return created;
        });
        if (model == null || !(minecraft.getEntityRenderDispatcher().getRenderer(model).createRenderState(model, 1) instanceof LivingEntityRenderState state)) return;
        state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
        state.shadowPieces.clear();
        state.outlineColor = 0;
        state.ageInTicks = Util.getMillis() / 50F % 100_000;
        float turn = (float) Math.atan((x + width / 2F - graphics.mouseX()) / 60F), tilt = (float) Math.atan((y + height / 2F - graphics.mouseY()) / 90F);
        EntityPortraitWidget.renderEntityInInventoryFollowsAngle(graphics, x + 1, y + 1, x + width - 1, y + height - 1, portrait.size,
            portrait.focus - state.boundingBoxHeight / 2, turn, tilt, state);
    }

    private void startPage(GuiGraphicsExtractor graphics, int left, int top) {
        if (data == null) return;
        // La pieza de cada nivel: a color si ya se ha ganado, en sombra si falta
        for (VigilMode mode : VigilMode.values()) {
            int x = left + 130 + mode.ordinal() % 2 * 142, y = top + 32 + mode.ordinal() / 2 * 24;
            graphics.item(new ItemStack(mode.piece()), x, y);
            if ((data.completed() & 1 << mode.ordinal()) == 0) graphics.fill(x, y, x + 16, y + 16, 0xB0202028);
        }
        paragraph(graphics, Component.translatable("mode.solsticevigil." + chosen.getSerializedName() + ".info"), left + 14, top + 79, WIDTH - 28, 26, 0xFFB8C4E8);
        VigilHud.fuelBar(graphics, font, Component.translatable("guide.solsticevigil.start.fuel"), left + 14, top + 106, WIDTH - 28, data.fuel());
        paragraph(graphics, Component.translatable("guide.solsticevigil.start.fuel.info", (int) Balance.MAX_FUEL, Balance.COAL_WAIT_TICKS / 20), left + 14, top + 129, WIDTH - 28, 36, 0xFF9AA2B8);
        boolean ready = data.failure().isEmpty();
        boolean repeat = (data.completed() & 1 << chosen.ordinal()) != 0;
        Component state = ready ? Component.translatable(repeat ? "guide.solsticevigil.start.repeat" : "guide.solsticevigil.start.ready")
            : Component.translatable("message.solsticevigil.start." + data.failure());
        paragraph(graphics, state, left + 14, top + 166, WIDTH - 28, 22, ready ? 0xFF8CE08C : 0xFFFF8A70);
    }
}
