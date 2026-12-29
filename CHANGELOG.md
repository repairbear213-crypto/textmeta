# Changelog

Versioning: bug fixes +0.0.1, new features +0.1.

## 0.15.5
- Added: boss bar names can change style with the bar colour, for example `"entity.minecraft.wither[bossbar=blue]"`.
- Added: an API for other mods to style the name of a specific boss bar.

## 0.15.4
- Added: `scope=all` to also style text added after a name, and `legacy=ignore` to replace `§` colour codes with your own style.
- Added: `/textmetakeyinfo tree` shows how a name is put together.
- Added: change one effect value when copying a style, for example `bob.dir=up`.
- Improved: copies with `*` (such as spawn eggs) now also follow group styles of the copied name.

## 0.15.3
- Added: text rules can target translated text with `"key"` (for example, only the numbers in death messages).

## 0.15.2
- Added: style whole groups at once with `@enchantment:curse`, `@item:#<tag>`, `@entity:<category>` and `@attribute` in key styles.
- Fixed: the style of a translation key also covered text added after it (for example the game mode line in the world list).

## 0.15.1
- Added: `dir=up` / `dir=down` for `bob` and `wave`, and `to=lighter` / `to=darker` for `fade` and `tint`.
- Added: `once` to play an effect a single time each time the text appears.
- Added: `/textmetakeyinfo overlay` shows translation keys and their styles in item tooltips.
- Added: settings for the book preview and icon characters in `/textmetademo`.
- Improved: `fx` can now be up to 1000 characters, and the log points out misspelled effect parameters.

## 0.15.0
- Added: a styled preview next to the book while you write (setting: `bookPreview`).
- Added: `@copy:` in key styles, to reuse the style of another key (for example, spawn eggs can follow their mobs).
- Added: `/textmetakeyinfo` shows the translation keys of the held item (or what you are looking at) and which style applies.
- Improved: the log now tells you about unknown colours and effects that are too long.
- Improved: outlines and ink bleed are lighter to draw.
- Fixed: styles on block and entity names were not shown in Jade.
- Fixed: outlines looked jagged on text with thin strokes, such as Japanese text or Modern UI fonts.

## 0.14.1
- Fixed: icon glyphs (private use characters, such as the hunger icons that icon resource packs add to item names) were recoloured, outlined or swapped by styles and effects. They now keep their own colours. Movement, size and fade still apply. Setting: `keepIconsPlain` (on by default).

## 0.14.0
- Added: **Settings** tab in `/textmetademo` to turn effects on or off, change the strength, switch each place and each definition group.
- Added: `text_rules` to style text by its content or number (text without translation keys, such as strings from other mods or book titles).
- Added: `"!pattern"` in key styles to exclude keys from a wildcard (for example `*_stairs` except a few).
- Added: `"_group"` and `"_intensity"` in a definition file, to switch a whole file off (`disabledGroups`) or weaken all of its effects.
- Added: `TextMetaApi.withMeta` and `TextMetaApi.styled` for mods that want to put effects on existing text.
- Added: Jade and Jade Addons support: effects work in the Jade tooltip, which is its own place (`jade`). Books are their own place (`book`).
- Changed: definition files are applied by resource pack priority first. A higher-priority pack's `key_styles.json` overrides a lower pack's folder files (before, folder files always came after the single file).
- Fixed: outlines looked jagged, mostly on the action bar. Their thickness is now always a whole number of screen pixels.

## 0.13.0
- Added: `"@advancement:task"`, `"@advancement:goal"` and `"@advancement:challenge"` in key styles, to style advancement titles by type (and `:description` for the descriptions).
- Added: `continuous=1` for `random` (and `glitch`), so a repeat does not pick the same characters again.
- Added: short forms in key styles: `"#A0522D"` (colour only) and a defined style name without `metadata_key=`, for example `"wood,#A0522D"`.
- Changed: outlines are 1 px thick by default, the same look as the vanilla glow ink.
- Fixed: outlines were not shown with Modern UI.
- Fixed: `flip` could leave the text slightly squashed when it ended.

## 0.12.0
- Added: `fx_add` to layer another effect on top of a style (for example on top of a `metadata_key` style) without redefining it.
- Added: `intensity` to weaken the effects of a single style. It is multiplied with the `effectIntensity` setting.
- Added: `outline_width` (and `width` for the `outline` effect). Outlines are now thinner by default (0.5 px).
- Fixed: outlines were drawn in the text colour, which made the text look thick and squashed, with or without Modern UI.
- Fixed: effects on entity names (boss bars, name tags above heads, death messages) disappeared. They are kept now; shift-click on such a name still inserts the entity's UUID, except on the text styled by textmeta.

## 0.11.0
- Added: `glitch` effect (garbled characters at random moments; set how often and how long).
- Added: `pulse` effect (characters swell and shrink; set size, speed and per-character delay).
- Added: `random=` / `every=` / `lasts=` for any effect, to play it only on random characters at random moments.
- Added: wildcards in translation key styles (`item.minecraft.netherite_*`).
- Added: `force_color` to override the colour a text already has.
- Added: resource pack definitions can be split into folders: `assets/textmeta/key_styles/` and `assets/<namespace>/textmeta_styles/` (any number of files and subfolders).
- Added: `_requires` / `_requires_any` / `_excludes` in a definition file to load it only when certain mods are (not) installed.
- Added: extra item tooltip lines from a resource pack (`assets/textmeta/tooltip_lines/`).
- Added: `effectIntensity` setting to make every effect subtler.
- Added: `effectLocations` settings to turn effects on or off per place (world, chat, tooltip, boss bar, title, action bar, item name, scoreboard, screen).
- Fixed: effects, colours and ruby are kept on text cut to a width, such as advancement titles and descriptions.
- Fixed: item name outlines were drawn misaligned with Modern UI (the shadow overlapped the outline) and could cut into the next character.

## 0.10.0
- Added: `smooth=` for `shuffle` and `swap`. The change cross-fades instead of switching instantly.
- Added: `fall=` for `shatter`. The pieces fall; with `fade=1` and `back=0` they fall away and fade out.
- Added: `shatter` now scatters and returns with Modern UI too (it falls back to a fade if that does not work).
- Added: `link=` text can be clicked on any screen, not only in chat.
- Added: **Keys** tab in the demo screen, listing the keys that work without effects.
- Changed: the demo screen's Editor tab shows every preset below the input, with mouse wheel scrolling.
- Fixed: dotted underline / strikethrough looked misaligned when the text has a shadow.

## 0.9.0
- Added: new effects `flip` (3D turn), `scramble` (random characters), `shuffle`, `swap` (change the shown text), `fadein` / `fadeout`, `blink`, `fly` (move out of the text box), `shatter`, `obfuscate`, `outline` (outline colour change) and `wait`.
- Added: `opacity`, `outline`, `blur`, `sup` / `sub`, `emphasis` (dots), `underline` / `strike` styles (`double` / `dashed` / `dotted`) and `link`.
- Added: demo screen presets for the new features.
- Note: with Modern UI, line styles are shown as solid lines.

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
