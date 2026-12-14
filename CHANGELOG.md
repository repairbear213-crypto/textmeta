# Changelog

Versioning: bug fixes +0.0.1, feature additions +0.1.

## 0.8.1
- Glow-ink signs with Modern UI: layered text (ruby / effects / size) is now outlined by handing each laid-out piece to
  `Font#drawInBatch8xOutline`, so the outline follows the active text engine's own rules (Modern UI's outline offset setting,
  black glow text drawn in the outline colour without an outline, in-world conditions) instead of an imitation. Scaled pieces
  (ruby, size) get a proportionally scaled outline. This replaces the 0.8.0 outline-offset workaround.

## 0.8.0
- Fixed: `fx=wave(speed=2,amp=3)` / `fx=fade(from=none,to=red)` in `textmeta_styles.json` (and in markup) were not applied unless quoted,
  because the comma inside the parentheses split the value. Commas inside parentheses no longer split values, so quotes are optional.
  Unrecognised `fx` values in resource definitions are now reported in the log.
- Fixed: ruby on glow-ink signs had a jagged outline. The outline offset now scales with the glyph/ruby scale.
- Demo screen: fixed the format hint overlapping the input box; every label, effect name and description is now a translation key
  (en_us / ja_jp). Effect names/descriptions use `textmeta.effect.<namespace>.<path>.name|desc`, so other mods can translate their own effects.

## 0.7.0
- `metadata_key`: define named styles in resource packs (`assets/<ns>/textmeta_styles.json`) and use them with
  `{{text}metadata_key=NAME}` - a short way around line-length limits (signs, anvil, chat). Explicit values override the definition.
  Translation-key definitions (`key_styles.json`) may also reference them.
- Glow-ink signs: fixed broken text with wave / rainbow / size (the outline lagged behind the text, rainbow replaced the
  outline colour, size shifted the outline). Layered text now draws its outline with a shared renderer (vanilla and Modern UI).
- Demo screen (`/textmetademo`) has tabs: Editor, Effects (every registered effect key with an animated preview;
  effects added by other mods appear automatically) and Styles (resource-pack definitions).
- API: `TextEffects.register(id, factory, EffectInfo)` to provide a description / parameters / sample for the Effects tab.

## 0.6.1
- Signs: markup can now be typed and pasted. The edit screen judged the width of the raw markup against the
  90px line limit and rejected it; it now also accepts a line whose visible (parsed) text fits.
  An unfinished `{{...` tail is ignored while typing. The 384-character server limit still applies.
  Config: `markup.signInput`.

## 0.6.0
- Modern UI: effects now also apply to text drawn with a background colour (map banner labels, name tags)
  and to glow-ink sign outlines, matching the range of text Modern UI itself renders.
- Modern UI: colour effects (rainbow / fade) are passed as the draw colour instead of a per-frame Style,
  so Modern UI's layout cache no longer grows with animated colours.

## 0.5.0
- Modern UI compatibility: ruby, size and animated effects now render when Modern UI's text engine is enabled.
  Uses only Font's public draw methods; applied only when Modern UI is installed; no compile-time dependency.

## 0.4.0
- Nested / overlapping markup: ruby over a whole range, with colors, sizes and effects on sub-ranges.
- Ruby: larger default (0.7), `ruby_size`, automatic spacing when the ruby is wider than the base text.
- Hotbar item name, boss bar, title, action bar, signs and all other Component rendering are supported.
- Translation keys: markup inside lang values, and `assets/textmeta/key_styles.json` (language independent).
- Scheduled effects (sequence `a b`, parallel `a+b`, `cooldown=10~20`, `stagger`, `repeat`):
  `bob`, `wave`, `shake`, `spin`, `tilt`, `fade`, `rainbow`.
- Tooltip: blank line inserted above ruby lines (configurable).
- Demo screen (`/textmetademo`) with free input.

## 0.2.0
- Mixin-based rendering for chat / signs / tooltips, effects, config.

## 0.1.0
- Initial release: per-character color, size, font, format, ruby.
