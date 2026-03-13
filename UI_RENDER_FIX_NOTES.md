# UI Render Fix Notes

## Black/Red Flicker On Close

The black/red flicker was not a normal blur issue.
The main cause was the Soar UI close animation using a full-screen Skia alpha layer.

Old bad behavior:

- `Skia.setAlpha(int alpha)` used `saveLayer(null, paint)`.
- `SoarGui.draw(...)` used that full-screen alpha layer during the open/close animation.
- When the UI faded out, pixels outside the real menu bounds could composite garbage.
- That garbage showed up as black or red flashing frames while the menu was closing.

## What Was Changed

### 1. Removed the dangerous full-screen alpha layer

Do not go back to this:

```java
Skia.setAlpha((int) (inOutAnimation.getValue() * 255));
```

and do not use this old implementation again:

```java
getCanvas().saveLayer(null, paint);
```

Safe version now:

- `SoarGui.draw(...)` uses a bounded alpha layer:
  `Skia.setAlpha(getX(), getY(), getWidth(), getHeight(), alpha)`
- `Skia.setAlpha(...)` now saves only inside the menu rectangle.

This is the main fix for the black/red close flicker.

### 2. Removed the extra close handoff frame

The old close flow had extra world-resume/handoff behavior that could produce bad transition frames.

Keep it removed:

- no extra `WorldResumeHandoffScreen`
- no extra delayed blank frame before `setScreen(null)`

The menu should close directly once the close animation finishes.

### 3. Added GL-state restore guards

Extra protection was added so UI/editor rendering does not leak state into the world:

- `HUDMod.renderEditorHotbarPreview(...)` is wrapped in `GlStateSnapshot`
- the full `SimpleSoarGui.render(...)` path is wrapped in `GlStateSnapshot`

These guards help stop future render corruption, but they were not the main fix for the black/red flash.

## If The Black/Red Bug Comes Back

Check these first:

1. `Skia.setAlpha(...)`
2. `SoarGui.draw(...)`
3. any code that reintroduces `saveLayer(null, paint)`
4. any code that adds an extra close-transition screen or extra delayed close frame

## Background / Blur

The menu blur was restored separately.
That blur is not the root cause of the black/red flicker.
If the blur/background looks wrong, that is a different issue from the full-screen alpha-layer bug above.
