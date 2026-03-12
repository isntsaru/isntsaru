package com.soarclient.management.mod.api.hud;

import java.awt.Color;
import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.soarclient.Soar;
import com.soarclient.event.Event;
import com.soarclient.event.EventBus;
import com.soarclient.event.client.RenderHotbarEvent;
import com.soarclient.event.client.RenderSkiaEvent;
import com.soarclient.event.client.RenderSkiaPostEvent;
import com.soarclient.gui.edithud.api.HUDCore;
import com.soarclient.logger.SoarLogger;
import com.soarclient.management.mod.Mod;
import com.soarclient.management.mod.ModCategory;
import com.soarclient.management.mod.api.Position;
import com.soarclient.management.mod.api.hud.design.HUDDesign;
import com.soarclient.skia.Skia;
import com.soarclient.skia.font.Fonts;

import io.github.humbleui.skija.Font;
import net.minecraft.client.gui.DrawContext;

public abstract class HUDMod extends Mod {

	private static final float MIN_EDITOR_INTERACTION_WIDTH = 16.0F;
	private static final float MIN_EDITOR_INTERACTION_HEIGHT = 16.0F;
	private static final Map<Class<?>, Map<Class<? extends Event>, List<Field>>> EDITOR_EVENT_FIELDS = new ConcurrentHashMap<>();

	protected Position position;

	private boolean firstDrawLogged;
	private boolean editorFallbackLogged;
	private boolean editorAuxIssueLogged;

	public HUDMod(String name, String description, String icon) {
		super(name, description, icon, ModCategory.HUD);
		this.position = new Position(100, 100, 0, 0);
		this.setMovable(true);
		resetDebugState();
	}

	@Override
	public void onEnable() {
		resetDebugState();
		super.onEnable();
	}

	@Override
	public void onDisable() {
		resetDebugState();
		super.onDisable();
	}

	public void begin() {
		logFirstDrawIfNeeded("begin");
		Skia.save();
		Skia.scale(position.getX(), position.getY(), position.getScale());
	}

	public void finish() {
		Skia.restore();
	}

	public void drawBackground(float x, float y, float width, float height) {
		getDesign().drawBackground(x, y, width, height, getRadius());
	}

	public void drawBlurBackground(float x, float y, float width, float height) {
		boolean drewBlur = Skia.drawRoundedBlur(x, y, width, height, getRadius());
		Skia.drawShadow(x, y, width, height, getRadius());
		if (!drewBlur) {
			Skia.drawRoundedRect(x, y, width, height, getRadius(), new Color(0, 0, 0, 100));
		}
	}

	public void drawText(String text, float x, float y, Font font) {
		getDesign().drawText(text, x, y, font);
	}

	public boolean renderEditorPreview() {
		logFirstDrawIfNeeded("editor-preview");

		try {
			boolean rendered = dispatchEditorEvent(new RenderSkiaEvent());
			if (rendered && hasValidEditorBounds()) {
				clampEditorPosition(position.getWidth(), position.getHeight());
				return true;
			}
			logEditorFallback("bounds");
		} catch (Throwable throwable) {
			logEditorFallback("render:" + throwable.getClass().getSimpleName());
		}

		drawEditorFallbackPreview();
		return false;
	}

	public void renderEditorPostPreview() {
		try {
			dispatchEditorEvent(new RenderSkiaPostEvent());
		} catch (Throwable throwable) {
			logEditorAuxIssue("post:" + throwable.getClass().getSimpleName());
		}
	}

	public void renderEditorHotbarPreview(DrawContext context) {
		if (context == null) {
			return;
		}

		try {
			dispatchEditorEvent(new RenderHotbarEvent(context, 0.0F));
		} catch (Throwable throwable) {
			logEditorAuxIssue("hotbar:" + throwable.getClass().getSimpleName());
		}
	}

	public void drawEditorOverlay(boolean hovered, boolean selected, boolean dragging) {
		if (!hovered && !selected && !dragging) {
			return;
		}

		float x = getX();
		float y = getY();
		float width = getEditorPreviewWidth();
		float height = getEditorPreviewHeight();

		if (!isFiniteDimension(width) || !isFiniteDimension(height)) {
			return;
		}

		Color outline = dragging ? new Color(120, 200, 255, 235)
				: selected ? new Color(120, 200, 255, 205) : new Color(255, 255, 255, 120);
		Color fill = dragging ? new Color(120, 200, 255, 34)
				: selected ? new Color(120, 200, 255, 24) : new Color(255, 255, 255, 12);

		Skia.drawRoundedRect(x, y, width, height, getRadius(), fill);
		Skia.drawOutline(x, y, width, height, getRadius(), dragging ? 2.0F : 1.2F, outline);

		if (selected || dragging) {
			drawEditorBoundsChip(x, y, width, height);
		}
	}

	public void ensureEditorBounds() {
		if (hasValidEditorBounds()) {
			clampEditorPosition(position.getWidth(), position.getHeight());
		}
	}

	public float getEditorPreviewWidth() {
		return hasValidEditorBounds() ? position.getWidth() : getFallbackPreviewWidth();
	}

	public float getEditorPreviewHeight() {
		return hasValidEditorBounds() ? position.getHeight() : getFallbackPreviewHeight();
	}

	public boolean hasValidEditorBounds() {
		return isFiniteDimension(position.getWidth()) && isFiniteDimension(position.getHeight());
	}

	public abstract float getRadius();

	public HUDDesign getDesign() {
		return Soar.getInstance().getModManager().getCurrentDesign();
	}

	public Position getPosition() {
		return position;
	}

	public float getX() {
		return position.getX();
	}

	public float getY() {
		return position.getY();
	}

	protected float getEditorFallbackWidth() {
		return 140.0F;
	}

	protected float getEditorFallbackHeight() {
		return 40.0F;
	}

	private void drawEditorBackground(float x, float y, float width, float height) {
		Skia.drawShadow(x, y, width, height, getRadius());
		Skia.drawRoundedRect(x, y, width, height, getRadius(), new Color(0, 0, 0, 110));
		Skia.drawOutline(x, y, width, height, getRadius(), 1.0F, new Color(255, 255, 255, 36));
	}

	private void drawEditorBoundsChip(float x, float y, float width, float height) {
		String details = getName() + "  " + Math.round(width) + "x" + Math.round(height);
		float chipWidth = Math.max(74.0F, Skia.getTextBounds(details, Fonts.getRegular(8)).getWidth() + 12.0F);
		float chipHeight = 16.0F;
		float chipX = x;
		float chipY = Math.max(0.0F, y - chipHeight - 4.0F);

		Skia.drawRoundedRect(chipX, chipY, chipWidth, chipHeight, 8.0F, new Color(8, 14, 22, 210));
		Skia.drawOutline(chipX, chipY, chipWidth, chipHeight, 8.0F, 1.0F, new Color(120, 200, 255, 180));
		Skia.drawText(details, chipX + 6.0F, chipY + 4.0F, new Color(255, 255, 255, 235), Fonts.getRegular(8));
	}

	private void drawEditorFallbackPreview() {
		float width = getFallbackPreviewWidth();
		float height = getFallbackPreviewHeight();

		applyEditorSize(width, height);

		float x = getX();
		float y = getY();
		drawEditorBackground(x, y, width, height);
		Skia.drawText(getName(), x + 8.0F, y + 8.0F, new Color(255, 255, 255, 235), Fonts.getRegular(10));
		Skia.drawText("fallback preview", x + 8.0F, y + height - 14.0F, new Color(190, 210, 225, 210),
				Fonts.getRegular(8));
	}

	private void applyEditorSize(float width, float height) {
		float scale = getEffectiveScale();
		position.updateSizePosition(width / scale, height / scale);
		clampEditorPosition(width, height);
	}

	private void clampEditorPosition(float width, float height) {
		float maxX = Math.max(0.0F, client.getWindow().getScaledWidth() - width);
		float maxY = Math.max(0.0F, client.getWindow().getScaledHeight() - height);
		float clampedX = clamp(sanitizeCoordinate(getX()), 0.0F, maxX);
		float clampedY = clamp(sanitizeCoordinate(getY()), 0.0F, maxY);

		if (clampedX != getX() || clampedY != getY()) {
			position.setPosition(clampedX, clampedY);
		}
	}

	private float getFallbackPreviewWidth() {
		return Math.max(getEditorFallbackWidth() * getEffectiveScale(), MIN_EDITOR_INTERACTION_WIDTH);
	}

	private float getFallbackPreviewHeight() {
		return Math.max(getEditorFallbackHeight() * getEffectiveScale(), MIN_EDITOR_INTERACTION_HEIGHT);
	}

	private float getEffectiveScale() {
		float scale = position.getScale();
		if (Float.isNaN(scale) || Float.isInfinite(scale) || scale <= 0.0F) {
			return 1.0F;
		}
		return scale;
	}

	private boolean isFiniteDimension(float value) {
		return !Float.isNaN(value) && !Float.isInfinite(value) && value >= 2.0F;
	}

	private float clamp(float value, float min, float max) {
		return Math.max(min, Math.min(max, value));
	}

	private float sanitizeCoordinate(float value) {
		if (Float.isNaN(value) || Float.isInfinite(value)) {
			return 0.0F;
		}
		return value;
	}

	private void logFirstDrawIfNeeded(String stage) {
		if (!firstDrawLogged) {
			firstDrawLogged = true;
			SoarLogger.info("HUD", "First draw " + getRawName() + " stage=" + stage + " bounds=" + formatBounds());
		}
	}

	private void logEditorFallback(String reason) {
		if (!editorFallbackLogged) {
			editorFallbackLogged = true;
			SoarLogger.warn("HUD", "Editor fallback " + getRawName() + " reason=" + reason + " bounds="
					+ Math.round(getEditorPreviewWidth()) + "x" + Math.round(getEditorPreviewHeight()));
		}
	}

	private void logEditorAuxIssue(String reason) {
		if (!editorAuxIssueLogged) {
			editorAuxIssueLogged = true;
			SoarLogger.warn("HUD", "Editor aux fallback " + getRawName() + " reason=" + reason);
		}
	}

	private String formatBounds() {
		return Math.round(getX()) + "," + Math.round(getY()) + " " + Math.round(getEditorPreviewWidth()) + "x"
				+ Math.round(getEditorPreviewHeight());
	}

	private void resetDebugState() {
		firstDrawLogged = false;
		editorFallbackLogged = false;
		editorAuxIssueLogged = false;
	}

	private <T extends Event> boolean dispatchEditorEvent(T event) throws Throwable {
		boolean invoked = false;
		for (Field field : getEditorEventFields(getClass(), event.getClass())) {
			EventBus.EventListener<T> listener = getEditorListener(field);
			if (listener == null) {
				continue;
			}
			invoked = true;
			listener.onEvent(event);
		}
		return invoked;
	}

	@SuppressWarnings("unchecked")
	private <T extends Event> EventBus.EventListener<T> getEditorListener(Field field) {
		boolean accessible = field.canAccess(this);
		field.setAccessible(true);
		try {
			return (EventBus.EventListener<T>) field.get(this);
		} catch (IllegalAccessException ignored) {
			return null;
		} finally {
			field.setAccessible(accessible);
		}
	}

	private static List<Field> getEditorEventFields(Class<?> type, Class<? extends Event> eventType) {
		Map<Class<? extends Event>, List<Field>> fieldsByEvent = EDITOR_EVENT_FIELDS.computeIfAbsent(type,
				HUDMod::scanEditorEventFields);
		return fieldsByEvent.getOrDefault(eventType, Collections.emptyList());
	}

	private static Map<Class<? extends Event>, List<Field>> scanEditorEventFields(Class<?> type) {
		Map<Class<? extends Event>, List<Field>> fieldsByEvent = new HashMap<>();

		for (Class<?> current = type; current != null && Mod.class.isAssignableFrom(current); current = current.getSuperclass()) {
			for (Field field : current.getDeclaredFields()) {
				if (field.getType() != EventBus.EventListener.class) {
					continue;
				}
				if (!(field.getGenericType() instanceof ParameterizedType parameterizedType)) {
					continue;
				}

				Type actualType = parameterizedType.getActualTypeArguments()[0];
				if (!(actualType instanceof Class<?> actualClass) || !Event.class.isAssignableFrom(actualClass)) {
					continue;
				}

				@SuppressWarnings("unchecked")
				Class<? extends Event> eventClass = (Class<? extends Event>) actualClass;
				fieldsByEvent.computeIfAbsent(eventClass, ignored -> new ArrayList<>()).add(field);
			}

			if (current == HUDMod.class) {
				break;
			}
		}

		fieldsByEvent.replaceAll((eventClass, fields) -> Collections.unmodifiableList(fields));
		return Collections.unmodifiableMap(fieldsByEvent);
	}
}
