package eu.stefanbraun612.smartlightoverlay.client.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import eu.stefanbraun612.smartlightoverlay.client.LightOverlayHud;
import eu.stefanbraun612.smartlightoverlay.client.SmartLightOverlayClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// EXPERIMENTAL_TEXTURE_ATLAS mode only. That mode issues a manual/immediate GPU draw rather than
// going through SubmitNodeCollector, and where in the frame that draw happens turns out to be the
// only thing that matters for whether it survives a shader pack. Three placements were tried:
//
//  1. Inside the main frame-graph pass (where every Fabric LevelRenderEvents hook lives - they all
//     inject into LevelRenderer#lambda$addMainPass$0). Correct in vanilla, invisible under Iris:
//     Iris redirects that pass into its own deferred G-buffers and composites them over the main
//     target afterwards, so the draw was simply overwritten.
//  2. Our own frame-graph pass just before vanilla's always-on-top pass (what MiniHud/malilib do,
//     via MixinLevelRenderer#malilib_onRenderWorldLast). Visible under Iris, but the draw landed in
//     Iris's G-buffer and got run through the shader pack's deferred lighting, which washed the
//     colors out to a pale grey/white and made the markers read as part of the floor texture.
//  3. Here: the very end of LevelRenderer#render, after frame.execute() has run every pass AND
//     after Iris's own composite (Iris injects finalizeLevelRendering at the modelViewStack
//     popMatrix call a couple of lines above TAIL). The main render target now holds the finished
//     image - drawing into it is a straight overlay that no shader pack can relight. Its depth
//     attachment still holds world depth (targets.clear() only drops the frame graph's handles, it
//     doesn't touch GPU data; Iris additionally skips the always-on-top depth clear while a pack is
//     active), so the markers still occlude correctly behind terrain.
//
// The modelViewMatrix parameter has to be passed through explicitly rather than read back from
// RenderSystem.getModelViewMatrixCopy(): the model-view stack is popped just before TAIL, so by the
// time this runs RenderSystem no longer holds the camera transform.
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	@Inject(method = "render", at = @At("TAIL"))
	private void smartlightoverlay$renderLightOverlay(GraphicsResourceAllocator resourceAllocator,
			DeltaTracker deltaTracker, boolean renderOutline, CameraRenderState cameraState,
			Matrix4fc modelViewMatrix, GpuBufferSlice terrainFog, Vector4f fogColor, boolean shouldRenderSky,
			CallbackInfo ci) {
		LightOverlayHud hud = SmartLightOverlayClient.hud();
		if (hud != null) {
			hud.renderTextureAtlasPass(cameraState, modelViewMatrix);
		}
	}
}
