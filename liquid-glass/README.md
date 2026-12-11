# `:liquid-glass` Library Module

Reusable Jetpack Compose + AGSL `RuntimeShader` liquid glass library module (`com.onemorethink.liquidglass`).

## Packages

- `engine` — `GlassMath`, `GlassConstants`, `GlassOptics`, `GlassEngineShader`, `GlassBackdrop`, `GlassLayer`, `GlassLens`
- `controls` — `ControlTokens`, `ControlGlassShader`, `GlassRangeSlider`, `GlassSwitch`, `GlassCheckbox`
- `effects` — `GlassGatherShader`, `GlassWaveModel`, `GlassWaveShader`, `GlassSweep`
- `popup` — `GlassPopup`, `GlassSelect`, `GlassDropdownMenu`, `GlassPopover`, `GlassMenu`
- `components` — `GlassButton`, `GlassActionButton`, `GlassTabs`, `GlassBadge`, `GlassSlideToConfirm`, `GlassCard`, `GlassButtonGroup`, `GlassDialog`, `GlassAccordion`, `GlassToast`, `GlassDateReel`, `GlassCarousel`, `GlassSearch`, `GlassInput`

## Requirements

- `minSdk = 26`, `compileSdk = 35`
- Full AGSL `RuntimeShader` optics + zero-copy `GraphicsLayer` backdrop on **Android 13+ (API 33+)**; automatic Canvas fallback on API 26–32.
