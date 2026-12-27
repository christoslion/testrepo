package com.blankslate.mixin;

import com.blankslate.TextureStore;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Repaints every block sprite white (or with the player's drawing) right after it is constructed. */
@Mixin(SpriteContents.class)
public abstract class SpriteContentsMixin {
    @Shadow
    private NativeImage originalImage;

    @Shadow
    public abstract Identifier name();

    // SpriteContents has two constructors. A bare "<init>" only hooks the first (short) one, which block
    // textures never go through. Name the long one, which the game uses and the short one calls.
    @Inject(method = "<init>(Lnet/minecraft/resources/Identifier;"
            + "Lnet/minecraft/client/resources/metadata/animation/FrameSize;"
            + "Lcom/mojang/blaze3d/platform/NativeImage;"
            + "Ljava/util/Optional;Ljava/util/List;Ljava/util/Optional;)V", at = @At("RETURN"))
    private void blankslate$repaint(CallbackInfo ci) {
        TextureStore.applyTo(this.name(), this.originalImage);
    }
}
