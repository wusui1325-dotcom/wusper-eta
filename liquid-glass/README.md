# `:liquid-glass` Library Module

Reusable Jetpack Compose + AGSL `RuntimeShader` liquid glass library module (`com.onemorethink.liquidglass`).

## Packages

- `engine` — `GlassMath`, `GlassConstants`, `GlassOptics`, `GlassStyles` (10 curated presets with v3.5.0 `blur`), `GlassHapticsAndMotion` (native haptics + system Reduced Motion), `GlassEngineShader` (pooled `ThreadLocal<RuntimeShader>` + 18-tap optimized `Bezel` chromatic frost), `GlassBackdrop` (`staticBackdrop` + `frameTick` invalidation + `GlassLensCache`), `GlassLayer` (draw-phase scroll `originTick` tracking), `GlassLens`
- `controls` — `ControlTokens`, `ControlGlassShader` (outer-pixel early-out + `ControlGlassCache`), `GlassRangeSlider`, `GlassSwitch`, `GlassCheckbox`
- `effects` — `GlassGatherShader`, `GlassWaveModel`, `GlassWaveShader`, `GlassSweep`
- `popup` — `GlassPopup` (`GlassPopupOverlayHost`, `GlassPopupOverlayController`, `GlassPopupHost`), `GlassSelect`, `GlassDropdownMenu`, `GlassPopover`, `GlassMenu`
- `components` — `GlassButton`, `GlassActionButton`, `GlassTabs`, `GlassBadge`, `GlassSlideToConfirm`, `GlassCard`, `GlassButtonGroup`, `GlassDialog`, `GlassAccordion`, `GlassToast`, `GlassDateReel`, `GlassCarousel`, `GlassSearch`, `GlassInput`

## Requirements & Setup

- `minSdk = 26`, `compileSdk = 36`
- Full AGSL `RuntimeShader` optics + zero-copy `GraphicsLayer` backdrop on **Android 13+ (API 33+)**; glossy Fresnel Canvas fallback on API 26–32.
- Wrap your root screen in `GlassPopupOverlayHost` (inside `GlassSweepHost`) so popups render in the same Activity window with live backdrop refraction and zero cross-window `GraphicsLayer` replay.
- Call `GlassEngineShader.prewarm()`, `ControlGlassShader.prewarm()`, `GlassGatherShader.prewarm()`, and `GlassWaveShader.prewarm()` once at startup for zero first-interaction shader compile latency.
