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

    @Inject(method = "<init>", at = @At("RETURN"))
    private void blankslate$repaint(CallbackInfo ci) {
        TextureStore.applyTo(this.name(), this.originalImage);
    }
}
