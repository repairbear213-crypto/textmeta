# Changelog

Versioning: bug fixes +0.0.1, feature additions +0.1.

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
