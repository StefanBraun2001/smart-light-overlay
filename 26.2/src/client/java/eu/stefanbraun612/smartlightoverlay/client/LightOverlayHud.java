package eu.stefanbraun612.smartlightoverlay.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import eu.stefanbraun612.smartlightoverlay.client.config.SmartLightOverlayConfig;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Scans nearby blocks for hostile-mob spawn candidates and draws the block-light level
 * over each one, colored by how dangerous/spawnable that spot currently is. The scan is
 * periodic (config-driven), not per-frame - see {@link #tick(Minecraft)}. Rendering submits
 * depth-tested, flat world-space text laid on the block's top face (not camera-billboarded),
 * the same primitive/approach vanilla uses for sign text, so numbers are occluded by terrain,
 * shrink with distance, and are skewed by perspective like a real object on the ground.
 */
public class LightOverlayHud {

	private static final int COLOR_GREEN = 0x55FF55;
	private static final int COLOR_ORANGE = 0xFF8800;
	private static final int COLOR_RED = 0xFF5555;
	private static final int COLOR_BLUE = 0x5599FF;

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

	private enum Severity {
		SAFE,
		MEDIUM,
		SEVERE
	}

	private record Candidate(BlockPos pos, int blockLight, Severity severity) {
	}

	private List<Candidate> cachedCandidates = List.of();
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
			lastScanPos = null;
			return;
		}

		SmartLightOverlayConfig config = SmartLightOverlayClient.config();
		boolean nether = level.dimension() == Level.NETHER;
		boolean visible = config.autoToggleViaHeldLightSource
				? isHoldingLightSourceEitherHand(player)
				: (nether ? config.overlayEnabledNether : config.overlayEnabledOverworldEnd);
		if (!visible) {
			cachedCandidates = List.of();
			lastScanPos = null;
			return;
		}

		BlockPos currentPos = BlockPos.containing(player.getX(), player.getY(), player.getZ());
		ticksSinceScan++;
		boolean moved = !currentPos.equals(lastScanPos);
		if (moved || ticksSinceScan >= config.scanIntervalTicks) {
			lastScanPos = currentPos;
			ticksSinceScan = 0;
			cachedCandidates = scan(level, currentPos, config);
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

	private List<Candidate> scan(ClientLevel level, BlockPos center, SmartLightOverlayConfig config) {
		List<Candidate> result = new ArrayList<>();
		boolean nether = level.dimension() == Level.NETHER;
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

					Candidate candidate = evaluate(level, pos, nether);
					if (candidate != null) {
						result.add(candidate);
					}
				}
			}
		}
		return result;
	}

	private Candidate evaluate(ClientLevel level, BlockPos pos, boolean nether) {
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
			return null;
		}

		BlockPos above = pos.above();
		BlockState bodyState = level.getBlockState(pos);
		BlockState headState = level.getBlockState(above);
		if (!isPassable(level, pos, bodyState) || !isPassable(level, above, headState)) {
			return null;
		}

		int blockLight = level.getBrightness(LightLayer.BLOCK, pos);
		Severity severity;
		if (nether) {
			if (blockLight <= 7) {
				severity = Severity.SEVERE;
			} else if (blockLight <= 11) {
				severity = Severity.MEDIUM;
			} else {
				severity = Severity.SAFE; // tier-wise only - still gets its own (orange) color
			}
		} else if (level.dimension() == Level.END) {
			// The End has no sky light source at all, so the night-only (orange/MEDIUM) distinction
			// is meaningless there - don't rely on whatever getBrightness(SKY, pos) happens to
			// return, just collapse straight to the two-tier red/green split used everywhere else
			// that lacks a sky-light concept.
			severity = blockLight == 0 ? Severity.SEVERE : Severity.SAFE;
		} else {
			int skyLight = level.getBrightness(LightLayer.SKY, pos);
			if (blockLight == 0 && skyLight == 0) {
				severity = Severity.SEVERE;
			} else if (blockLight == 0) {
				severity = Severity.MEDIUM;
			} else {
				severity = Severity.SAFE;
			}
		}

		return new Candidate(pos, blockLight, severity);
	}

	private static boolean isPassable(ClientLevel level, BlockPos pos, BlockState state) {
		// Real vanilla clearance only requires the space isn't a *full* solid cube, not that it's
		// completely empty - a thin obstruction (e.g. the top half of a trapdoor, a carpet, a
		// pressure plate) still leaves room for a mob and vanilla allows spawning there. Requiring
		// a literally empty collision shape was too strict and wrongly excluded those spots.
		return !state.isCollisionShapeFullBlock(level, pos) && state.getFluidState().isEmpty();
	}

	public void render(LevelRenderContext context) {
		if (cachedCandidates.isEmpty()) {
			return;
		}

		Minecraft client = Minecraft.getInstance();
		ClientLevel level = client.level;
		if (level == null) {
			return;
		}

		SmartLightOverlayConfig config = SmartLightOverlayClient.config();
		boolean nether = level.dimension() == Level.NETHER;
		SmartLightOverlayConfig.DisplayMode mode = nether ? config.preferredModeNether : config.preferredModeOverworldEnd;

		CameraRenderState cameraRenderState = context.levelState().cameraRenderState;
		Vec3 cameraPos = cameraRenderState.pos;
		PoseStack poseStack = context.poseStack();
		SubmitNodeCollector submitNodeCollector = context.submitNodeCollector();

		Font font = client.font;
		float scale = BASE_TEXT_SCALE * config.textScale;

		for (Candidate candidate : cachedCandidates) {
			if (!isShown(candidate.severity(), mode)) {
				continue;
			}
			// COLOR_* constants are plain 0xRRGGBB with no alpha byte - submitText's raw "color"
			// argument needs full 0xAARRGGBB (alpha 0x00 makes the glyph fill fully transparent,
			// which is why earlier builds showed solid dark plates with no visible digits: the
			// text itself was invisible while some other part of the quad still drew).
			int rgb = colorFor(candidate.severity(), nether);
			// A flat saturated fill alone didn't read as "brighter" against grass - lighten toward
			// white too, on top of the outline/background/shadow below.
			if (config.brightText) {
				rgb = brighten(rgb);
			}
			int color = 0xFF000000 | rgb;
			// Sit the number right on the block's top surface (like Lighty/MiniHud), not
			// floating at the air-block's vertical center - a small offset avoids z-fighting
			// with the floor block itself.
			BlockPos pos = candidate.pos();
			double worldX = pos.getX() + 0.5;
			double worldY = pos.getY() + 0.02;
			double worldZ = pos.getZ() + 0.5;

			boolean dot = config.showDotsInsteadOfNumbers;
			String label = dot ? DOT_GLYPH : String.valueOf(candidate.blockLight());
			Component text = Component.literal(label)
					.withStyle(Style.EMPTY.withColor(TextColor.fromRgb(color)));
			FormattedCharSequence visualText = text.getVisualOrderText();

			// "Bright" mode adds a solid black outline and a semi-opaque background box
			// (MiniHud-style) for contrast against busy terrain, plus a drop shadow - purely
			// cosmetic, no effect on which candidates are shown.
			int outlineColor = config.brightText ? 0xFF000000 : 0;
			int backgroundColor = config.brightText ? 0x90000000 : 0;
			boolean dropShadow = config.brightText;
			float candidateScale = dot ? scale * DOT_SCALE_BOOST : scale;

			// Center on both axes: x by glyph width (as before); y by half the line height, since
			// submitText's local y=0 anchors the text's *top* edge at the translated origin rather
			// than centering it - left uncorrected before, which is what made numbers render
			// noticeably off-center on their block.
			float x = -font.width(visualText) / 2f;
			float y = -font.lineHeight / 2f;

			poseStack.pushPose();
			poseStack.translate(worldX - cameraPos.x, worldY - cameraPos.y, worldZ - cameraPos.z);
			poseStack.mulPose(Axis.XP.rotationDegrees(ROTATION_DEGREES));
			poseStack.scale(candidateScale, candidateScale, candidateScale);
			submitNodeCollector.submitText(poseStack, x, y, visualText, dropShadow, Font.DisplayMode.POLYGON_OFFSET,
					LightCoordsUtil.FULL_BRIGHT, color, backgroundColor, outlineColor);
			poseStack.popPose();
		}
	}

	private static boolean isShown(Severity severity, SmartLightOverlayConfig.DisplayMode mode) {
		return switch (mode) {
			case ALL -> true;
			case ORANGE_AND_RED -> severity != Severity.SAFE;
			case RED_ONLY -> severity == Severity.SEVERE;
		};
	}

	private static int colorFor(Severity severity, boolean nether) {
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
}
