# Changelog

Versioning: bug fixes +0.0.1, new features +0.1.

## 0.9.0
- Added: new effects `flip` (3D turn), `scramble` (random characters), `shuffle`, `swap` (change the shown text), `fadein` / `fadeout`, `blink`, `fly` (move out of the text box), `shatter`, `obfuscate`, `outline` (outline colour change) and `wait`.
- Added: `opacity`, `outline`, `blur`, `sup` / `sub`, `emphasis` (dots), `underline` / `strike` styles (`double` / `dashed` / `dotted`) and `link`.
- Added: demo screen presets for the new features.
- Note: with Modern UI, `shatter` is shown as a fade and line styles as solid lines.

## 0.8.1
- Fixed: glow-ink signs with Modern UI now have correct outlines on text with ruby, effects or size changes.

## 0.8.0
- Fixed: `fx=wave(speed=2,amp=3)` and similar values with commas were ignored unless quoted. Quotes are now optional.
- Fixed: unknown `fx` values in resource pack styles are now reported in the log.
- Fixed: ruby on glow-ink signs had a jagged outline.
- Fixed: the format hint overlapped the input box in the demo screen.
- Added: the demo screen is now fully translatable (English / Japanese). Other mods can translate their own effect names.

## 0.7.0
- Added: `metadata_key` for named styles defined in resource packs.
- Added: demo screen tabs: Editor, Effects and Styles.
- Added: `TextEffects.register` can now take a description for the Effects tab.
- Fixed: glow-ink signs showed broken text with wave, rainbow or size changes.

## 0.6.1
- Fixed: markup can now be typed and pasted into signs.
- Added: config option `markup.signInput`.

## 0.6.0
- Added: Modern UI compatibility for text with a background color (map banners, name tags) and glow-ink sign outlines.
- Fixed: animated colors (rainbow, fade) no longer cause lag with Modern UI.

## 0.5.0
- Added: Modern UI compatibility. Ruby, size and effects now work with Modern UI's text engine.

## 0.4.0
- Added: nested and overlapping markup.
- Added: effects (`bob`, `wave`, `shake`, `spin`, `tilt`, `fade`, `rainbow`) with sequence, parallel, `cooldown`, `stagger` and `repeat`.
- Added: markup in translation keys and `key_styles.json`.
- Added: support for item names, boss bars, titles, action bar and signs.
- Added: `ruby_size` and automatic ruby spacing.
- Added: demo screen (`/textmetademo`).

## 0.2.0
- Added: effects for chat, signs and tooltips, and a config file.

## 0.1.0
- Initial release: color, size, font, format and ruby for each character.
