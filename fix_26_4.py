#!/usr/bin/env python3
"""Run from the blankslate-26 folder. Applies the 26.4 fixes in place."""
import re, pathlib

root = pathlib.Path("src/main/java/com/blankslate")
if not root.is_dir():
    raise SystemExit("Run this from the blankslate-26 folder.")

SIG = re.compile(r"(void\s+extractRenderState\s*\(\s*(?:final\s+)?GuiGraphicsExtractor\s+(\w+))\s*,\s*int\s+(\w+)\s*,\s*int\s+(\w+)\s*,\s*float\s+(\w+)\s*\)(\s*\{)")

def signature(m):
    g, x, y, t = m[2], m[3], m[4], m[5]
    return (f"void extractRenderState(GuiGraphicsExtractor {g}){m[6]}\n"
            f"        int {x} = {g}.mouseX();\n"
            f"        int {y} = {g}.mouseY();\n"
            f"        float {t} = {g}.partialTicks();")

for path in sorted(root.rglob("*.java")):
    old = s = path.read_text(encoding="utf-8")
    s = re.sub(r"\b(mc|minecraft)\.setScreen\(", r"\1.gui.setScreen(", s)
    s = re.sub(r"\b(mc|minecraft)\.getOverlay\(\)", r"\1.gui.overlay()", s)
    s = SIG.sub(signature, s)
    s = re.sub(r"super\.extractRenderState\(\s*(\w+)\s*,[^;]*\);", r"super.extractRenderState(\1);", s)
    if path.name == "Net.java":
        s = re.sub(r'(Type<>\()id\(', r"\1Net.id(", s)
    s = s.replace("player.hasPermissions(c.submitPermissionLevel)",
        "player.permissions().hasPermission(new net.minecraft.server.permissions.Permission.HasCommandLevel("
        "net.minecraft.server.permissions.PermissionLevel.byId(c.submitPermissionLevel)))")
    s = s.replace("renderer.block.model.BlockModelPart;", "renderer.block.dispatch.BlockStateModelPart;")
    s = s.replace("renderer.block.model.BlockStateModel;", "renderer.block.dispatch.BlockStateModel;")
    s = s.replace("net.minecraft.client.renderer.block.model.BakedQuad;", "net.minecraft.client.resources.model.geometry.BakedQuad;")
    s = re.sub(r"\bBlockModelPart\b", "BlockStateModelPart", s)
    s = s.replace("mc.getBlockRenderer().getBlockModel(", "mc.getModelManager().getBlockStateModelSet().get(")
    if s != old:
        path.write_text(s, encoding="utf-8")
        print("fixed", path)
