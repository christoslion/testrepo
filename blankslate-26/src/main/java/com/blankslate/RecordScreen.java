package com.blankslate;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Record a sound with the microphone, preview it, accept or skip. */
public class RecordScreen extends Screen {
    private enum State { IDLE, RECORDING, DONE }

    private final Identifier soundId;
    private MicRecorder recorder = new MicRecorder();
    private State state = State.IDLE;
    private byte[] data;
    private String message = "Press Record, make the sound, then press Stop.";

    private Button recordBtn, playBtn, acceptBtn;

    public RecordScreen(Identifier soundId) {
        super(Component.literal("Record a sound"));
        this.soundId = soundId;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int y = height / 2 + 10;
        recordBtn = addRenderableWidget(Button.builder(Component.literal("Record"), b -> toggleRecord())
                .bounds(cx - 102, y, 100, 20).build());
        playBtn = addRenderableWidget(Button.builder(Component.literal("Play back"), b -> {
            if (data != null) SoundPlayer.play(data, 1f, 1f);
        }).bounds(cx + 2, y, 100, 20).build());
        acceptBtn = addRenderableWidget(Button.builder(Component.literal("Accept"), b -> accept())
                .bounds(cx - 102, y + 26, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Skip (stay silent)"), b -> onClose())
                .bounds(cx + 2, y + 26, 100, 20).build());
        refresh();
    }

    private void refresh() {
        recordBtn.setMessage(Component.literal(state == State.RECORDING ? "Stop" : (data != null ? "Re-record" : "Record")));
        playBtn.active = data != null && state != State.RECORDING;
        acceptBtn.active = data != null && state != State.RECORDING;
    }

    private void toggleRecord() {
        if (state == State.RECORDING) {
            finishRecording();
            return;
        }
        recorder = new MicRecorder();
        data = null;
        if (recorder.start()) {
            state = State.RECORDING;
            message = "Recording...";
        } else {
            state = State.IDLE;
            message = recorder.error;
        }
        refresh();
    }

    private void finishRecording() {
        byte[] pcm = recorder.stop();
        if (pcm.length < 1600) {
            data = null;
            state = State.IDLE;
            message = "Didn't hear anything. Try again (check your mic).";
        } else {
            data = pcm;
            state = State.DONE;
            message = String.format("Recorded %.1f s. Play it back, or Accept.", pcm.length / 32000.0);
        }
        refresh();
    }

    @Override
    public void tick() {
        if (state == State.RECORDING) {
            if (!recorder.isRunning()) finishRecording(); // hit the length limit
            else message = String.format("Recording... %.1f s / %d s", recorder.seconds(), Features.maxSoundBytes() / 32000);
        }
    }

    private void accept() {
        if (data == null) return;
        SoundStore.submit(soundId, data);
        Prompts.soundCooldown = 30;
        minecraft.gui.setScreen(null);
    }

    @Override
    public void onClose() {
        if (state == State.RECORDING) recorder.stop();
        Prompts.SKIPPED_SOUNDS.add(soundId); // silent for the rest of this session
        Prompts.soundCooldown = 30;
        minecraft.gui.setScreen(null);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gfx) {
        int mouseX = gfx.mouseX();
        int mouseY = gfx.mouseY();
        float partialTick = gfx.partialTicks();
        super.extractRenderState(gfx); // background + widgets
        int cx = width / 2;
        int y = height / 2 - 50;
        gfx.centeredText(font, Component.literal("The game needs a sound:"), cx, y, 0xFFAAAAAA);
        gfx.centeredText(font, Component.literal(soundId.getPath()), cx, y + 14, 0xFFFFFF55);
        gfx.centeredText(font, Component.literal(message), cx, y + 40, 0xFFFFFFFF);
    }
}
