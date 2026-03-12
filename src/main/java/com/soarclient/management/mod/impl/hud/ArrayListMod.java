package com.soarclient.management.mod.impl.hud;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.soarclient.Soar;
import com.soarclient.event.EventBus;
import com.soarclient.event.client.RenderSkiaEvent;
import com.soarclient.gui.edithud.api.HUDCore;
import com.soarclient.management.color.api.ColorPalette;
import com.soarclient.management.mod.Mod;
import com.soarclient.management.mod.ModCategory;
import com.soarclient.management.mod.api.hud.HUDMod;
import com.soarclient.management.mod.settings.impl.BooleanSetting;
import com.soarclient.management.mod.settings.impl.ComboSetting;
import com.soarclient.skia.Skia;
import com.soarclient.skia.font.Fonts;
import com.soarclient.skia.font.Icon;
import com.soarclient.utils.ColorUtils;
import com.soarclient.utils.language.I18n;
import io.github.humbleui.types.Rect;

public class ArrayListMod extends HUDMod {

	private static final List<String> EDITOR_PREVIEW_KEYS = Arrays.asList("mod.armourstats.name", "mod.PackDisplayMod.name",
			"mod.bossbar.name");
	private static ArrayListMod instance;
	private BooleanSetting backgroundSetting = new BooleanSetting("setting.background",
			"setting.background1.description", Icon.IMAGE, this, true);

	private BooleanSetting hudSetting = new BooleanSetting("setting.hud", "setting.hud.description", Icon.DASHBOARD,
			this, false);
	private BooleanSetting renderSetting = new BooleanSetting("setting.render", "setting.render.description",
			Icon.VISIBILITY, this, false);
	private BooleanSetting playerSetting = new BooleanSetting("setting.player", "setting.player.description",
			Icon.PERSON, this, false);
	private BooleanSetting otherSetting = new BooleanSetting("setting.other", "setting.other.description",
			Icon.MORE_HORIZ, this, false);

	private ComboSetting modeSetting = new ComboSetting("setting.mode", "setting.mode.description",
			Icon.ALIGN_HORIZONTAL_RIGHT, this, Arrays.asList("setting.right", "setting.left"), "setting.right");

	public ArrayListMod() {
		super("mod.arraylist.name", "mod.arraylist.description", Icon.LIST);
		instance = this;
	}

	public static ArrayListMod getInstance() {
		return instance;
	}

	public final EventBus.EventListener<RenderSkiaEvent> onRenderSkia = event -> {
		this.draw();
	};

	private void draw() {
		try {
			this.begin();
			drawArrayList();
		} catch (Exception e) {
			System.err.println("Error in ArrayListMod.draw(): " + e.getMessage());
			e.printStackTrace();
			position.setSize(100, 20);
		} finally {
			try {
				this.finish();
			} catch (Exception e) {
				System.err.println("Error in finish(): " + e.getMessage());
			}
		}
	}

	private void drawArrayList() {
		Soar instance = Soar.getInstance();
		ColorPalette colorPalette = instance.getColorManager().getPalette();
		ArrayList<String> entries = collectEntries(instance);
		float maxWidth = 0;

		entries.sort((name1, name2) -> Float.compare(getTextWidth(name2), getTextWidth(name1)));

		for (String entry : entries) {
			maxWidth = Math.max(maxWidth, getTextWidth(entry));
		}

		float y = 0;
		int colorIndex = 0;
		boolean isRight = modeSetting.getOption().equals("setting.right");

		for (String entry : entries) {
			float nameWidth = getTextWidth(entry);

			if (backgroundSetting.isEnabled()) {
				float bgX = getX() + (isRight ? (maxWidth - nameWidth) : 0);
				Skia.drawRect(bgX, getY() + y, nameWidth + 5, 12, new Color(0, 0, 0, 100));
			}

			Color textColor = getInterpolatedColor(colorPalette, colorIndex);
			float textX = getX() + 3 + (isRight ? (maxWidth - nameWidth) : 0);
			float textY = getY() + y + 2.5f;

			Skia.drawText(entry, textX, textY, textColor, Fonts.getRegular(8.5f));
			y += 12;
			colorIndex -= 10;
		}

		position.setSize(maxWidth + 4, y);
	}

	private ArrayList<String> collectEntries(Soar instance) {
		ArrayList<String> entries = new ArrayList<>();
		boolean anyCategoryEnabled = hudSetting.isEnabled() || renderSetting.isEnabled() || playerSetting.isEnabled()
				|| otherSetting.isEnabled();

		for (Mod mod : instance.getModManager().getMods()) {
			if (!shouldInclude(mod, anyCategoryEnabled)) {
				continue;
			}
			entries.add(I18n.get(mod.getName()));
		}

		if (HUDCore.isEditing && entries.isEmpty()) {
			for (Mod mod : instance.getModManager().getMods()) {
				if (mod == this || !mod.isEnabled() || mod.isHidden()) {
					continue;
				}
				entries.add(I18n.get(mod.getName()));
			}
		}

		if (HUDCore.isEditing && entries.isEmpty()) {
			for (String key : EDITOR_PREVIEW_KEYS) {
				entries.add(I18n.get(key));
			}
		}

		return entries;
	}

	private boolean shouldInclude(Mod mod, boolean anyCategoryEnabled) {
		if (mod == this || !mod.isEnabled() || mod.isHidden()) {
			return false;
		}

		if (!anyCategoryEnabled) {
			return false;
		}

		ModCategory category = mod.getCategory();
		if (category == ModCategory.HUD) {
			return hudSetting.isEnabled();
		}
		if (category == ModCategory.RENDER) {
			return renderSetting.isEnabled();
		}
		if (category == ModCategory.PLAYER) {
			return playerSetting.isEnabled();
		}
		if (category == ModCategory.MISC) {
			return otherSetting.isEnabled();
		}
		return false;
	}

	private float getTextWidth(String text) {
		Rect textBounds = Skia.getTextBounds(text, Fonts.getRegular(8.5f));
		return textBounds.getWidth();
	}

	private Color getInterpolatedColor(ColorPalette palette, int index) {
		if (palette == null) {
			return Color.WHITE;
		}

		try {
			Color primary = palette.getPrimary();
			Color secondary = palette.getSecondary();

			if (primary == null) {
				primary = Color.WHITE;
			}
			if (secondary == null) {
				secondary = Color.LIGHT_GRAY;
			}

			double factor = (Math.abs(index) % 100) / 100.0;
			return ColorUtils.blend(primary, secondary, factor);

		} catch (Exception e) {
			return Color.WHITE;
		}
	}

	@Override
	public float getRadius() {
		return 6;
	}
}
