package com.blankslate;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;

/** 16x16 pixel editor. Accepting saves the texture; after the last one the resources reload. */
public class DrawScreen extends Screen {
    private static final int[] PALETTE = {
            0xFF000000, 0xFF555555, 0xFFAAAAAA, 0xFFFFFFFF, 0xFF7F4F24, 0xFF5C3A1E, 0xFF8B5A2B, 0xFFB07A45,
            0xFF3F7F1F, 0xFF5BA02E, 0xFF7FC04A, 0xFF1F5F2F, 0xFF808080, 0xFF6B6B6B, 0xFF3D3D3D, 0xFF9C9C9C,
            0xFFC03030, 0xFFE08030, 0xFFE0D040, 0xFF3070C0, 0xFF40A0E0, 0xFF8040C0, 0xFFD070B0, 0xFFD8C08A
    };
    private static final int SWATCH = 16;

    private enum Tool { PENCIL, FILL, ERASER }

    private final List<Identifier> queue;
    private int index = 0;
    private boolean savedAny = false;
    private final int[] px = new int[256];
    private int color = 0xFF000000;
    private Tool tool = Tool.PENCIL;

    private int cell, cx, cy, panelX;
    private Channel r, g, b;
    private Button toolButton;

    public DrawScreen(List<Identifier> queue) {
        super(Component.literal("Draw a texture"));
        this.queue = queue;
        Arrays.fill(px, 0xFFFFFFFF);
    }

    @Override
    protected void init() {
        cell = Math.max(6, Math.min(16, (height - 80) / 16));
        int canvasW = cell * 16;
        cx = (width - (canvasW + 16 + SWATCH * 8)) / 2;
        cy = 40;
        panelX = cx + canvasW + 16;
        int w = SWATCH * 8;

        r = addRenderableWidget(new Channel(panelX, cy + 56, w, "R", 16, color));
        g = addRenderableWidget(new Channel(panelX, cy + 76, w, "G", 8, color));
        b = addRenderableWidget(new Channel(panelX, cy + 96, w, "B", 0, color));

        toolButton = addRenderableWidget(Button.builder(toolLabel(), btn -> {
            tool = Tool.values()[(tool.ordinal() + 1) % Tool.values().length];
            btn.setMessage(toolLabel());
        }).bounds(panelX + 26, cy + 120, w - 26, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Clear"), btn -> Arrays.fill(px, 0xFFFFFFFF))
                .bounds(panelX, cy + 144, w, 20).build());

        addRenderableWidget(Button.builder(Component.literal("OK"), btn -> accept())
                .bounds(width / 2 - 102, height - 28, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Skip (stay white)"), btn -> skip())
                .bounds(width / 2 + 2, height - 28, 100, 20).build());
    }

    private Component toolLabel() {
        return Component.literal("Tool: " + switch (tool) {
            case PENCIL -> "Pencil";
            case FILL -> "Fill";
            case ERASER -> "Eraser";
        });
    }

    private void syncSliders() {
        r.sync(); g.sync(); b.sync();
    }

    // ---- flow ----
    private void accept() {
        TextureStore.submit(queue.get(index), px.clone());
        savedAny = true;
        next();
    }

    private void skip() {
        Prompts.SKIPPED_TEXTURES.add(queue.get(index));
        next();
    }

    private void next() {
        index++;
        if (index >= queue.size()) finish();
        else Arrays.fill(px, 0xFFFFFFFF);
    }

    private void finish() {
        minecraft.gui.setScreen(null);
        if (savedAny) TextureStore.requestReload(2); // rebuilds the block atlas with the new drawings
    }

    @Override
    public void onClose() {
        for (int i = index; i < queue.size(); i++) Prompts.SKIPPED_TEXTURES.add(queue.get(i));
        finish();
    }

    // ---- input ----
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double mx = event.x(), my = event.y();
        if (paintAt(mx, my, event.button(), true)) return true;
        int i = paletteIndex(mx, my);
        if (i >= 0) {
            color = PALETTE[i];
            if (tool == Tool.ERASER) tool = Tool.PENCIL;
            toolButton.setMessage(toolLabel());
            syncSliders();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (super.mouseDragged(event, dx, dy)) return true;
        return paintAt(event.x(), event.y(), event.button(), false);
    }

    private boolean paintAt(double mx, double my, int button, boolean click) {
        int gx = (int) Math.floor((mx - cx) / cell);
        int gy = (int) Math.floor((my - cy) / cell);
        if (gx < 0 || gy < 0 || gx > 15 || gy > 15) return false;
        int i = gy * 16 + gx;
        if (button == InputConstants.MOUSE_BUTTON_RIGHT) { // right click = eyedropper
            if ((px[i] >>> 24) != 0) { color = px[i]; syncSliders(); }
            return true;
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        switch (tool) {
            case PENCIL -> px[i] = color;
            case ERASER -> px[i] = 0;
            case FILL -> { if (click) floodFill(gx, gy, color); }
        }
        return true;
    }

    private void floodFill(int x, int y, int newColor) {
        int target = px[y * 16 + x];
        if (target == newColor) return;
        ArrayDeque<int[]> stack = new ArrayDeque<>();
        stack.push(new int[]{x, y});
        while (!stack.isEmpty()) {
            int[] p = stack.pop();
            if (p[0] < 0 || p[1] < 0 || p[0] > 15 || p[1] > 15) continue;
            int i = p[1] * 16 + p[0];
            if (px[i] != target) continue;
            px[i] = newColor;
            stack.push(new int[]{p[0] + 1, p[1]});
            stack.push(new int[]{p[0] - 1, p[1]});
            stack.push(new int[]{p[0], p[1] + 1});
            stack.push(new int[]{p[0], p[1] - 1});
        }
    }

    private int paletteIndex(double mx, double my) {
        int col = (int) Math.floor((mx - panelX) / SWATCH);
        int row = (int) Math.floor((my - cy) / SWATCH);
        if (col < 0 || col > 7 || row < 0 || row > 2) return -1;
        return row * 8 + col;
    }

    // ---- drawing (retained mode: we "extract" what to draw) ----
    @Override
    public void extractRenderState(GuiGraphicsExtractor gfx) {
        int mouseX = gfx.mouseX();
        int mouseY = gfx.mouseY();
        float partialTick = gfx.partialTicks();
        super.extractRenderState(gfx); // background + widgets

        String name = Prompts.prettyName(queue.get(index));
        boolean taken = Features.isShared() && !Features.allowsOverwrite() && TextureStore.has(queue.get(index));
        gfx.centeredText(font, Component.literal("Draw: " + name + "  (" + (index + 1) + "/" + queue.size() + ")"),
                width / 2, 10, 0xFFFFFFFF);
        gfx.centeredText(font,
                taken ? Component.literal("Someone already drew this one - press Skip")
                        : Component.literal("Left-click paint  |  Right-click pick colour"),
                width / 2, 24, taken ? 0xFFFF5555 : 0xFFAAAAAA);

        gfx.fill(cx - 1, cy - 1, cx + 16 * cell + 1, cy + 16 * cell + 1, 0xFF000000);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int c = px[y * 16 + x];
                int x0 = cx + x * cell, y0 = cy + y * cell;
                if ((c >>> 24) == 0) c = ((x + y) & 1) == 0 ? 0xFF606060 : 0xFF404040; // transparent checker
                gfx.fill(x0, y0, x0 + cell, y0 + cell, c);
            }
        }

        for (int i = 0; i < PALETTE.length; i++) {
            int x0 = panelX + (i % 8) * SWATCH, y0 = cy + (i / 8) * SWATCH;
            gfx.fill(x0, y0, x0 + SWATCH - 1, y0 + SWATCH - 1, PALETTE[i]);
        }
        gfx.fill(panelX - 1, cy + 119, panelX + 21, cy + 141, 0xFFFFFFFF);
        gfx.fill(panelX, cy + 120, panelX + 20, cy + 140, color);
    }

    private class Channel extends AbstractSliderButton {
        private final String label;
        private final int shift;

        Channel(int x, int y, int w, String label, int shift, int initialColor) {
            super(x, y, w, 18, Component.empty(), ((initialColor >> shift) & 0xFF) / 255.0);
            this.label = label;
            this.shift = shift;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            if (label == null) return;
            setMessage(Component.literal(label + ": " + (int) Math.round(value * 255)));
        }

        @Override
        protected void applyValue() {
            int v = (int) Math.round(value * 255);
            color = 0xFF000000 | (color & ~(0xFF << shift)) | (v << shift);
        }

        void sync() {
            value = ((color >> shift) & 0xFF) / 255.0;
            updateMessage();
        }
    }
}
