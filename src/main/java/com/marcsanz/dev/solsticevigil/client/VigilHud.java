package com.marcsanz.dev.solsticevigil.client;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.Config;
import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.camp.Camp;
import com.marcsanz.dev.solsticevigil.net.VigilSyncPayload;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.marcsanz.dev.solsticevigil.vigil.Embers;
import com.marcsanz.dev.solsticevigil.vigil.LossCause;
import com.marcsanz.dev.solsticevigil.vigil.VigilPhase;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/** Barra superior: tiempo o cuenta de derrota, llamas de los braseros con una flecha hacia cada uno y combustible del Hogar. */
final class VigilHud {
    static final int HEIGHT = 70;
    private static final int WIDTH = 182;
    private static final Identifier FLAME_LIT = SolsticeVigil.id("hud/flame_lit");
    private static final Identifier FLAME_WEAK = SolsticeVigil.id("hud/flame_weak");
    private static final Identifier FLAME_OUT = SolsticeVigil.id("hud/flame_out");
    private static final Identifier FLAME_SEALED = SolsticeVigil.id("hud/flame_sealed");
    private static final Identifier ARROW = SolsticeVigil.id("hud/arrow");
    private static final int FLAME_STEP = 17;

    static boolean isShown() {
        return ClientVigils.current() != null && Config.showBar();
    }

    static void render(GuiGraphicsExtractor graphics) {
        var font = Minecraft.getInstance().font;
        guideHint(graphics, font);
        ClientVigils.View view = ClientVigils.current();
        if (view == null || !Config.showBar()) {
            return;
        }
        var data = view.data;
        int left = (graphics.guiWidth() - WIDTH) / 2;
        int center = graphics.guiWidth() / 2;

        boolean blink = System.currentTimeMillis() / 250 % 2 == 0;
        // Línea 1: fase y tiempo, o la cuenta de derrota
        Component title;
        int color = 0xFFFFFFFF;
        float progress = Math.clamp(view.ticksLeft / (float) data.phaseTicks(), 0, 1);
        int barColor = phaseColor(data.phase());
        if (data.lossKind() >= 0) {
            LossCause cause = LossCause.values()[data.lossKind()];
            title = Component.translatable("hud.solsticevigil.loss." + cause.key(), data.lossSeconds());
            color = blink ? 0xFFFF5040 : 0xFFFFC0B0;
            barColor = blink ? 0xFFD02A20 : 0xFF801810;
            progress = Math.clamp(data.lossSeconds() * 20F / cause.limit, 0, 1);
        } else {
            Component phase = Component.translatable("message.solsticevigil.phase." + data.phase().getSerializedName());
            int seconds = (view.ticksLeft + 19) / 20;
            title = data.phase().isEnding() ? phase
                : Component.translatable("hud.solsticevigil.time", phase, String.format("%d:%02d", seconds / 60, seconds % 60));
        }
        graphics.centeredText(font, title, center, 3, color);

        // Línea 2: barra
        graphics.fill(left - 1, 13, left + WIDTH + 1, 20, 0xC0101018);
        graphics.fill(left, 14, left + Math.round(WIDTH * progress), 19, barColor);

        // Línea 3: llamas y combustible
        List<Integer> heats = data.heats();
        for (int i = 0; i < heats.size(); i++) {
            int heat = heats.get(i);
            boolean sealed = (data.seals() & 1 << i) != 0;
            Identifier sprite = sealed ? FLAME_SEALED : heat <= 0 ? FLAME_OUT : heat <= 25 ? FLAME_WEAK : FLAME_LIT;
            graphics.blitSprite(GuiPipeline.TEXTURED, sprite, left + i * FLAME_STEP, 22, 11, 11);
            int arrow = sealed ? 0xFF7FD8FF : heat <= 0 ? (blink ? 0xFFFF4030 : 0xFFFFC0A0) : heat <= 25 ? 0xFFFFA040 : 0xB0FFFFFF;
            arrow(graphics, data.braziers().get(i), left + i * FLAME_STEP + 5.5F, 38, arrow);
        }
        fuelBar(graphics, font, Component.translatable("hud.solsticevigil.fuel"), left + 73, 22, WIDTH - 73, data.fuel());

        score(graphics, font, view.data, left - 7);
        coal(graphics, font, data.coalAt(), left + WIDTH + 5, 23);

        // Líneas 4 y 5: qué pasa y qué conviene hacer
        Advice advice = advice(data);
        if (advice != null) {
            int half = Math.max(font.width(advice.what), advice.todo == null ? 0 : font.width(advice.todo)) / 2 + 4;
            graphics.fill(center - half, 45, center + half, advice.todo == null ? 57 : 67, 0x90101018);
            graphics.centeredText(font, advice.what, center, 47, advice.urgent ? 0xFFFFA050 : 0xFFD8E4FF);
            if (advice.todo != null) graphics.centeredText(font, advice.todo, center, 57, 0xFFD8E4FF);
        }
    }

    private static java.util.@Nullable UUID scored;
    private static int lastScore, change;
    private static long changedAt;

    /** A la izquierda de la barra: los puntos de la ronda, lo último que ha sumado o restado y el total de la hoja. */
    private static void score(GuiGraphicsExtractor graphics, Font font, VigilSyncPayload data, int right) {
        int round = data.score().round();
        long now = System.currentTimeMillis();
        if (!data.vigil().equals(scored)) {
            scored = data.vigil();
            changedAt = 0;
        } else if (round != lastScore) {
            change = now - changedAt < 1500 ? change + round - lastScore : round - lastScore;
            changedAt = now;
        }
        lastScore = round;
        Component points = Component.translatable("hud.solsticevigil.score", round);
        Component below = data.score().counts() ? Component.translatable("hud.solsticevigil.score.total", data.score().total())
            : Component.translatable("hud.solsticevigil.score.repeat");
        int width = Math.max(font.width(points), font.width(below));
        graphics.fill(right - width - 6, 11, right, 37, 0x90101018);
        graphics.text(font, points, right - 3 - font.width(points), 14, round < 0 ? 0xFFFF8A70 : 0xFFFFD860);
        graphics.text(font, below, right - 3 - font.width(below), 26, 0xFFB8C4E8);
        if (now - changedAt < 2000 && change != 0) {
            Component delta = Component.literal(change > 0 ? "+" + change : Integer.toString(change));
            graphics.text(font, delta, right - 3 - font.width(delta), 40, change > 0 ? 0xFF8CE08C : 0xFFFF6A50);
        }
    }

    /** El carbón junto a la barra: con color si el Hogar admite otro; si no, tapado y con los segundos que faltan. */
    private static void coal(GuiGraphicsExtractor graphics, Font font, long coalAt, int x, int y) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        int wait = (int) Math.clamp(coalAt - level.getGameTime(), 0, Integer.MAX_VALUE);
        graphics.fill(x - 2, y - 2, x + 18, y + 18, wait > 0 ? 0xC0101018 : 0xD0687888);
        graphics.outline(x - 2, y - 2, 20, 20, wait > 0 ? 0xFF50505C : 0xFF8CE08C);
        graphics.item(new ItemStack(Items.COAL), x, y);
        if (wait > 0) {
            int covered = Math.clamp((int) Math.ceil(16.0 * wait / Balance.COAL_WAIT_TICKS), 1, 16);
            graphics.nextStratum();
            graphics.fill(x, y + 16 - covered, x + 16, y + 16, 0xB0C8D0E0);
            graphics.centeredText(font, Component.literal(Integer.toString((wait + 19) / 20)), x + 8, y + 4, 0xFFFFFFFF);
        }
    }

    /** El Hogar, cuánto combustible le queda y cuánto le cabe: número y barra, con una marca cada cuarto. */
    static void fuelBar(GuiGraphicsExtractor graphics, Font font, Component label, int x, int y, int width, int fuel) {
        int max = (int) Balance.MAX_FUEL, start = x + 20, room = width - 20;
        boolean low = fuel <= Balance.EMBER_FUEL_COST * 4, blink = System.currentTimeMillis() / 250 % 2 == 0;
        graphics.item(new ItemStack(ModContent.SOLSTICE_HEARTH_ITEM.get()), x, y + 1);
        graphics.text(font, label, start, y, 0xFFFFE0B0);
        Component amount = Component.literal(fuel + "/" + max);
        graphics.text(font, amount, x + width - font.width(amount), y, low ? 0xFFFF6A50 : fuel >= max ? 0xFF8CE08C : 0xFFFFFFFF);
        graphics.fill(start - 1, y + 10, x + width + 1, y + 18, 0xFFB9793A);
        graphics.fill(start, y + 11, x + width, y + 17, 0xFF1A1016);
        int color = low ? (blink ? 0xFFFF3A28 : 0xFFA02018) : fuel <= max / 4 ? 0xFFF0602A : 0xFFFF9A2E;
        graphics.fill(start, y + 11, start + Math.round(room * Math.clamp(fuel / (float) max, 0, 1)), y + 17, color);
        for (int i = 1; i < 4; i++) graphics.fill(start + room * i / 4, y + 11, start + room * i / 4 + 1, y + 17, 0x90000000);
    }

    /** Flecha hacia un brasero: arriba es delante de ti; a la derecha, a tu derecha. */
    private static void arrow(GuiGraphicsExtractor graphics, BlockPos brazier, float x, float y, int color) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        double dx = brazier.getX() + 0.5 - player.getX(), dz = brazier.getZ() + 0.5 - player.getZ();
        graphics.pose().pushMatrix().translate(x, y).rotate((float) (Math.atan2(-dx, dz) - Math.toRadians(player.getYRot())));
        graphics.blitSprite(GuiPipeline.TEXTURED, ARROW, -6, -6, 12, 12, color);
        graphics.pose().popMatrix();
    }

    /** Recordatorio fijo de la tecla de la guía, para quien se la saltó. */
    private static void guideHint(GuiGraphicsExtractor graphics, Font font) {
        var player = Minecraft.getInstance().player;
        if (player == null || ClientVigils.current() == null && !player.level().getBiome(player.blockPosition()).is(Camp.BIOME)) return;
        Component hint = Component.translatable("hud.solsticevigil.guide", Component.keybind("key.solsticevigil.guide"));
        int y = graphics.guiHeight() - 14;
        graphics.fill(3, y - 3, 9 + font.width(hint), y + 10, 0x80101018);
        graphics.text(font, hint, 6, y, 0xFFFFD890);
        if (ClientVigils.current() == null && ClientVigils.total >= 0) {
            Component total = Component.translatable("hud.solsticevigil.score.camp", ClientVigils.total);
            graphics.fill(3, y - 17, 9 + font.width(total), y - 4, 0x80101018);
            graphics.text(font, total, 6, y - 14, 0xFFFFD860);
        }
    }

    private record Advice(Component what, @Nullable Component todo, boolean urgent) {}

    private static Advice advice(String key, boolean urgent) {
        return new Advice(Component.translatable("hud.solsticevigil.advice." + key), null, urgent);
    }

    /** Qué conviene hacer ahora mismo, de más a menos urgente. */
    private static @Nullable Advice advice(VigilSyncPayload data) {
        var player = Minecraft.getInstance().player;
        if (player == null || data.phase().isEnding()) return null;
        int cooling = 0, out = 0, frozen = Integer.bitCount(data.seals());
        for (int i = 0; i < data.heats().size(); i++) {
            if ((data.seals() & 1 << i) != 0) continue;
            int heat = data.heats().get(i);
            if (heat <= 0) out++;
            else if (heat <= 50) cooling++;
        }
        if (Embers.isEmber(player.getMainHandItem())) {
            if (data.boss()) return advice("carry_boss", false);
            boolean full = data.heats().stream().allMatch(heat -> heat > 95);
            return advice(full ? "carry_later" : "carry", false);
        }
        if (data.fuel() < 40) return advice("fuel", true);
        if (data.boss() && out + frozen == 0) return advice("boss", true);
        if (cooling + out + frozen > 0) {
            String todo = frozen == 0 ? "ember" : out + cooling == 0 ? "pick" : "pick_ember";
            return new Advice(describe(out, frozen, cooling), Component.translatable("hud.solsticevigil.todo." + todo), out + frozen > 0);
        }
        return advice(data.phase() == VigilPhase.KINDLING ? "prepare" : "fight", false);
    }

    /** «Dos braseros se enfrían y uno está congelado»: siempre con las cantidades de este momento. */
    static Component describe(int out, int frozen, int cooling) {
        List<Component> parts = new ArrayList<>();
        addPart(parts, "out", out);
        addPart(parts, "frozen", frozen);
        addPart(parts, "cooling", cooling);
        Component text = parts.getFirst();
        for (int i = 1; i < parts.size(); i++) {
            text = Component.translatable("hud.solsticevigil.list." + (i == parts.size() - 1 ? "last" : "more"), text, parts.get(i));
        }
        return text;
    }

    private static void addPart(List<Component> parts, String state, int count) {
        if (count == 0) return;
        String number = parts.isEmpty() ? "first" : "then";
        parts.add(Component.translatable("hud.solsticevigil.braziers." + state + "." + number + "." + Math.min(count, Balance.MAX_BRAZIERS)));
    }

    private static int phaseColor(VigilPhase phase) {
        return switch (phase) {
            case KINDLING -> 0xFFFFA040;
            case DUSK -> 0xFF7A68D8;
            case MIDNIGHT -> 0xFF3458B8;
            case COLDEST_HOUR -> 0xFFA8E4F8;
            case DAYBREAK -> 0xFFFFD860;
            case EMBERS_OUT -> 0xFF505058;
        };
    }

    private VigilHud() {}
}
