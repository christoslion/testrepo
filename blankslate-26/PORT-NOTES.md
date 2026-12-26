# Port notes: 1.20.1 (Fabric/yarn) -> 26.4.1 (Fabric/mojmap)

Status: **never compiled.** The 26.x API names below are from the Minecraft modding guide's cheatsheet and
from memory of earlier mojmap versions. Confirmed from live sources: Minecraft 26.4.1 is current,
Fabric API 0.170.1+26.4.1 exists, 26.x is unobfuscated (no mappings line, no remap), Java 25.

## What changed in the port
- Gradle: `net.fabricmc.fabric-loom` plugin, no `mappings`, `implementation` instead of `modImplementation`, Java 25.
- Names: yarn -> mojmap (`MinecraftClient`->`Minecraft`, `Screen` in `client.gui.screens`, `ButtonWidget`->`Button`, ...),
  `Identifier` now lives in `net.minecraft.resources` (`Identifier.fromNamespaceAndPath`, `Identifier.tryParse`).
- Networking: byte-buffer channels -> `CustomPacketPayload` records + `StreamCodec` + `PayloadTypeRegistry`.
  Receivers now run on the main thread (no more `server.execute`).
- GUI: `render(DrawContext,...)` -> `extractRenderState(GuiGraphicsExtractor,...)`, `drawCenteredTextWithShadow` -> `centeredText`,
  `mouseClicked(double,double,int)` -> `mouseClicked(MouseButtonEvent, boolean)`.
- Textures: instead of replacing the image in a constructor argument, `SpriteContentsMixin` now repaints `originalImage`
  in place at the end of the constructor (no dependence on the constructor's signature).
- Block break: the `breakBlock` mixin is replaced by Fabric's `ClientPlayerBlockBreakEvents.AFTER`.
- Block sprites: read from `BlockStateModel` parts (`collectParts` + `BakedQuad.sprite()`), since the model system was rewritten.
- Permission check uses `player.hasPermissions(level)`.

## Names to check first (most likely to be wrong), and how
Build once, then for each compile error run `javap` on the merged game jar
(`find ~/.gradle -name 'minecraft*merged*.jar' -o -name 'minecraft-*.jar' | head`), e.g.:

    javap -p -cp <jar> net.minecraft.client.resources.sounds.SoundInstance      # getIdentifier()? getSource()? getAttenuation()?
    javap -p -cp <jar> net.minecraft.client.sounds.SoundManager                  # play / playDelayed / queueTickingSound
    javap -p -cp <jar> net.minecraft.client.renderer.texture.SpriteContents      # originalImage, name()
    javap -p -cp <jar> com.mojang.blaze3d.platform.NativeImage                   # setPixel/getPixel (ARGB?), fillRect, writeToFile
    javap -p -cp <jar> net.minecraft.client.renderer.block.model.BlockStateModel # particleIcon(), collectParts(...)
    javap -p -cp <jar> net.minecraft.client.renderer.block.model.BlockModelPart  # getQuads(Direction)
    javap -p -cp <jar> net.minecraft.client.renderer.block.model.BakedQuad       # sprite()
    javap -p -cp <jar> net.minecraft.client.gui.GuiGraphicsExtractor             # fill, centeredText
    javap -p -cp <jar> net.minecraft.client.gui.screens.Screen                   # extractRenderState, mouseClicked, mouseDragged, onClose
    javap -p -cp <jar> net.minecraft.client.Minecraft                            # gui.screen(), reloadResourcePacks(), getBlockRenderer()
    javap -p -cp <jar> net.minecraft.server.network.ServerGamePacketListenerImpl # getPlayer()
    javap -p -cp <jar> net.minecraft.server.level.ServerPlayer                   # hasPermissions(int) (permission system changed in 1.21.11+)

Also check: the Fabric class `net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents` (package may differ),
and `PayloadTypeRegistry.serverboundPlay()/clientboundPlay()` (vs `playC2S()/playS2C()`).

## Mixin failure modes
- `FAILED during APPLY` for SpriteContentsMixin: the field `originalImage` or method `name()` was renamed;
  or the class has more than one constructor (then give `<init>` a full descriptor).
- `SoundManagerMixin`: if `play(SoundInstance)` no longer returns `void`, adjust the descriptor's return type.
Client mixins are not exercised by a dedicated-server boot; test them in a real client (`gradle runClient`).
