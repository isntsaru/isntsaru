package com.soarclient.gui.edithud;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.lwjgl.glfw.GLFW;

import com.soarclient.Soar;
import com.soarclient.gui.api.SimpleSoarGui;
import com.soarclient.gui.edithud.api.GrabOffset;
import com.soarclient.gui.edithud.api.HUDCore;
import com.soarclient.gui.edithud.api.SnappingLine;
import com.soarclient.logger.SoarLogger;
import com.soarclient.management.config.ConfigType;
import com.soarclient.management.mod.api.Position;
import com.soarclient.management.mod.api.hud.HUDMod;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.objects.ObjectObjectImmutablePair;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

public class GuiEditHUD extends SimpleSoarGui {

	private static final float SCALE_CHANGE_AMOUNT = 0.1F;
	private static final float DEFAULT_LINE_WIDTH = 0.5F;
	private static final long DRAG_LOG_INTERVAL_MS = 250L;

	private final Screen prevScreen;
	private final List<HUDMod> mods;
	private final int snappingDistance;

	private Optional<ObjectObjectImmutablePair<HUDMod, GrabOffset>> selectedMod;
	private boolean snapping;
	private long lastDragLogTime;

	public GuiEditHUD(Screen prevScreen) {
		super(true);
		this.prevScreen = prevScreen;
		this.snappingDistance = 6;
		this.mods = initializeMods();
		this.selectedMod = Optional.empty();
		HUDCore.isEditing = true;
		SoarLogger.info("HUD", "Entered HUD editor with " + mods.size() + " registered HUD mods");
	}

	private List<HUDMod> initializeMods() {
		List<HUDMod> modsList = new ArrayList<>(Soar.getInstance().getModManager().getHUDMods());
		Collections.reverse(modsList);
		return modsList;
	}

	@Override
	public void draw(double mouseX, double mouseY) {
		selectedMod.ifPresent(mod -> updateModPosition(mod, mouseX, mouseY));
		renderEditorMods();
		drawEditorOverlays(mouseX, mouseY);
	}

	@Override
	public void drawAfterSkia(DrawContext context, double mouseX, double mouseY) {
		for (HUDMod mod : getRenderOrder()) {
			mod.renderEditorHotbarPreview(context);
		}
	}

	@Override
	public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (selectedMod.isEmpty()) {
			handleMouseWheel(mouseX, mouseY, verticalAmount);
		}
	}

	@Override
	public void mousePressed(double mouseX, double mouseY, int button) {
		getHoveredMod(mouseX, mouseY).ifPresent(mod -> {
			mod.ensureEditorBounds();

			if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
				mod.getPosition().setScale(1.0F);
				mod.ensureEditorBounds();
				SoarLogger.info("HUD", "Reset editor scale " + mod.getRawName() + " bounds=" + formatBounds(mod));
				return;
			}

			GrabOffset offset = new GrabOffset((float) (mouseX - mod.getPosition().getX()),
					(float) (mouseY - mod.getPosition().getY()));
			selectedMod = Optional.of(ObjectObjectImmutablePair.of(mod, offset));
			snapping = button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
			lastDragLogTime = 0L;
			SoarLogger.info("HUD", "Drag start " + mod.getRawName() + " bounds=" + formatBounds(mod));
		});
	}

	@Override
	public void mouseReleased(double mouseX, double mouseY, int button) {
		selectedMod.ifPresent(pair -> SoarLogger.info("HUD", "Drag end " + pair.left().getRawName() + " bounds="
				+ formatBounds(pair.left())));
		selectedMod = Optional.empty();
		Soar.getInstance().getConfigManager().save(ConfigType.MOD);
	}

	@Override
	public void keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
			HUDCore.isEditing = false;
			SoarLogger.info("HUD", "Exited HUD editor");
			Soar.getInstance().getConfigManager().save(ConfigType.MOD);
			client.setScreen(prevScreen);
		}
	}

	private void renderEditorMods() {
		List<HUDMod> renderOrder = getRenderOrder();

		for (HUDMod mod : renderOrder) {
			mod.ensureEditorBounds();
			mod.renderEditorPreview();
		}

		for (HUDMod mod : renderOrder) {
			mod.renderEditorPostPreview();
		}
	}

	private void drawEditorOverlays(double mouseX, double mouseY) {
		Optional<HUDMod> hoveredMod = getHoveredMod(mouseX, mouseY);
		HUDMod selected = selectedMod.map(pair -> pair.left()).orElse(null);

		for (HUDMod mod : getRenderOrder()) {
			boolean hovered = hoveredMod.map(mod::equals).orElse(false);
			boolean isSelected = mod.equals(selected);
			mod.drawEditorOverlay(hovered, isSelected, isSelected && selectedMod.isPresent());
		}
	}

	private void updateModPosition(ObjectObjectImmutablePair<HUDMod, GrabOffset> mod, double mouseX, double mouseY) {
		setHudPositions(mod, mouseX, mouseY, snapping, DEFAULT_LINE_WIDTH);
	}

	private void handleMouseWheel(double mouseX, double mouseY, double amount) {
		getHoveredMod(mouseX, mouseY).ifPresent(mod -> {
			mod.ensureEditorBounds();
			Position position = mod.getPosition();
			float currentScale = position.getScale();
			float newScale = calculateNewScale(currentScale, amount);
			if (currentScale == newScale) {
				return;
			}

			position.setScale(newScale);
			mod.ensureEditorBounds();
			SoarLogger.info("HUD", "Scale " + mod.getRawName() + " -> " + newScale + " bounds=" + formatBounds(mod));
			Soar.getInstance().getConfigManager().save(ConfigType.MOD);
		});
	}

	private float calculateNewScale(float currentScale, double wheelDelta) {
		float change = wheelDelta > 0 ? SCALE_CHANGE_AMOUNT : -SCALE_CHANGE_AMOUNT;
		float newScale = currentScale + change;
		return Math.round(newScale * 10.0F) / 10.0F;
	}

	private Optional<HUDMod> getHoveredMod(double mouseX, double mouseY) {
		return mods.stream().filter(mod -> isModInteractable(mod) && isInside(mod, mouseX, mouseY)).findFirst();
	}

	private boolean isModInteractable(HUDMod mod) {
		return mod.isEnabled() && !mod.isHidden() && mod.isMovable();
	}

	private boolean isInside(HUDMod mod, double mouseX, double mouseY) {
		mod.ensureEditorBounds();
		Position position = mod.getPosition();
		float width = mod.getEditorPreviewWidth();
		float height = mod.getEditorPreviewHeight();
		return mouseX >= position.getX() && mouseX <= position.getX() + width && mouseY >= position.getY()
				&& mouseY <= position.getY() + height;
	}

	private void setHudPositions(ObjectObjectImmutablePair<HUDMod, GrabOffset> modPair, double mouseX, double mouseY,
			boolean snap, float lineWidth) {
		HUDMod mod = modPair.left();
		mod.ensureEditorBounds();

		GrabOffset offset = modPair.right();
		Position position = mod.getPosition();
		float width = mod.getEditorPreviewWidth();
		float height = mod.getEditorPreviewHeight();

		float x = (float) (mouseX - offset.getX());
		float y = (float) (mouseY - offset.getY());

		if (snap) {
			x = getXSnapping(lineWidth, x, width, true);
			y = getYSnapping(lineWidth, y, height, true);
		}

		float maxX = Math.max(0.0F, client.getWindow().getScaledWidth() - width);
		float maxY = Math.max(0.0F, client.getWindow().getScaledHeight() - height);
		x = clamp(x, 0.0F, maxX);
		y = clamp(y, 0.0F, maxY);

		position.setPosition(x, y);
		logDragUpdate(mod, x, y, width, height);
	}

	private float getXSnapping(float lineWidth, float x, float width, boolean multipleSides) {
		return getSnappingPosition(getXSnappingLines(), x, width, multipleSides, lineWidth, true);
	}

	private float getYSnapping(float lineWidth, float y, float height, boolean multipleSides) {
		return getSnappingPosition(getYSnappingLines(), y, height, multipleSides, lineWidth, false);
	}

	private float getSnappingPosition(FloatArrayList lines, float position, float size, boolean multipleSides,
			float lineWidth, boolean isHorizontal) {
		List<SnappingLine> snappingLines = findClosestSnappingLines(lines, position, size, multipleSides);

		if (snappingLines.isEmpty()) {
			return position;
		}

		snappingLines.forEach(line -> line.drawLine(lineWidth, isHorizontal));
		return snappingLines.get(0).getPosition();
	}

	private List<SnappingLine> findClosestSnappingLines(FloatArrayList lines, float position, float size,
			boolean multipleSides) {
		List<SnappingLine> snappingLines = new ArrayList<>();
		float closest = snappingDistance;

		for (Float line : lines) {
			SnappingLine snappingLine = new SnappingLine(line, position, size, multipleSides);
			float distance = snappingLine.getDistance();

			if (Math.round(distance) == Math.round(closest)) {
				snappingLines.add(snappingLine);
			} else if (distance < closest) {
				closest = distance;
				snappingLines.clear();
				snappingLines.add(snappingLine);
			}
		}

		return snappingLines;
	}

	private FloatArrayList getXSnappingLines() {
		return getSnappingLines(true);
	}

	private FloatArrayList getYSnappingLines() {
		return getSnappingLines(false);
	}

	private FloatArrayList getSnappingLines(boolean isHorizontal) {
		FloatArrayList lines = new FloatArrayList();

		lines.add(isHorizontal ? client.getWindow().getScaledWidth() / 2F : client.getWindow().getScaledHeight() / 2F);

		mods.stream()
				.filter(mod -> isModInteractable(mod) && !selectedMod.map(pair -> pair.left().equals(mod)).orElse(false))
				.forEach(mod -> {
					mod.ensureEditorBounds();
					Position position = mod.getPosition();
					float width = mod.getEditorPreviewWidth();
					float height = mod.getEditorPreviewHeight();
					if (isHorizontal) {
						lines.add(position.getX());
						lines.add(position.getX() + width / 2F);
						lines.add(position.getX() + width);
					} else {
						lines.add(position.getY());
						lines.add(position.getY() + height / 2F);
						lines.add(position.getY() + height);
					}
				});

		return lines;
	}

	private void logDragUpdate(HUDMod mod, float x, float y, float width, float height) {
		long now = System.currentTimeMillis();
		if (now - lastDragLogTime < DRAG_LOG_INTERVAL_MS) {
			return;
		}

		lastDragLogTime = now;
		SoarLogger.info("HUD", "Drag update " + mod.getRawName() + " -> " + Math.round(x) + "," + Math.round(y)
				+ " " + Math.round(width) + "x" + Math.round(height));
	}

	private List<HUDMod> getRenderOrder() {
		List<HUDMod> renderOrder = new ArrayList<>();
		HUDMod selected = selectedMod.map(pair -> pair.left()).orElse(null);

		for (HUDMod mod : mods) {
			if (!isModInteractable(mod) || mod.equals(selected)) {
				continue;
			}
			renderOrder.add(mod);
		}

		if (selected != null && isModInteractable(selected)) {
			renderOrder.add(selected);
		}

		return renderOrder;
	}

	private float clamp(float value, float min, float max) {
		return Math.max(min, Math.min(max, value));
	}

	private String formatBounds(HUDMod mod) {
		Position position = mod.getPosition();
		return Math.round(position.getX()) + "," + Math.round(position.getY()) + " "
				+ Math.round(mod.getEditorPreviewWidth()) + "x" + Math.round(mod.getEditorPreviewHeight());
	}
}
