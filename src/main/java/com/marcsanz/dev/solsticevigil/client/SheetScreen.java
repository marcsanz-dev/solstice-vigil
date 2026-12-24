package com.marcsanz.dev.solsticevigil.client;

import com.marcsanz.dev.solsticevigil.net.NewSheetPayload;
import com.marcsanz.dev.solsticevigil.net.OpenSheetsPayload;
import com.marcsanz.dev.solsticevigil.net.RefreshSheetsPayload;
import com.marcsanz.dev.solsticevigil.vigil.ScoreSheet;
import com.marcsanz.dev.solsticevigil.vigil.Stat;
import com.marcsanz.dev.solsticevigil.vigil.VigilMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Las hojas de estadísticas del trofeo: una por partida, con una columna por nivel y el total. */
final class SheetScreen extends Screen {
    private static final int WIDTH = 304, HEIGHT = 236, ROW = 11, COLUMN = 32, FIRST_COLUMN = 142;
    private static final int INK = 0xFF3B2A1A, FADED = 0xFF9C8766, LINE = 0x50805C30, RED = 0xFFA02818, GOLD = 0xFFA86A00;

    private OpenSheetsPayload data;
    private int age;
    private int index;

    SheetScreen(OpenSheetsPayload data) {
        super(Component.translatable("sheet.solsticevigil.title"));
        this.data = data;
        index = data.sheets().size() - 1;
        // Con una partida recién empezada interesa más la última terminada.
        if (index > 0 && data.sheets().get(index).score() == 0 && !anyPlayed(data.sheets().get(index))) index--;
    }

    static void receive(OpenSheetsPayload payload) {
        var gui = Minecraft.getInstance().gui;
        if (!payload.refresh()) {
            gui.setScreen(new SheetScreen(payload));
        } else if (gui.screen() instanceof SheetScreen open) {
            boolean ready = open.data.sheets().getLast().isComplete();
            open.data = payload;
            open.index = Math.min(open.index, payload.sheets().size() - 1);
            if (ready != payload.sheets().getLast().isComplete()) open.rebuildWidgets();
        }
    }

    /** Las cifras cambian mientras se mira: se piden cada segundo. */
    @Override
    public void tick() {
        if (++age % 20 == 0) ClientPacketDistributor.sendToServer(new RefreshSheetsPayload());
    }

    private static boolean anyPlayed(ScoreSheet sheet) {
        for (VigilMode mode : VigilMode.values()) {
            if (sheet.entry(mode).played()) return true;
        }
        return false;
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return Math.max(2, (height - HEIGHT) / 2);
    }

    private void go(int target) {
        index = Math.clamp(target, 0, data.sheets().size() - 1);
        rebuildWidgets();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isLeft() || event.isRight()) {
            go(index + (event.isRight() ? 1 : -1));
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        int left = left(), bottom = top() + HEIGHT - 24;
        Button previous = Button.builder(Component.literal("◀"), b -> go(index - 1)).bounds(left + 8, top() + 6, 18, 16).build();
        previous.active = index > 0;
        addRenderableWidget(previous);
        Button next = Button.builder(Component.literal("▶"), b -> go(index + 1)).bounds(left + WIDTH - 26, top() + 6, 18, 16).build();
        next.active = index < data.sheets().size() - 1;
        addRenderableWidget(next);
        boolean ready = data.sheets().getLast().isComplete();
        Button start = Button.builder(Component.translatable("sheet.solsticevigil.new"), b -> {
            ClientPacketDistributor.sendToServer(new NewSheetPayload());
            onClose();
        }).bounds(left + 10, bottom, 190, 18).build();
        start.active = ready;
        start.setTooltip(Tooltip.create(Component.translatable(ready ? "sheet.solsticevigil.new.hint" : "sheet.solsticevigil.new.locked")));
        addRenderableWidget(start);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(left + WIDTH - 94, bottom, 84, 18).build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        super.extractBackground(graphics);
        int left = left(), top = top();
        graphics.fill(left + 3, top + 3, left + WIDTH + 3, top + HEIGHT + 3, 0x80000000);
        graphics.fillGradient(left, top, left + WIDTH, top + HEIGHT, 0xFFF4E8CB, 0xFFE4D2A6);
        graphics.outline(left, top, WIDTH, HEIGHT, 0xFF7A5A34);
        graphics.outline(left + 2, top + 2, WIDTH - 4, HEIGHT - 4, 0x607A5A34);
    }

    private void write(GuiGraphicsExtractor graphics, Component text, int x, int y, int color) {
        graphics.text(font, text, x, y, color, false);
    }

    private void right(GuiGraphicsExtractor graphics, Component text, int x, int y, int color) {
        write(graphics, text, x - font.width(text), y, color);
    }

    /** Dónde acaba cada columna; la quinta es el total. */
    private int column(int i) {
        return left() + FIRST_COLUMN + COLUMN * i + COLUMN - 6;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        ScoreSheet sheet = data.sheets().get(index);
        int left = left(), top = top();
        Component title = Component.translatable(sheet.isComplete() ? "sheet.solsticevigil.number" : "sheet.solsticevigil.number.current", data.first() + index);
        write(graphics, title, width / 2 - font.width(title) / 2, top + 10, INK);

        // Cabecera: la pieza de cada nivel, en sombra si aún no se ha superado
        int y = top + 22;
        for (VigilMode mode : VigilMode.values()) {
            int x = column(mode.ordinal()) - 14;
            graphics.item(new ItemStack(mode.piece()), x, y);
            if (!sheet.entry(mode).won()) graphics.fill(x, y, x + 16, y + 16, 0xB0ECDDB8);
        }
        Component total = Component.translatable("sheet.solsticevigil.total");
        float scale = Math.min(1, (COLUMN - 4F) / Math.max(1, font.width(total)));
        graphics.pose().pushMatrix().translate(column(4), y + 5 + (1 - scale) * 4).scale(scale);
        write(graphics, total, -font.width(total), 0, INK);
        graphics.pose().popMatrix();
        y += 18;
        for (Stat stat : Stat.values()) {
            if (stat == Stat.WICKSNUFFER || stat == Stat.STOLEN || stat == Stat.OUT) y += 3;
            y = row(graphics, sheet, stat, y);
        }
        y += 3;
        y = attempts(graphics, sheet, y);
        y += 3;
        graphics.fill(left + 10, y - 2, left + WIDTH - 10, y - 1, INK);
        score(graphics, sheet, y + 1);
    }

    /** El nombre de una fila; si en algún idioma no cabe antes de la primera columna, se encoge. */
    private void label(GuiGraphicsExtractor graphics, Component text, int y, int color) {
        float scale = Math.min(1, (FIRST_COLUMN - 8F) / Math.max(1, font.width(text)));
        graphics.pose().pushMatrix().translate(left() + 12, y + (1 - scale) * 4).scale(scale);
        write(graphics, text, 0, 0, color);
        graphics.pose().popMatrix();
    }

    private void line(GuiGraphicsExtractor graphics, String key, int y) {
        label(graphics, Component.translatable("sheet.solsticevigil." + key), y, INK);
        graphics.fill(left() + 10, y + 9, left() + WIDTH - 10, y + 10, LINE);
    }

    private int row(GuiGraphicsExtractor graphics, ScoreSheet sheet, Stat stat, int y) {
        line(graphics, stat.name().toLowerCase(java.util.Locale.ROOT), y);
        boolean bad = stat == Stat.STOLEN || stat == Stat.OUT || stat == Stat.FROZEN;
        int total = 0;
        for (VigilMode mode : VigilMode.values()) {
            ScoreSheet.Entry entry = sheet.entry(mode);
            total += entry.count(stat);
            number(graphics, entry.played(), entry.count(stat), column(mode.ordinal()), y, bad && entry.count(stat) > 0 ? RED : INK);
        }
        number(graphics, true, total, column(4), y, bad && total > 0 ? RED : INK);
        return y + ROW;
    }

    private int attempts(GuiGraphicsExtractor graphics, ScoreSheet sheet, int y) {
        line(graphics, "attempts", y);
        int total = 0;
        for (VigilMode mode : VigilMode.values()) {
            total += sheet.entry(mode).attempts();
            number(graphics, sheet.entry(mode).played(), sheet.entry(mode).attempts(), column(mode.ordinal()), y, INK);
        }
        number(graphics, true, total, column(4), y, INK);
        return y + ROW;
    }

    private void number(GuiGraphicsExtractor graphics, boolean known, int value, int x, int y, int color) {
        right(graphics, Component.literal(known ? Integer.toString(value) : "–"), x, y, known ? color : FADED);
    }

    private void score(GuiGraphicsExtractor graphics, ScoreSheet sheet, int y) {
        label(graphics, Component.translatable("sheet.solsticevigil.score"), y, GOLD);
        for (VigilMode mode : VigilMode.values()) {
            ScoreSheet.Entry entry = sheet.entry(mode);
            number(graphics, entry.played(), entry.score(), column(mode.ordinal()), y, GOLD);
        }
        right(graphics, Component.literal(Integer.toString(sheet.score())), column(4), y, GOLD);
        int best = data.sheets().stream().filter(ScoreSheet::isComplete).mapToInt(ScoreSheet::score).max().orElse(0);
        Component record = sheet.isComplete() && sheet.score() == best && best > 0 ? Component.translatable("sheet.solsticevigil.record")
            : best > 0 ? Component.translatable("sheet.solsticevigil.record.other", best) : Component.translatable("sheet.solsticevigil.record.none");
        write(graphics, record, width / 2 - font.width(record) / 2, y + 12, best > 0 && sheet.score() == best ? RED : INK);
    }
}
