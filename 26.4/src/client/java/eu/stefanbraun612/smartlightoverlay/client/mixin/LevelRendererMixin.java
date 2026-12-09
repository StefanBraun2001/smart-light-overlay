package eu.stefanbraun612.smartlightoverlay.client.mixin;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import eu.stefanbraun612.smartlightoverlay.client.LightOverlayHud;
import eu.stefanbraun612.smartlightoverlay.client.SmartLightOverlayClient;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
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
// 26.4: render() now ends in a "boolean consistentDepthRequired" instead of the earlier fog colour / sky flags.
// 26.3: render()'s own Matrix4fc modelViewMatrix parameter (and DeltaTracker) were dropped from the
// method signature entirely - the model-view stack is now seeded, right at the top of render(),
// by multiplying in cameraState.viewRotationMatrix (bytecode-verified: RenderSystem.getModelViewStack()
// .pushMatrix().mul(cameraState.viewRotationMatrix) is the very first thing render() does). That
// field is a plain struct member, not tied to the stack's push/pop lifecycle, so it's still valid
// and equal to the transform this draw needs (our quads are already fully camera-relative, so all
// this transform needs to carry is the view rotation, not translation or projection) - reading it
// here sidesteps the old "stack is popped before TAIL" problem entirely rather than working around it.
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	@Inject(method = "render", at = @At("TAIL"))
	private void smartlightoverlay$renderLightOverlay(GraphicsResourceAllocator resourceAllocator,
			boolean renderBlockOutline, CameraRenderState cameraState, GpuBufferSlice terrainFog,
			boolean consistentDepthRequired, CallbackInfo ci) {
		LightOverlayHud hud = SmartLightOverlayClient.hud();
		if (hud != null) {
			hud.renderTextureAtlasPass(cameraState, cameraState.viewRotationMatrix);
		}
	}
}
