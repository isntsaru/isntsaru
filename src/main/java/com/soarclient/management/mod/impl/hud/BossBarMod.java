package com.soarclient.management.mod.impl.hud;

import java.awt.Color;

import com.soarclient.event.EventBus;
import com.soarclient.event.client.RenderSkiaEvent;
import com.soarclient.gui.edithud.api.HUDCore;
import com.soarclient.management.mod.api.hud.HUDMod;
import com.soarclient.management.mod.settings.impl.BooleanSetting;
import com.soarclient.skia.Skia;
import com.soarclient.skia.font.Fonts;
import com.soarclient.skia.font.Icon;

public class BossBarMod extends HUDMod {

	private static BossBarMod instance;
	private BooleanSetting vanillaPosition = new BooleanSetting("setting.vanillaposition",
			"setting.vanillaposition.description", Icon.PICTURE_IN_PICTURE_CENTER, this, true);

	public BossBarMod() {
		super("mod.bossbar.name", "mod.bossbar.description", Icon.BATTERY_LOW);

		instance = this;
	}

	public static BossBarMod getInstance() {
		return instance;
	}

	public final EventBus.EventListener<RenderSkiaEvent> onRenderSkia = event -> {
		if (HUDCore.isEditing) {
			drawEditorBossBar();
		}
	};

	public boolean isVanillaPosition() {
		return vanillaPosition.isEnabled();
	}

	private void drawEditorBossBar() {
		float titleWidth = Skia.getTextBounds("Demo Boss", Fonts.getRegular(9)).getWidth();
		float barWidth = 182.0F;
		float totalHeight = 20.0F;
		float barY = getY() + 11.0F;
		float fillWidth = barWidth * 0.66F;
		float titleX = getX() + (barWidth - titleWidth) / 2.0F;

		begin();
		Skia.drawText("Demo Boss", titleX, getY(), Color.WHITE, Fonts.getRegular(9));
		Skia.drawRect(getX(), barY, barWidth, 5.0F, new Color(45, 45, 55, 220));
		Skia.drawRect(getX(), barY, fillWidth, 5.0F, new Color(166, 44, 44, 235));
		finish();
		position.setSize(barWidth, totalHeight);
	}

	@Override
	public float getRadius() {
		return 0;
	}
}
