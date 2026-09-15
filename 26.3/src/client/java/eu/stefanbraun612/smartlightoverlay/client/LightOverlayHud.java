package eu.stefanbraun612.smartlightoverlay.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import eu.stefanbraun612.smartlightoverlay.client.config.SmartLightOverlayConfig;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Scans nearby blocks for hostile-mob spawn candidates and draws the block-light level
 * over each one, colored by how dangerous/spawnable that spot currently is. The (expensive)
 * structural eligibility scan is periodic (config-driven), not per-frame - see
 * {@link #tick(Minecraft)}. The (cheap) light level/severity used for coloring is instead
 * re-fetched fresh every render frame, not cached alongside eligibility - see the comment in
 * {@link #render(LevelRenderContext)} for why. Rendering submits depth-tested, flat world-space
 * text laid on the block's top face (not camera-billboarded), the same primitive/approach
 * vanilla uses for sign text, so numbers are occluded by terrain, shrink with distance, and are
 * skewed by perspective like a real object on the ground.
 */
public class LightOverlayHud {

	private static final int COLOR_GREEN = 0x55FF55;
	private static final int COLOR_ORANGE = 0xFF8800;
	private static final int COLOR_RED = 0xFF5555;
	// A little deeper/more saturated than the original 0x5599FF, which read as too pale/light-blue.
	private static final int COLOR_BLUE = 0x2E6FEF;

	// Base world-space scale for the flat text, same order of magnitude as vanilla's nametag
	// scale; config.textScale is a user-facing multiplier applied on top of this. Bumped up
	// slightly from the original 0.025 - default numbers read a bit small in practice too.
	private static final float BASE_TEXT_SCALE = 0.032f;

	// "•" (bullet) turned out to not actually be in the font used by this render path - it was
	// silently falling back to a generic "missing glyph" placeholder box, whose size we don't
	// control at all (explains why boosting textScale barely changed its apparent size). "█"
	// (U+2588 FULL BLOCK) is a real, guaranteed-present glyph that reliably renders as a solid
	// filled square, so switching to it makes the size actually controllable via the boost below.
	private static final String DOT_GLYPH = "█";

	// Dot-mode glyph reads as visually smaller than a digit at the same nominal scale (sparse
	// pixel coverage), so it gets its own boosted multiplier on top of BASE_TEXT_SCALE/textScale.
	private static final float DOT_SCALE_BOOST = 2.25f;

	// "Bright" mode lightens the fill color toward white by this fraction, on top of adding an
	// outline+background+shadow - a flat saturated color alone didn't read as meaningfully
	// "brighter" against grass, closer to how MiniHud's high-contrast look actually works.
	private static final float BRIGHTEN_AMOUNT = 0.45f;

	// Both decompile-verified, both getRawBrightness(pos, 0) at the crop's own position (one above
	// the farmland) - the "0" subtracted-skylight argument means it's always evaluated as if fully
	// sky-exposed regardless of time of day, the real reason crops keep growing at night under open
	// sky, unlike mob spawning which cares about the actual current darkness. Two different
	// thresholds gate two different things, easy to conflate (an earlier build used only the lower
	// one, which colored a "survives but never grows" ring green - light level 8 exactly):
	// CropBlock.hasSufficientLight (>= 8) gates whether the crop can be *placed*/survives at all
	// (canSurvive - below this it dies), while CropBlock.randomTick's own inline check (>= 9, not a
	// call to hasSufficientLight) gates whether it actually *grows* on a given tick.
	private static final int CROP_SURVIVE_LIGHT = 8;
	private static final int CROP_GROW_LIGHT = 9;

	// Shrink applied to both lines' scale in LightDisplayMode.BOTH (sky on one line, block on the
	// other), on top of the normal candidateScale - a first-pass guess, like the other size
	// constants in this file; retune via config.textScale if it reads too small/large in practice.
	private static final float TWO_LINE_SCALE = 0.62f;
	private static final float ATLAS_TWO_LINE_SCALE = 0.62f;

	// Front-face normal for unrotated glyph text is local -Z (decompile-verified: BakedSheetGlyph
	// winds TL->BL->BR->TR in local x-right/y-down space). Rotating +90 degrees around local X
	// (Axis.XP) carries that normal to world +Y (straight up) - visible to a player standing
	// above the block looking down, which is the only viewing angle that ever matters for a
	// floor-anchored overlay. -90 would instead carry it to world -Y (straight down, only visible
	// from underneath the block) - permanently non-functional for this use case, so there's no
	// need to draw it "just in case"; a previous build drew both as an un-provable safety net
	// before this had been worked out, which cost an extra draw per candidate and is the likely
	// source of the pink-artifact/interference the user saw up close.
	private static final float ROTATION_DEGREES = 90f;

	// EXPERIMENTAL fog-free pipeline (see submitFogFreeText/noFogVariant below and the
	// "experimentalFogFreePipeline" config toggle). Reuses vanilla's own "core/text" shader with
	// its IS_SEE_THROUGH define (decompile-verified: text.vsh/text.fsh #ifdef out fog and lightmap
	// sampling entirely under that define - this is the exact permutation vanilla itself already
	// uses for nametags, not a made-up combination), unlike the first attempt at this, which paired
	// a *fog-including* shader/vertex-format combo (WORLD_TEXT_SNIPPET, POSITION_TEX_LIGHTMAP_COLOR)
	// with a hand-built pipeline that just omitted the fog bind group - an internally-inconsistent
	// combination vanilla never exercises. Note that inconsistency was NOT what broke MiniHud: this
	// faithful copy broke it too, and the real cause is Iris (see the IRIS_* fields below). The only
	// field this pipeline changes relative to vanilla's own TEXT_SEE_THROUGH
	// pipeline is DepthStencilState (DEFAULT/depth-tested here, vs. Optional.empty()/no depth test
	// there) - everything else, including the vertex format (POSITION_TEX_COLOR, no lightmap
	// attribute - IS_SEE_THROUGH doesn't sample one) and bind groups (GLOBALS/MATRICES_PROJECTION/
	// SAMPLER0 only, no FOG/SAMPLER2), matches vanilla's TEXT_SEE_THROUGH exactly.
	// 26.3: RenderPass.setPipeline (and, it turns out, RenderType/RenderSetup-based dispatch too)
	// now resolves a RenderPipeline to a CompiledRenderPipeline via RenderSystem.getCompiledPipeline,
	// which only checks a pre-populated PipelineCache - it does not compile on demand. Vanilla
	// populates that cache for its own ~100 pipelines by running every one of them through
	// RenderPipelines.register() (confirmed by decompiling RenderPipelines.class: every field is
	// wrapped in that call). A custom pipeline built via RenderPipeline.builder() alone, without
	// going through register(), is simply never compiled - crashed with "Failed to find or load
	// pipeline smartlightoverlay:pipeline/tex_atlas" in-game the first time TEX_ATLAS_PIPELINE was
	// used, once this mod was ported to 26.3. Unrelated to the Iris-whitelist concern in the comment
	// below TEX_ATLAS_PIPELINE - that's about a *different* hardcoded table Iris itself keeps, not
	// this pipeline-cache/compilation bookkeeping.
	private static final RenderPipeline TEXT_PIPELINE_NO_FOG = RenderPipelines.register(RenderPipeline.builder()
			.withLocation(Identifier.fromNamespaceAndPath("smartlightoverlay", "pipeline/text_no_fog"))
			.withVertexShader("core/text")
			.withFragmentShader("core/text")
			.withShaderDefine("IS_SEE_THROUGH")
			.withBindGroupLayout(BindGroupLayouts.GLOBALS)
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			// 26.3: DYNAMIC_TRANSFORMS is now its own bind group layout, no longer folded into
			// PROJECTION - omitting it is what caused "Unable to find shader defined uniform
			// (DynamicTransforms)" at pipeline-compile time (this pipeline is on the "required
			// shader programs" list, so that failure alone was enough to hang the game on a black
			// loading screen). Order matches vanilla's own core/text-based pipelines exactly
			// (decompile-verified against RenderPipelines.class): GLOBALS, PROJECTION,
			// DYNAMIC_TRANSFORMS, then SAMPLER0 after the shaders.
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withDepthStencilState(DepthStencilState.DEFAULT)
			.build());

	// Keyed by the vanilla SEE_THROUGH RenderType for a given font page (identity-based - RenderType
	// doesn't override equals/hashCode, decompile-verified), built once per page then reused - not
	// recreated per frame/candidate.
	private final Map<RenderType, RenderType> noFogTypeCache = new HashMap<>();

	// EXPERIMENTAL_TEXTURE_ATLAS mode (see renderTextureAtlas below). Draws numbers/dots as plain
	// textured quads sampling small pre-rendered PNGs, using a manual BufferBuilder + RenderPass
	// draw call - the same technique MiniHud's own light-level overlay uses (decompiled from its
	// actual jar, fi.dy.masa.minihud.renderer.OverlayRendererLightLevel/RenderObjectVbo, for
	// reference), NOT vanilla's Font/text renderer at all. Two independent reasons this sidesteps
	// both problems the other two modes ran into: (1) core/position_tex_color has no fog uniform at
	// all (decompile-verified shader source), so there's no view-angle color-shift by construction,
	// not just by careful pipeline matching; (2) MiniHud's own custom (also runtime-built, also not
	// Iris-whitelisted) pipeline is proven to render correctly under Iris precisely because it draws
	// via a manual RenderPass, never through SubmitNodeCollector/PreparedRenderType/
	// RenderTypeFeatureRenderer - the specific dispatch path Iris's program-override mixin
	// instruments (confirmed from the user's own log stack trace during the fog-free pipeline
	// investigation: the crash ran through PreparedRenderType.wrapMethod$...$iris$wrapBuffer inside
	// RenderTypeFeatureRenderer.executeGroup). This mode never calls submitCustomGeometry/submitText
	// at all, so that failure mode structurally cannot recur here - unverified in-game either way,
	// same caveat as the other experimental mode.
	private static final Identifier NUMBERS_TEXTURE =
			Identifier.fromNamespaceAndPath("smartlightoverlay", "textures/misc/light_level_numbers.png");
	// Pre-rendered "S0".."S15"/"B0".."B15" variants of NUMBERS_TEXTURE, same 4x4-grid/white-on-
	// transparent convention - used for LightDisplayMode.BOTH's two lines when
	// overlayBothModeLabels is on, since this pipeline has no way to compose an arbitrary letter
	// onto a plain digit glyph at draw time (no text renderer involved at all - see the field
	// comment above NUMBERS_TEXTURE for why).
	private static final Identifier SKY_NUMBERS_TEXTURE =
			Identifier.fromNamespaceAndPath("smartlightoverlay", "textures/misc/light_level_numbers_sky.png");
	private static final Identifier BLOCK_NUMBERS_TEXTURE =
			Identifier.fromNamespaceAndPath("smartlightoverlay", "textures/misc/light_level_numbers_block.png");
	private static final Identifier DOT_TEXTURE =
			Identifier.fromNamespaceAndPath("smartlightoverlay", "textures/misc/light_level_dot.png");
	private static final Identifier SOLID_TEXTURE =
			Identifier.fromNamespaceAndPath("smartlightoverlay", "textures/misc/light_level_solid.png");

	// World-space half-width of a glyph quad at textScale=1.0 - a first-pass guess (this render path
	// can't be visually checked in this environment; retune via config.textScale if it reads too
	// small/large, the same way BASE_TEXT_SCALE/DOT_SCALE_BOOST were tuned for the text-based modes).
	private static final float ATLAS_QUAD_HALF_SIZE = 0.3f;
	// Dots get their own (smaller) size rather than reusing DOT_SCALE_BOOST, which was tuned for the
	// font-glyph modes where the "█" glyph only covers part of its quad. Here the dot texture fills
	// its quad edge to edge, so the boost made every marker 1.35 blocks wide - wider than the block
	// it marks, which read as a solid carpet over the floor rather than a marker on it.
	private static final float ATLAS_DOT_HALF_SIZE = 0.18f;
	// numbers atlas is a 4x4 grid, one cell per light-level value 0-15 (col = value & 3, row = value
	// >> 2), matching MiniHud's own light_level_numbers.png layout exactly.
	private static final float ATLAS_CELL = 0.25f;
	private static final float ATLAS_BACKGROUND_SCALE = 1.3f;

	// See the RenderPipelines.register() and DYNAMIC_TRANSFORMS comments above TEXT_PIPELINE_NO_FOG -
	// both 26.3 requirements apply here too.
	private static final RenderPipeline TEX_ATLAS_PIPELINE = RenderPipelines.register(RenderPipeline.builder()
			.withLocation(Identifier.fromNamespaceAndPath("smartlightoverlay", "pipeline/tex_atlas"))
			.withVertexShader("core/position_tex_color")
			.withFragmentShader("core/position_tex_color")
			.withBindGroupLayout(BindGroupLayouts.GLOBALS)
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withDepthStencilState(DepthStencilState.DEFAULT)
			.build());

	// Iris (or Oculus, its predecessor) hooks GPU pipeline compilation via a hardcoded whitelist of
	// specific *vanilla* pipeline instances/locations, not a general "is this pipeline registered"
	// check - a pipeline this mod builds at runtime has no entry in that whitelist, so Iris's
	// managed compositing pass doesn't know what to do with it. Testing confirmed this exactly:
	// the experimental pipeline rendered nothing (and disrupted MiniHud's own rendering) with a
	// shader pack active, then worked correctly the instant shaders were disabled. Registering our
	// pipeline into vanilla's own RenderPipelines registry would NOT fix this - Iris's whitelist is
	// its own internal table, unrelated to vanilla's. So instead: detect Iris via its public compat
	// API (IrisApi#isShaderPackInUse, reflected so this mod stays fully Iris-optional at compile and
	// run time) and silently fall back to the proven-safe stable pipeline whenever a shader pack is
	// active, regardless of the config toggle.
	private static final Method IRIS_IS_SHADER_PACK_IN_USE;
	private static final Object IRIS_API_INSTANCE;

	static {
		Method isShaderPackInUse = null;
		Object apiInstance = null;
		try {
			Class<?> irisApiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			apiInstance = irisApiClass.getMethod("getInstance").invoke(null);
			isShaderPackInUse = irisApiClass.getMethod("isShaderPackInUse");
		} catch (ReflectiveOperationException | LinkageError ignored) {
			// Iris/Oculus not installed - stays permanently disabled below, no behavior change.
		}
		IRIS_IS_SHADER_PACK_IN_USE = isShaderPackInUse;
		IRIS_API_INSTANCE = apiInstance;
	}

	private static boolean isShaderPackActive() {
		if (IRIS_IS_SHADER_PACK_IN_USE == null) {
			return false;
		}
		try {
			return (boolean) IRIS_IS_SHADER_PACK_IN_USE.invoke(IRIS_API_INSTANCE);
		} catch (ReflectiveOperationException ignored) {
			return false;
		}
	}

	enum Severity {
		SAFE,
		MEDIUM,
		SEVERE
	}

	// Only the (expensive) floor/clearance eligibility is cached across scans - the (cheap) light
	// level and severity are re-fetched live every render frame instead of being baked in here.
	// See the comment above render() for why: caching light values led to a visible flicker when
	// mining, since the light engine doesn't update instantly and a scan could catch a transient
	// mid-propagation reading and hold onto it for up to a full scan interval.
	private List<BlockPos> cachedCandidates = List.of();
	// Positions of farmland whose crop-growth light is worth showing - see showCropGrowthOverlay.
	// Gated behind the spawn overlay's own master visibility too - see the comment in tick().
	private List<BlockPos> cachedCropCandidates = List.of();
	private BlockPos lastScanPos = null;
	private int ticksSinceScan = 0;

	public LightOverlayHud() {
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
	}

	private void tick(Minecraft client) {
		LocalPlayer player = client.player;
		ClientLevel level = client.level;
		if (player == null || level == null) {
			cachedCandidates = List.of();
			cachedCropCandidates = List.of();
			lastScanPos = null;
			return;
		}

		SmartLightOverlayConfig config = SmartLightOverlayClient.config();
		boolean nether = level.dimension() == Level.NETHER;
		boolean mobOverlayVisible = config.autoToggleViaHeldLightSource
				? isHoldingLightSourceEitherHand(player)
				: (nether ? config.overlayEnabledNether : config.overlayEnabledOverworldEnd);
		// Gated behind the same master visibility as the spawn overlay (per-dimension switches/
		// keybind, or the held-light-source auto-toggle) rather than being fully independent - the
		// two draw in the same world-space layer, so a single "is the overlay on" master matches
		// user expectations better than a second, separately-always-on toggle would.
		boolean cropOverlayVisible = config.showCropGrowthOverlay && mobOverlayVisible;

		// Clear whichever side is off immediately (cheap - just a list reference), independent of
		// whether a scan actually runs this tick, so toggling either overlay off is instant rather
		// than waiting up to a full scan interval to catch up.
		if (!mobOverlayVisible) {
			cachedCandidates = List.of();
		}
		if (!cropOverlayVisible) {
			cachedCropCandidates = List.of();
		}
		if (!mobOverlayVisible && !cropOverlayVisible) {
			lastScanPos = null;
			return;
		}

		// Camera position, not the player entity's position - freecam-style mods (e.g. MiniHud's
		// own freecam) detach the render camera from the player without moving the player entity
		// itself, and the overlay should follow where you're actually looking/flying, matching how
		// MiniHud's own light markers keep following the freecam instead of staying stuck at the
		// player's real (stationary) position.
		BlockPos currentPos = client.gameRenderer.mainCamera().blockPosition();
		ticksSinceScan++;
		boolean moved = !currentPos.equals(lastScanPos);
		if (moved || ticksSinceScan >= config.scanIntervalTicks) {
			lastScanPos = currentPos;
			ticksSinceScan = 0;
			ScanResult result = scan(level, currentPos, config, mobOverlayVisible, cropOverlayVisible);
			if (mobOverlayVisible) {
				cachedCandidates = result.spawnCandidates();
			}
			if (cropOverlayVisible) {
				cachedCropCandidates = result.cropCandidates();
			}
		}
	}

	private static boolean isHoldingLightSourceEitherHand(LocalPlayer player) {
		return isLightSource(player.getMainHandItem()) || isLightSource(player.getOffhandItem());
	}

	private static boolean isLightSource(ItemStack stack) {
		Item item = stack.getItem();
		if (!(item instanceof BlockItem blockItem)) {
			return false;
		}
		Block block = blockItem.getBlock();
		return block.defaultBlockState().getLightEmission() > 0;
	}

	// Both candidate lists share one scan pass over the render-distance sphere (same radius/interval
	// for both overlays - see the field comment on showCropGrowthOverlay) rather than scanning twice.
	private record ScanResult(List<BlockPos> spawnCandidates, List<BlockPos> cropCandidates) {
	}

	private ScanResult scan(ClientLevel level, BlockPos center, SmartLightOverlayConfig config,
			boolean scanSpawns, boolean scanCrops) {
		List<BlockPos> spawnCandidates = new ArrayList<>();
		List<BlockPos> cropCandidates = new ArrayList<>();
		int radius = config.renderDistance;
		int radiusSq = radius * radius;

		for (int dy = -radius; dy <= radius; dy++) {
			int y = center.getY() + dy;
			for (int dx = -radius; dx <= radius; dx++) {
				for (int dz = -radius; dz <= radius; dz++) {
					if (dx * dx + dy * dy + dz * dz > radiusSq) {
						continue;
					}
					BlockPos pos = new BlockPos(center.getX() + dx, y, center.getZ() + dz);
					if (!level.hasChunkAt(pos)) {
						continue;
					}

					if (scanSpawns && isSpawnEligible(level, pos)) {
						spawnCandidates.add(pos);
					}
					if (scanCrops && level.getBlockState(pos).is(Blocks.FARMLAND)) {
						// The crop's own position (one above the farmland), matching exactly where
						// vanilla's CropBlock.hasSufficientLight checks - see CROP_MIN_LIGHT.
						cropCandidates.add(pos.above());
					}
				}
			}
		}
		return new ScanResult(spawnCandidates, cropCandidates);
	}

	// Structural eligibility only (floor sturdiness/type + clearance) - this is the expensive,
	// slow-changing part, safe to cache across scans. Light level/severity is NOT decided here
	// anymore; see the comment above render() for why.
	private boolean isSpawnEligible(ClientLevel level, BlockPos pos) {
		BlockPos below = pos.below();
		BlockState floorState = level.getBlockState(below);
		// Real vanilla spawn-floor rule (BlockState.isValidSpawn), not just isFaceSturdy - many
		// blocks override the default sturdy-and-dark predicate entirely (glass/trapdoors/barrier
		// are never valid regardless of sturdiness; soul sand/redstone lamp are always valid;
		// magma is only valid for fire-immune mobs). ZOMBIE stands in for a normal hostile mob,
		// WITHER_SKELETON (fireImmune() in its EntityTypes registration) keeps magma floors
		// counted, matching the original "magma still renders for fireproof mobs" spec.
		boolean spawnableFloor = floorState.isValidSpawn(level, below, EntityTypes.ZOMBIE)
				|| floorState.isValidSpawn(level, below, EntityTypes.WITHER_SKELETON);
		if (!spawnableFloor) {
			return false;
		}

		BlockPos above = pos.above();
		BlockState bodyState = level.getBlockState(pos);
		BlockState headState = level.getBlockState(above);
		return isPassable(level, pos, bodyState) && isPassable(level, above, headState);
	}

	// Light level/severity, re-derived fresh every render frame instead of cached at scan time -
	// see the comment above render() for why this split exists.
	static Severity severityFor(ClientLevel level, BlockPos pos, int blockLight, boolean nether,
			SmartLightOverlayConfig config) {
		if (config.useCustomThresholds) {
			// A plain block-light cutoff, the same shape Nether's real tiers already have - see the
			// field comments on the four threshold configs for why Overworld/End can only
			// approximate its real (sky-light-dependent) tiers this way, and why that's fine: this
			// mode is an intentional trade of spawn-accuracy for a simple, fully user-defined meter,
			// applied uniformly (including to the End, which otherwise collapses the MEDIUM tier).
			int severeAtOrBelow = nether ? config.netherCustomBlueAtOrBelow : config.oweCustomRedAtOrBelow;
			int mediumAtOrBelow = nether ? config.netherCustomRedAtOrBelow : config.oweCustomOrangeAtOrBelow;
			if (blockLight <= severeAtOrBelow) {
				return Severity.SEVERE;
			} else if (blockLight <= mediumAtOrBelow) {
				return Severity.MEDIUM;
			} else {
				return Severity.SAFE;
			}
		}
		if (nether) {
			if (blockLight <= 7) {
				return Severity.SEVERE;
			} else if (blockLight <= 11) {
				return Severity.MEDIUM;
			} else {
				return Severity.SAFE; // tier-wise only - still gets its own (orange) color
			}
		} else if (level.dimension() == Level.END) {
			// The End has no sky light source at all, so the night-only (orange/MEDIUM) distinction
			// is meaningless there - don't rely on whatever getBrightness(SKY, pos) happens to
			// return, just collapse straight to the two-tier red/green split used everywhere else
			// that lacks a sky-light concept.
			return blockLight == 0 ? Severity.SEVERE : Severity.SAFE;
		} else {
			int skyLight = level.getBrightness(LightLayer.SKY, pos);
			if (blockLight == 0 && skyLight == 0) {
				return Severity.SEVERE;
			} else if (blockLight == 0) {
				return Severity.MEDIUM;
			} else {
				return Severity.SAFE;
			}
		}
	}

	// Matches vanilla's real NaturalSpawner.isValidEmptySpawnBlock exactly (decompile-verified):
	// not a full cube, not a fluid, not a redstone signal source, and not tagged
	// prevent_mob_spawning_inside. The first two were already here; the collision-shape rule alone
	// wrongly allowed spawning on top of rails (their own collision shape is fine, but they're
	// specifically tagged prevent_mob_spawning_inside - confirmed by reading the tag's actual data,
	// which is literally `{"values": ["#minecraft:rails"]}`) and on redstone dust/repeaters/
	// comparators/redstone torches (all report isSignalSource() = true, which vanilla excludes
	// unconditionally regardless of their collision shape).
	private static boolean isPassable(ClientLevel level, BlockPos pos, BlockState state) {
		if (state.isCollisionShapeFullBlock(level, pos)) {
			return false;
		}
		if (state.isSignalSource()) {
			return false;
		}
		if (!state.getFluidState().isEmpty()) {
			return false;
		}
		return !state.is(BlockTags.PREVENT_MOB_SPAWNING_INSIDE);
	}

	// One marker ready to draw, shared by every render path (STABLE/EXPERIMENTAL_FOG_FREE's text
	// submission and EXPERIMENTAL_TEXTURE_ATLAS's manual quads) and by both overlays (mob-spawn and
	// crop-growth) - built once per frame in buildMarkers() so the three drawing paths don't each
	// re-implement candidate filtering/coloring. Both light values are always computed regardless of
	// config.overlayDisplayMode/showDotsInsteadOfNumbers - cheap (two light-layer lookups), and lets
	// every render path decide what to actually show without re-querying the light engine.
	private record Marker(BlockPos pos, int skyLight, int blockLight, int color) {
	}

	// color already includes the 0xFF alpha byte and, if applicable, brightening - callers can use
	// it directly with no further per-marker processing.
	private List<Marker> buildMarkers(ClientLevel level, SmartLightOverlayConfig config, boolean nether,
			SmartLightOverlayConfig.DisplayMode mode) {
		List<Marker> markers = new ArrayList<>(cachedCandidates.size() + cachedCropCandidates.size());
		for (BlockPos pos : cachedCandidates) {
			// Re-fetched live every frame rather than cached at scan time - the light engine takes a
			// few ticks to settle after a block change (e.g. mining), and caching a value that might
			// be mid-propagation is what caused a visible flicker to a wrong color that then stuck
			// around for up to a full scan interval. This is cheap (a couple of light-layer lookups),
			// unlike the floor/clearance eligibility check, which is why only that part stays on the
			// slower periodic scan.
			int blockLight = level.getBrightness(LightLayer.BLOCK, pos);
			Severity severity = severityFor(level, pos, blockLight, nether, config);
			if (!isShown(severity, mode)) {
				continue;
			}
			int rgb = colorFor(severity, nether);
			// A flat saturated fill alone didn't read as "brighter" against grass - lighten toward
			// white too, on top of the outline/background/shadow the text-based render paths add.
			if (config.brightText) {
				rgb = brighten(rgb);
			}
			int skyLight = level.getBrightness(LightLayer.SKY, pos);
			markers.add(new Marker(pos, skyLight, blockLight, 0xFF000000 | rgb));
		}
		if (config.showCropGrowthOverlay) {
			for (BlockPos pos : cachedCropCandidates) {
				int skyLight = level.getBrightness(LightLayer.SKY, pos);
				int blockLight = level.getBrightness(LightLayer.BLOCK, pos);
				// The same "combined, sky-darkening forced off" quantity vanilla's own light checks
				// use (see CROP_SURVIVE_LIGHT/CROP_GROW_LIGHT) - equivalent to getRawBrightness(pos,
				// 0), which is exactly max(blockLight, skyLight) with no subtraction applied.
				int growthLight = Math.max(skyLight, blockLight);
				int rgb;
				if (growthLight >= CROP_GROW_LIGHT) {
					rgb = COLOR_GREEN; // plantable and actively grows
				} else if (growthLight >= CROP_SURVIVE_LIGHT) {
					rgb = COLOR_ORANGE; // plantable/survives, but never grows at this light level
				} else {
					rgb = COLOR_RED; // too dark to even survive being planted here
				}
				if (config.brightText) {
					rgb = brighten(rgb);
				}
				markers.add(new Marker(pos, skyLight, blockLight, 0xFF000000 | rgb));
			}
		}
		return markers;
	}

	// Registered on LevelRenderEvents.COLLECT_SUBMITS - the STABLE/EXPERIMENTAL_FOG_FREE modes both
	// genuinely belong here, since they submit geometry into the collector for the renderer to draw
	// later in the frame. EXPERIMENTAL_TEXTURE_ATLAS is handled by renderTextureAtlasHook instead
	// (registered on a later event) - see that method's comment for why COLLECT_SUBMITS is the wrong
	// hook for a manual/immediate GPU draw.
	public void render(LevelRenderContext context) {
		if (cachedCandidates.isEmpty() && cachedCropCandidates.isEmpty()) {
			return;
		}

		Minecraft client = Minecraft.getInstance();
		ClientLevel level = client.level;
		if (level == null) {
			return;
		}

		SmartLightOverlayConfig config = SmartLightOverlayClient.config();
		if (config.renderPipelineMode == SmartLightOverlayConfig.RenderPipelineMode.EXPERIMENTAL_TEXTURE_ATLAS) {
			return;
		}

		boolean nether = level.dimension() == Level.NETHER;
		SmartLightOverlayConfig.DisplayMode mode = nether ? config.preferredModeNether : config.preferredModeOverworldEnd;

		List<Marker> markers = buildMarkers(level, config, nether, mode);
		if (markers.isEmpty()) {
			return;
		}

		CameraRenderState cameraRenderState = context.levelState().cameraRenderState;
		Vec3 cameraPos = cameraRenderState.pos;
		PoseStack poseStack = context.poseStack();

		SubmitNodeCollector submitNodeCollector = context.submitNodeCollector();
		Font font = client.font;
		float scale = BASE_TEXT_SCALE * config.textScale;
		// Checked once per frame, not per candidate - see the field comment above for why this
		// overrides the config toggle whenever a shader pack is active.
		boolean useFogFreePipeline = config.renderPipelineMode == SmartLightOverlayConfig.RenderPipelineMode.EXPERIMENTAL_FOG_FREE
				&& !isShaderPackActive();
		float orientation = orientationDegrees(config, client);
		boolean dot = config.showDotsInsteadOfNumbers;
		boolean bothMode = !dot && config.overlayDisplayMode == SmartLightOverlayConfig.LightDisplayMode.BOTH;

		for (Marker marker : markers) {
			int color = marker.color();
			// Sit the number right on the block's top surface (like Lighty/MiniHud), not
			// floating at the air-block's vertical center - a small offset avoids z-fighting
			// with the floor block itself.
			double worldX = marker.pos().getX() + 0.5;
			double worldY = marker.pos().getY() + 0.02;
			double worldZ = marker.pos().getZ() + 0.5;

			// "Bright" mode adds a solid black outline and a semi-opaque background box
			// (MiniHud-style) for contrast against busy terrain, plus a drop shadow - purely
			// cosmetic, no effect on which candidates are shown.
			int outlineColor = config.brightText ? 0xFF000000 : 0;
			int backgroundColor = config.brightText ? 0x90000000 : 0;
			boolean dropShadow = config.brightText;

			poseStack.pushPose();
			poseStack.translate(worldX - cameraPos.x, worldY - cameraPos.y, worldZ - cameraPos.z);
			// Spin about world Y first, then lay the text down onto the ground plane - doing it in
			// this order keeps the spin a plain compass rotation about the block's own center.
			if (orientation != 0f) {
				poseStack.mulPose(Axis.YP.rotationDegrees(orientation).get(new Matrix4f()));
			}
			poseStack.mulPose(Axis.XP.rotationDegrees(ROTATION_DEGREES).get(new Matrix4f()));

			if (dot) {
				float dotScale = scale * DOT_SCALE_BOOST;
				poseStack.scale(dotScale, dotScale, dotScale);
				submitMarkerLine(submitNodeCollector, poseStack, font, DOT_GLYPH, color, outlineColor,
						backgroundColor, dropShadow, useFogFreePipeline, 0f);
			} else if (bothMode) {
				float lineScale = scale * TWO_LINE_SCALE;
				poseStack.scale(lineScale, lineScale, lineScale);
				// Two full lines, one line-height apart and centered as a pair - sky on top (matches
				// the light line's "S...|B..." reading order), block below.
				float halfGap = font.lineHeight / 2f;
				String skyLabel = (config.overlayBothModeLabels ? "S" : "") + marker.skyLight();
				String blockLabel = (config.overlayBothModeLabels ? "B" : "") + marker.blockLight();
				submitMarkerLine(submitNodeCollector, poseStack, font, skyLabel, color,
						outlineColor, backgroundColor, dropShadow, useFogFreePipeline, -halfGap);
				submitMarkerLine(submitNodeCollector, poseStack, font, blockLabel, color,
						outlineColor, backgroundColor, dropShadow, useFogFreePipeline, halfGap);
			} else {
				poseStack.scale(scale, scale, scale);
				int value = config.overlayDisplayMode == SmartLightOverlayConfig.LightDisplayMode.SKY
						? marker.skyLight()
						: marker.blockLight();
				submitMarkerLine(submitNodeCollector, poseStack, font, String.valueOf(value), color,
						outlineColor, backgroundColor, dropShadow, useFogFreePipeline, 0f);
			}
			poseStack.popPose();
		}
	}

	// One line of marker text, in the already-scaled/rotated local space set up by the caller.
	// yCenter offsets the line's vertical center from the origin, in local (pre-scale) font pixels -
	// used to stack two lines in LightDisplayMode.BOTH; 0 for every single-line case.
	private void submitMarkerLine(SubmitNodeCollector submitNodeCollector, PoseStack poseStack, Font font,
			String label, int color, int outlineColor, int backgroundColor, boolean dropShadow,
			boolean useFogFreePipeline, float yCenter) {
		Component text = Component.literal(label).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(color)));
		FormattedCharSequence visualText = text.getVisualOrderText();

		// Center on both axes: x by glyph width; y by half the line height (plus yCenter), since
		// submitText's local y=0 anchors the text's *top* edge at the translated origin rather than
		// centering it.
		float x = -font.width(visualText) / 2f;
		float y = yCenter - font.lineHeight / 2f;

		if (useFogFreePipeline) {
			submitFogFreeText(submitNodeCollector, poseStack, font, x, y, visualText, dropShadow,
					LightCoordsUtil.FULL_BRIGHT, color, backgroundColor, outlineColor);
		} else {
			// NORMAL, not POLYGON_OFFSET - the latter nudges the text's effective depth closer to the
			// camera to avoid z-fighting against whatever it's drawn flush against (e.g. a sign's own
			// background). We already avoid z-fighting with our own floor manually via the +0.02 world
			// Y offset the caller applies, so that depth-cheat was redundant - and in the Nether's
			// dense multi-level lattice architecture, stacking both nudges together is a plausible
			// cause of a reported angle-dependent brightness artifact (two overlapping dots on
			// different Y-levels blending together from some viewing angles) - unverified, but
			// removing the redundant nudge is a safe, well-justified simplification regardless.
			submitNodeCollector.submitText(poseStack, x, y, visualText, dropShadow, Font.DisplayMode.NORMAL,
					LightCoordsUtil.FULL_BRIGHT, color, backgroundColor, outlineColor);
		}
	}

	// Rotation (degrees) to apply about world +Y so the numbers read the way numberOrientation asks,
	// computed once per frame and shared by all three render paths. Zero is the original/default
	// layout: glyph tops point north, i.e. upright when you're facing north.
	//
	// Axis.YP.rotationDegrees(t) sends a glyph-top of -Z to (-sin t, 0, -cos t), so a top pointing
	// west needs t=90, south t=180, east t=270. For the follow modes the top has to point the way
	// the camera is looking - camera yaw 0 is south (+Z), giving a look vector of
	// (-sin(yaw), 0, cos(yaw)), and solving (-sin t, -cos t) = (-sin(yaw), cos(yaw)) gives
	// t = 180 - yaw. (Sanity check: looking north is yaw 180, which lands back on t=0.)
	private static float orientationDegrees(SmartLightOverlayConfig config, Minecraft client) {
		return switch (config.numberOrientation) {
			case FACING_NORTH -> 0f;
			case FACING_WEST -> 90f;
			case FACING_SOUTH -> 180f;
			case FACING_EAST -> 270f;
			case FOLLOW_PLAYER_SMOOTH -> 180f - client.gameRenderer.mainCamera().yRot();
			// Snapped to the nearest quarter turn so the numbers hold still while you look around and
			// only flip at the diagonals, rather than continuously spinning under the crosshair.
			case FOLLOW_PLAYER_SNAPPED -> 180f - Math.round(client.gameRenderer.mainCamera().yRot() / 90f) * 90f;
		};
	}

	private static boolean isShown(Severity severity, SmartLightOverlayConfig.DisplayMode mode) {
		return switch (mode) {
			case ALL -> true;
			case ORANGE_AND_RED -> severity != Severity.SAFE;
			case RED_ONLY -> severity == Severity.SEVERE;
		};
	}

	static int colorFor(Severity severity, boolean nether) {
		if (nether) {
			return switch (severity) {
				case SEVERE -> COLOR_BLUE;
				case MEDIUM -> COLOR_RED;
				case SAFE -> COLOR_ORANGE; // Nether's "can't spawn" tier does not exist - still colored
			};
		}
		return switch (severity) {
			case SEVERE -> COLOR_RED;
			case MEDIUM -> COLOR_ORANGE;
			case SAFE -> COLOR_GREEN;
		};
	}

	private static int brighten(int rgb) {
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		r += (int) ((255 - r) * BRIGHTEN_AMOUNT);
		g += (int) ((255 - g) * BRIGHTEN_AMOUNT);
		b += (int) ((255 - b) * BRIGHTEN_AMOUNT);
		return (r << 16) | (g << 8) | b;
	}

	// EXPERIMENTAL. Mirrors vanilla's own TextFeatureRenderer.buildGroup (decompile-verified) - the
	// two-pass 8x outline + fill split when outlineColor != 0, glyphs grouped by font page via
	// TextRenderable.Styled/TextRenderable.renderType(SEE_THROUGH) - except each page's batch is
	// submitted through our fog-free/depth-tested RenderType (see noFogVariant) via
	// submitCustomGeometry instead of vanilla's normal submitText path, which is hardcoded to only
	// the three built-in Font.DisplayMode pipelines and can't be pointed at a custom one.
	private void submitFogFreeText(SubmitNodeCollector submitNodeCollector, PoseStack poseStack, Font font,
			float x, float y, FormattedCharSequence visualText, boolean dropShadow, int lightCoords, int color,
			int backgroundColor, int outlineColor) {
		Map<RenderType, List<TextRenderable>> batches = new LinkedHashMap<>();
		Font.GlyphVisitor collector = new Font.GlyphVisitor() {
			@Override
			public void acceptRenderable(TextRenderable renderable) {
				RenderType page = renderable.renderType(Font.DisplayMode.SEE_THROUGH);
				batches.computeIfAbsent(page, unused -> new ArrayList<>()).add(renderable);
			}
		};

		if (outlineColor != 0) {
			font.prepare8xTextOutline(visualText, x, y, outlineColor).visit(collector);
		}
		font.prepareText(visualText, x, y, color, dropShadow, false, backgroundColor).visit(collector);

		for (Map.Entry<RenderType, List<TextRenderable>> entry : batches.entrySet()) {
			RenderType fogFreeType = noFogVariant(entry.getKey());
			List<TextRenderable> renderables = entry.getValue();
			submitNodeCollector.submitCustomGeometry(poseStack, fogFreeType, (pose, consumer) -> {
				Matrix4fc matrix = pose.pose();
				for (TextRenderable renderable : renderables) {
					renderable.render(matrix, consumer, lightCoords, false);
				}
			});
		}
	}

	// Builds (once per font page, then cached) a RenderType identical to vanilla's own
	// TEXT_PIPELINE_NO_FOG-equivalent text_see_through, bound to the same font-sheet texture as the
	// given vanilla SEE_THROUGH RenderType - read via the access-widened RenderType.state/
	// RenderSetup.textures fields rather than guessing an Identifier, so this stays correct even if
	// a resource pack changes the font's glyph sheet(s).
	private RenderType noFogVariant(RenderType vanillaSeeThrough) {
		return noFogTypeCache.computeIfAbsent(vanillaSeeThrough, type -> {
			Identifier texture = type.state.textures.get("Sampler0").location();
			RenderSetup setup = RenderSetup.builder(TEXT_PIPELINE_NO_FOG)
					.withTexture("Sampler0", texture)
					.createRenderSetup();
			return RenderType.create("smartlightoverlay_text_no_fog", setup);
		});
	}

	// Entry point for EXPERIMENTAL_TEXTURE_ATLAS, called from the very end of LevelRenderer#render
	// (see LevelRendererMixin for why it can't be any of the Fabric LevelRenderEvents, or any
	// earlier point in the frame). By this point the frame graph is done and its main handle has
	// been dropped, so the draw goes straight to gameRenderer.mainRenderTarget() - which is the same
	// object the frame graph imported as "main", now holding the finished image.
	public void renderTextureAtlasPass(CameraRenderState cameraState, Matrix4fc modelViewMatrix) {
		if (cachedCandidates.isEmpty() && cachedCropCandidates.isEmpty()) {
			return;
		}

		Minecraft client = Minecraft.getInstance();
		ClientLevel level = client.level;
		if (level == null) {
			return;
		}

		SmartLightOverlayConfig config = SmartLightOverlayClient.config();
		if (config.renderPipelineMode != SmartLightOverlayConfig.RenderPipelineMode.EXPERIMENTAL_TEXTURE_ATLAS) {
			return;
		}

		boolean nether = level.dimension() == Level.NETHER;
		SmartLightOverlayConfig.DisplayMode mode = nether ? config.preferredModeNether : config.preferredModeOverworldEnd;

		renderTextureAtlas(client, level, config, mode, nether, cameraState.pos, modelViewMatrix);
	}

	// EXPERIMENTAL. See the field comment above TEX_ATLAS_PIPELINE for why this mode exists and how
	// it differs from the other two. Two draw calls per frame (background box, then glyphs) instead
	// of one per candidate - a plain BufferBuilder holding every candidate's quad, uploaded and drawn
	// once, mirroring MiniHud's own batching (one BufferBuilder per overlay layer per frame). No
	// PoseStack involved - see the comment on addFlatQuad for why.
	private void renderTextureAtlas(Minecraft client, ClientLevel level, SmartLightOverlayConfig config,
			SmartLightOverlayConfig.DisplayMode mode, boolean nether, Vec3 cameraPos, Matrix4fc modelViewMatrix) {
		GpuDevice device = RenderSystem.tryGetDevice();
		if (device == null) {
			return;
		}

		List<Marker> markers = buildMarkers(level, config, nether, mode);
		if (markers.isEmpty()) {
			return;
		}

		boolean dot = config.showDotsInsteadOfNumbers;
		boolean bright = config.brightText;
		boolean bothMode = !dot && config.overlayDisplayMode == SmartLightOverlayConfig.LightDisplayMode.BOTH;

		float half = (dot ? ATLAS_DOT_HALF_SIZE : ATLAS_QUAD_HALF_SIZE) * config.textScale;
		// BOTH mode shrinks each of the two quads, same idea as TWO_LINE_SCALE for the text modes -
		// this is what every size/position below is computed from instead of half directly.
		float itemHalf = bothMode ? half * ATLAS_TWO_LINE_SCALE : half;
		float orientation = (float) Math.toRadians(orientationDegrees(config, client));
		float cos = (float) Math.cos(orientation);
		float sin = (float) Math.sin(orientation);

		List<AtlasItem> items = new ArrayList<>(bothMode ? markers.size() * 2 : markers.size());
		for (Marker marker : markers) {
			float x = (float) (marker.pos().getX() + 0.5 - cameraPos.x);
			float y = (float) (marker.pos().getY() + 0.02 - cameraPos.y);
			float z = (float) (marker.pos().getZ() + 0.5 - cameraPos.z);
			if (bothMode) {
				// Offset each quad's center along the same local "reading" axis addRotatedVertex
				// offsets glyph corners along (dx=0, dz=±itemHalf), rotated by the shared cos/sin so
				// the two stacked quads turn together with numberOrientation. Touching edge-to-edge
				// (separation = 2*itemHalf), sky "above" (matches the v0/glyph-top = -Z convention).
				float offsetX = itemHalf * sin;
				float offsetZ = itemHalf * cos;
				items.add(new AtlasItem(x - offsetX, y, z - offsetZ, marker.skyLight(), marker.color()));
				items.add(new AtlasItem(x + offsetX, y, z + offsetZ, marker.blockLight(), marker.color()));
			} else if (dot) {
				items.add(new AtlasItem(x, y, z, 0, marker.color()));
			} else {
				int value = config.overlayDisplayMode == SmartLightOverlayConfig.LightDisplayMode.SKY
						? marker.skyLight()
						: marker.blockLight();
				items.add(new AtlasItem(x, y, z, value, marker.color()));
			}
		}

		// Background box first (drawn behind/below the glyphs, same +bright-mode purpose as the
		// other two modes' outline+background), then the glyphs on top - two separate draw calls
		// since they use different textures. One background box per item, so BOTH mode gets its own
		// backdrop per line rather than one box spanning both.
		if (bright) {
			AbstractTexture backgroundTexture = client.getTextureManager().getTexture(SOLID_TEXTURE);
			AtlasBuffer atlasBuffer = newAtlasBuilder(items.size());
			float backgroundHalf = itemHalf * ATLAS_BACKGROUND_SCALE;
			for (AtlasItem item : items) {
				addFlatQuad(atlasBuffer.builder(), item.x(), item.y() - 0.001f, item.z(), backgroundHalf,
						0f, 0f, 1f, 1f, 0x90000000, cos, sin);
			}
			drawAtlasBuffer(device, "smartlightoverlay:light_level/background", atlasBuffer, backgroundTexture, modelViewMatrix);
		}

		if (bothMode && config.overlayBothModeLabels) {
			// Split into two draw calls, one per texture (SKY_NUMBERS_TEXTURE/BLOCK_NUMBERS_TEXTURE
			// have their own pre-rendered "S"/"B" prefix baked in - see the field comment on
			// SKY_NUMBERS_TEXTURE). items alternates sky/block/sky/block... since the loop above
			// always adds them in that order for bothMode, so index parity tells them apart without
			// needing a field on AtlasItem for it.
			AbstractTexture skyTexture = client.getTextureManager().getTexture(SKY_NUMBERS_TEXTURE);
			AbstractTexture blockTexture = client.getTextureManager().getTexture(BLOCK_NUMBERS_TEXTURE);
			AtlasBuffer skyBuffer = newAtlasBuilder(items.size() / 2);
			AtlasBuffer blockBuffer = newAtlasBuilder(items.size() / 2);
			for (int i = 0; i < items.size(); i++) {
				AtlasItem item = items.get(i);
				int level16 = Math.min(item.value(), 15);
				int col = level16 & 3;
				int row = level16 >> 2;
				float u0 = col * ATLAS_CELL;
				float v0 = row * ATLAS_CELL;
				float u1 = u0 + ATLAS_CELL;
				float v1 = v0 + ATLAS_CELL;
				BufferBuilder target = (i % 2 == 0) ? skyBuffer.builder() : blockBuffer.builder();
				addFlatQuad(target, item.x(), item.y(), item.z(), itemHalf, u0, v0, u1, v1, item.color(), cos, sin);
			}
			drawAtlasBuffer(device, "smartlightoverlay:light_level/glyphs_sky", skyBuffer, skyTexture, modelViewMatrix);
			drawAtlasBuffer(device, "smartlightoverlay:light_level/glyphs_block", blockBuffer, blockTexture, modelViewMatrix);
		} else {
			Identifier glyphTextureId = dot ? DOT_TEXTURE : NUMBERS_TEXTURE;
			AbstractTexture glyphTexture = client.getTextureManager().getTexture(glyphTextureId);
			AtlasBuffer atlasBuffer = newAtlasBuilder(items.size());
			for (AtlasItem item : items) {
				float u0 = 0f;
				float v0 = 0f;
				float u1 = 1f;
				float v1 = 1f;
				if (!dot) {
					// BOTH mode with labels off draws plain, identical digits on both lines - the
					// two are told apart by position (top/bottom) only.
					int level16 = Math.min(item.value(), 15);
					int col = level16 & 3;
					int row = level16 >> 2;
					u0 = col * ATLAS_CELL;
					v0 = row * ATLAS_CELL;
					u1 = u0 + ATLAS_CELL;
					v1 = v0 + ATLAS_CELL;
				}
				addFlatQuad(atlasBuffer.builder(), item.x(), item.y(), item.z(), itemHalf, u0, v0, u1, v1, item.color(), cos, sin);
			}
			drawAtlasBuffer(device, "smartlightoverlay:light_level/glyphs", atlasBuffer, glyphTexture, modelViewMatrix);
		}
	}

	// One quad ready to draw in EXPERIMENTAL_TEXTURE_ATLAS mode, in camera-relative world
	// coordinates - flattened from Marker (1 item per marker normally, 2 in BOTH mode) so the
	// background and glyph passes below iterate the same list without re-deriving positions twice.
	private record AtlasItem(float x, float y, float z, int value, int color) {
	}

	// Pairs a BufferBuilder with the ByteBufferBuilder backing it. ByteBufferBuilder is a separate
	// AutoCloseable that owns the actual off-heap allocation (MemoryUtil-backed); the MeshData/Result
	// that BufferBuilder.build() later returns only wraps a *view* into that memory and its close()
	// is bookkeeping only, it never frees the pointer (bytecode-verified against ByteBufferBuilder.java
	// - Result.close() just decrements an outstanding-result counter, ByteBufferBuilder.close() is the
	// one that calls MemoryUtil's allocator.free). Leaving that unclosed - as this code used to - leaked
	// native memory every frame this render path ran.
	private record AtlasBuffer(ByteBufferBuilder alloc, BufferBuilder builder) {
	}

	private static AtlasBuffer newAtlasBuilder(int candidateCount) {
		ByteBufferBuilder alloc =
				new ByteBufferBuilder(DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize() * 4 * Math.max(candidateCount, 1));
		return new AtlasBuffer(alloc, new BufferBuilder(alloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR));
	}

	// A flat (constant-Y), north-up quad - no rotation needed unlike the font-glyph modes, since a
	// plain textured quad has no "reading direction" to get wrong (matches MiniHud's own NORTH-case
	// vertex layout in OverlayRendererLightLevel#renderLightLevelTextureColor, decompile-verified).
	// No PoseStack/Matrix4f involved: x/y/z are already fully camera-relative (computed by directly
	// subtracting cameraPos in renderTextureAtlas, matching MiniHud's own approach exactly - it uses
	// a bare, never-transformed PoseStack for this same reason) - the real camera view/rotation is
	// applied once, separately, via the DynamicTransforms GPU uniform in drawAtlasBuffer. Also
	// passing these through context.poseStack()'s pose here (an earlier, wrong attempt) applied that
	// same camera transform a second time on top, which is what turned every quad into one giant,
	// floor-covering, wrongly-placed shape.
	// The numberOrientation spin is baked into the corner offsets here rather than applied as a
	// matrix like the text modes do, since this path deliberately has no PoseStack. cos/sin follow
	// the same convention as Axis.YP.rotationDegrees so both paths land on the same result: the
	// v0 (glyph-top) corners sit at -Z when the angle is zero, and rotate from there.
	private static void addFlatQuad(BufferBuilder builder, float x, float y, float z, float half,
			float u0, float v0, float u1, float v1, int color, float cos, float sin) {
		addRotatedVertex(builder, x, y, z, -half, -half, cos, sin, u0, v0, color);
		addRotatedVertex(builder, x, y, z, -half, half, cos, sin, u0, v1, color);
		addRotatedVertex(builder, x, y, z, half, half, cos, sin, u1, v1, color);
		addRotatedVertex(builder, x, y, z, half, -half, cos, sin, u1, v0, color);
	}

	private static void addRotatedVertex(BufferBuilder builder, float x, float y, float z, float dx, float dz,
			float cos, float sin, float u, float v, int color) {
		builder.addVertex(x + dx * cos + dz * sin, y, z - dx * sin + dz * cos).setUv(u, v).setColor(color);
	}

	// Manual upload + GPU draw, mirroring MiniHud's RenderObjectVbo#drawInternal (decompiled from its
	// actual jar) - deliberately NOT going through SubmitNodeCollector/submitCustomGeometry, see the
	// field comment above TEX_ATLAS_PIPELINE for why. Builds a fresh, transient vertex buffer every
	// call rather than caching/reusing one across frames like RenderObjectVbo does - simpler and
	// lower-risk to reason about without being able to test in-game, at the cost of a GPU buffer
	// alloc+upload per draw call (two per frame, whenever this mode is active); revisit only if that
	// ever turns out to be a measurable performance problem.
	private static void drawAtlasBuffer(GpuDevice device, String label, AtlasBuffer atlasBuffer, AbstractTexture texture,
			Matrix4fc modelViewMatrix) {
		// Declaration order matters: try-with-resources closes in reverse, so the MeshData/Result view
		// is closed first and the ByteBufferBuilder's actual native allocation is freed after.
		try (ByteBufferBuilder alloc = atlasBuffer.alloc(); MeshData meshData = atlasBuffer.builder().build()) {
			if (meshData == null) {
				return;
			}
			CommandEncoder encoder = device.createCommandEncoder();
			// USAGE_COPY_DST is required alongside USAGE_VERTEX - writeToBuffer is a copy under the
			// hood, and a buffer that isn't flagged as a copy destination throws IllegalStateException
			// at draw time ("Buffer needs USAGE_COPY_DST to be a destination for a copy").
			GpuBuffer vertexBuffer = device.createBuffer(() -> label + " VertexBuffer",
					GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST,
					(long) meshData.vertexBuffer().remaining());
			try {
				encoder.writeToBuffer(vertexBuffer.slice(), meshData.vertexBuffer());

				RenderSystem.AutoStorageIndexBuffer indexBuffer = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
				int indexCount = meshData.drawState().indexCount();
				GpuBuffer indices = indexBuffer.getBuffer(indexCount);

				RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
				GpuTextureView colorView = target.getColorTextureView();
				GpuTextureView depthView = target.hasDepth() ? target.getDepthTextureView() : null;

				GpuBufferSlice transform = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(modelViewMatrix));
				try (RenderPass pass = encoder.createRenderPass(() -> label, colorView, Optional.empty(), depthView,
						OptionalDouble.empty())) {
					// setPipeline now wants a CompiledRenderPipeline, not the RenderPipeline descriptor
					// directly - RenderSystem.getCompiledPipeline resolves (and caches) that for us.
					pass.setPipeline(RenderSystem.getCompiledPipeline(TEX_ATLAS_PIPELINE));
					RenderSystem.bindDefaultUniforms(pass);
					pass.setUniform("DynamicTransforms", transform);
					pass.setVertexBuffer(0, vertexBuffer.slice());
					pass.setIndexBuffer(indices, indexBuffer.type());
					// bindTexture was folded into the setUniform overload set.
					pass.setUniform("Sampler0", texture.getTextureView(), texture.getSampler());
					pass.drawIndexed(indexCount, 1, 0, 0, 0);
				}
			} finally {
				vertexBuffer.close();
			}
		}
	}
}
