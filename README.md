# TextMeta

A mod for Minecraft Forge 1.20.1 that lets you style text character by character: color, size, font, ruby (furigana) and animated effects. It works anywhere Minecraft shows text, such as chat, signs, tooltips, item names, boss bars, titles and the action bar.

- mod ID: `textmeta` / License: MIT / Author: repairbear
- Works on client_side only or server_side only. The server_side only adds the `/textmeta` commands. No other mod is required.

## Syntax

```
{{target text}key=value,key=value,flag}
```

Put quotes around values that contain `,` `}` or spaces: `ruby="a,b"`. Commas inside parentheses are fine without quotes. Use `\` to escape the next character. Invalid markup is shown as plain text.

| Key | Example | Notes |
|---|---|---|
| color | `red`, `#FF8800` | |
| bold / italic / underline / strike / obfuscated | `bold` | `format=bold\|italic` also works |
| font | `font=minecraft:alt` | |
| size | `size=2` (0.25 to 4) | multiplied when nested |
| ruby (rubi), ruby_size | `ruby=かんじ` `ruby_size=0.8` | applies to the whole group |
| opacity | `opacity=0.5` | 0 to 1 |
| outline, outline_width | `outline=red` `outline_width=1` | outline colour (8 directions, drawn under the text like the vanilla glow ink), and its thickness in px (0.1 to 2, default 1) |
| blur | `blur=0.8` | ink bleed (0 to 1) |
| sup / sub | `sup` `sub` | superscript / subscript |
| emphasis | `emphasis=dot` `emphasis=circle` | emphasis dots (below the text when ruby is used) |
| underline / strike | `underline=double` `strike=dashed` | `double` `dashed` `dotted` (plain `underline` is a solid line) |
| link | `link="https://example.com"` | clickable link (http / https only). Click to open, in chat and on any screen |
| fx_add | `fx=wave,fx_add=glitch` | adds another effect on top, as its own layer (up to 4); with `metadata_key` it is added to the named style's effects |
| intensity | `intensity=0.5` | 0 to 1; weakens the effects of this style (multiplied with the `effectIntensity` setting) |
| force_color | `color=gold,force_color` | in translation key styles: use this colour even if the text already has one (rarity colours, grey descriptions) |
| fx | `fx=wave` / `fx="fade(from=none,to=red,time=1) wave"` | see Effects |
| cooldown, stagger, delay, repeat | `cooldown=10~20` | timing of effects |
| once | `once` | play once each time the text appears (same as `repeat=1`; no effect if the last step has no end, so give it a `time`) |

### Nesting

```
{{{{{{ダイア}fx=wave}{{モンド}fx=spin}}color=aqua}{{の}size=0.5}}ruby=だいやのもんど}
```

Color, format and font: the inner one wins. Size: multiplied. Effects: each layer plays on its own. Ruby: applies to the whole group.

### Effects

Play in order with a space (or `>`), or at the same time with `+`: `fx="fade(from=none,to=blue,time=1) bob(time=1) spin(turns=2)"`

| Name | Arguments |
|---|---|
| bob / wave | speed, amp, phase, dir (`up` or `down` only), time |
| shake | speed, amp, time |
| spin | speed, turns, dir=cw\|ccw, ease=smooth\|linear |
| tilt | dir=left\|right\|up\|down, deg, in, hold, back=same\|fast, out |
| fade | from, to (color / none), time |
| rainbow | speed, sat, bri, spread |
| flip | axis=y\|x, speed, turns, dir, ease |
| obfuscate | (obfuscated look only while it plays) |
| scramble | speed, pool=auto\|latin\|digit\|kana\|kanji, reveal |
| shuffle | interval, smooth |
| swap | to=text, smooth |
| fadein / fadeout | from, to, time |
| blink | speed, duty, min, phase, smooth |
| fly | dx, dy, fade, ease |
| shatter | spread, grid, fade, fall, hold, back |
| outline | from, to (colour / none), time |
| wait | time |
| pulse | speed, amp, phase, shrink |
| glitch | interval, chance, length, speed, pool |

Notes:
- `swap` shows the new text in the same slots as the original, so keep the length similar. `,` `(` `)` `=` cannot be used in the text.
- `shuffle` works on up to 64 characters per group.
- `smooth=0.4` on `shuffle` / `swap` cross-fades the change instead of switching instantly.
- `from` / `to` of `fade` and `tint` also accept `lighter` and `darker`, based on the text colour.
- `amp` of `shake`, `bob` and `wave` is measured in GUI pixels (1 is one pixel of the normal font).
- When effects of the same kind overlap (with `+` or nested markup), movement adds up, scale multiplies, and for colour the inner or later one wins.
- Each `fx_add` loops on its own length. To keep them in step, give them the same total length (pad with `wait`) and avoid random `cooldown` ranges.
- `fx` can be up to 1000 characters.
- Any effect can run only on random characters at random moments: add `random=0.15` (chance per character), `every=1.2` (seconds between draws) and `lasts=0.6` (seconds each time). Example: `spin(turns=1,random=0.15,every=1.2,lasts=0.6)`. Add `continuous=1` to base the draws on real time, so each repeat (cooldown) picks different characters instead of the same ones.
- `shatter(fall=250,fade=1,back=0)` makes the pieces fall away and fade out.
- `flip` squashes the text instead of mirroring it, and always returns to the full width when it ends.

### Named styles (`metadata_key`)

Define a long style once in a resource pack and use it by a short name. This is useful where input length is limited (signs, anvil, chat).

`assets/<namespace>/textmeta_styles.json`, or any number of files in `assets/<namespace>/textmeta_styles/` (subfolders are fine):

```json
{ "intro": "fx=\"fade(from=none,to=gold,time=1) wave(time=3)\",cooldown=5~10,color=gold" }
```

```
{{Hello}metadata_key=intro}
{{Hello}metadata_key=mymod:intro}
```

Values written next to `metadata_key` take priority over the definition. Open `/textmetademo` and use the **Styles** tab to see loaded styles.

### Translating effect names

The **Effects** tab of the demo screen shows `textmeta.effect.<namespace>.<path>.name` and `.desc`, for example `textmeta.effect.mymod.bounce.name`. Add them to your mod's lang files.

### Translation keys

Style any translatable text with `assets/textmeta/key_styles.json`, or with any number of `.json` files in `assets/textmeta/key_styles/` (subfolders are fine), in a resource pack (reload with F3+T):

```json
{
  "attribute.name.generic.attack_damage": "fx=wave,color=gold",
  "item.minecraft.netherite_*": "color=#D8A7A7,outline=#4A0A0A,force_color"
}
```

- `*` matches any text and `?` any single character. An exact key wins over a wildcard; between wildcards the one with more fixed characters wins.
- **Load order** (later definitions win): resource packs from the lowest to the highest priority; inside one pack, the single file (`key_styles.json`) first and then the files in the folder in path order. So a higher-priority pack's `key_styles.json` still overrides a lower pack's folder files, and a pack can always override its own single file from its folder.
- `"!pattern": ""` removes the matching keys from every wildcard (and advancement type) style, for example `"!item.minecraft.petrified_*": ""` under `"item.minecraft.*_stairs"`. Put a wildcard in the value to remove them from that wildcard only. Exact keys are not affected.
- Per file settings (keys starting with `_`): `"_group": "my_addon"` lets users switch the whole file off (setting `disabledGroups`, or the **Settings** tab of `/textmetademo`), and `"_intensity": 0.5` weakens every effect in the file (multiplied with each style's own `intensity`).
- Add `"_requires": ["create"]` to a file to load it only when those mods are installed (`"_requires_any"` = at least one, `"_excludes"` = none of them). Keys starting with `_` are not definitions.
- Text that already has its own colour keeps it unless you add `force_color`.
- Short forms: `"#A0522D"` sets only a colour, and a defined style name can be written without `metadata_key=`. So with a style `wood` (a shared motion) you can write one short line per key: `"item.minecraft.oak_planks": "wood,#C8A165"`.
- Reuse another key: `"@copy:<key>"`, with extra values after a comma, for example `"block.minecraft.trapped_chest": "@copy:block.minecraft.chest,fx_add=shake"`. A `*` in the copied key is filled with what `*` matched: `"item.minecraft.*_spawn_egg": "@copy:entity.minecraft.*"`. If the copied key has no style, the line is ignored.
- `scope=all` also styles text that was added after the name (such as an enchantment level). The default, `scope=text`, styles only the translated text.
- `legacy=ignore` removes `§` codes from the translated text, so the style alone decides the colour.
- `<effect>.<value>` replaces a value written inside that effect, for example `"@copy:block.minecraft.chest,bob.dir=up"`.
- A copy with `*` also follows groups, so `"item.minecraft.*_spawn_egg": "@copy:entity.minecraft.*"` works for mobs that only have a group style. To copy a group style directly, use `"@copy:@entity:monster"`.
- Boss bars: `"<key>[bossbar=<colour>]"` (`pink`, `blue`, `red`, `green`, `yellow`, `purple`, `white`) is used for a boss bar name while the bar has that colour, for example `"entity.minecraft.wither[bossbar=blue]": "color=aqua,fx=wave"`. Otherwise the normal style applies.
- Groups: `"@enchantment:curse"`, `"@item:#minecraft:swords"` (an item tag; works once you are in a world), `"@entity:monster"` (`monster`, `creature`, `ambient`, `water_creature`, `water_ambient`, `underground_water_creature`, `axolotls`, `misc`) and `"@attribute"` (every attribute name, including those from other mods). An exact key or a wildcard wins; if several groups match, the later one wins.
- Values after a style name override that style, for example `"wood,speed=2"` (values written inside the style's parentheses stay as they are).
- Advancements: `"@advancement:task"`, `"@advancement:goal"` and `"@advancement:challenge"` style the titles of every advancement of that type (add `:description` for the descriptions, e.g. `"@advancement:challenge:description"`). An exact key or a wildcard still wins.

Markup inside lang values (`"key": "{{text}fx=wave}"`) also works.

### Styling text by its content (`text_rules`)

For text that has no translation key (strings built by other mods, numbers, book titles): `assets/textmeta/text_rules/<any folder>/<any name>.json`

```json
{
  "_requires": ["somemod"],
  "rules": [
    { "match": "\\d+ ?/ ?\\d+", "style": "fx=wave,color=gold" },
    { "match": "Damage: (\\d+)", "group": 1, "min": 10, "style": "color=red,fx=shake" }
  ]
}
```

`match` is a regular expression, `style` is written like a key style (named styles and `#colour` shortcuts work), `group` picks the part to style (default: the whole match), and `min` / `max` style it only when that part is a number in range. Earlier rules win where they overlap. Rules work on plain text only (not on text with `{{ }}` markup), and results are cached per string.

To style translated text, add `"key"`. `*`, `?` and groups such as `@item:#<tag>` can be used:

```json
{ "key": "death.attack.*", "match": "\\d+", "style": "color=red,fx=shake" }
```

The rule applies only to the text of that key. The fixed words and each inserted value (a name, a number) are checked separately, so one match cannot span both. Translated names keep their own style, and lang values that already use `{{ }}` are skipped.

### Extra tooltip lines

Add lines to item tooltips from a resource pack: `assets/textmeta/tooltip_lines/<any folder>/<any name>.json`

```json
{ "minecraft:totem_of_undying": "tooltip.mypack.totem", "#minecraft:swords": ["tooltip.mypack.sword"] }
```

Keys are item IDs or `#tags`; values are translation keys (one or a list). Lines are inserted after the item name, and key styles apply to them. `_requires` works here too.

## For mod and add-on authors

```java
Component c = TextMetaApi.withMeta(existingComponent, "fx=wave,color=gold"); // add effects to an existing component
Component s = TextMetaApi.styled("plain text", "fx=pulse");                  // effects on a plain string ({{ }} is not interpreted)
```

Text inside a component that already has its own insertion (for example entity names) can only be styled through key styles, which keep the insertion safe.

## Jade, books and other places

- **Jade / Jade Addons**: effects, ruby, outlines and key styles work in the Jade tooltip. Jade is its own place, `jade`, in the settings.
- **Books**: written books and lecterns show `{{text}fx=...}` written in the pages. While you write a page with `{{ }}`, a preview appears next to the book. Book titles and other plain text can be styled with `text_rules`. Books are their own place, `book`.

## Commands

- `/textmeta preview <markup>`, `/textmeta say <markup>` (op)
- `/textmetakeyinfo` (client_side): shows the translation keys of the held item, or of the block or entity you are looking at, and which style applies. Click a key to copy it.
- `/textmetakeyinfo tree` (client_side): shows how the name of the held item (or what you are looking at) is put together.
- `/textmetakeyinfo overlay` (client_side): turns on or off the key and style lines in item tooltips.
- `/textmetademo` (client_side): **Editor** for free input (every preset is shown below, scroll with the mouse wheel), **Effects** to preview every effect (including those from other mods), **Keys** for the keys that work without effects, **Styles** to check resource pack styles, **Settings** to switch effects, strength, places and groups without editing the config file

## API

```java
Component c = TextMetaApi.parse("{{漢字}ruby=かんじ}");
Component t = TextMetaApi.transform(component);
// client_side only: style one boss bar name (null removes it; cleared when you leave the world or server)
TextMetaApi.setBossBarStyle(bossBarUuid, "color=red,fx=shake");
TextEffects.register(new ResourceLocation("mymod", "bounce"), params -> new MyEffect(params),
        new EffectInfo("Bouncing", "speed amp", "mymod:bounce"));
```

## Compatibility & performance

- Light on performance: normal text is not slowed down.
- Modern UI: supported, including text with a background color and glow-ink sign outlines. Kerning between an animated character and its neighbors is not applied. With Modern UI, `double` / `dashed` / `dotted` lines are shown as solid lines, and `shatter` is shown as a fade if the text cannot be split into pieces.
- If another mod conflicts, the game does not crash. Only color, format and font keep working.
- Known limitations: size does not change layout (tooltip width, line wrapping). Underline and strikethrough do not follow rotation or scaling. Ruby does not change line height (use the "Line Spacing" option for chat).

## Building

Requires JDK 17.

```
./gradlew build
./gradlew runClient
```

## Config (`config/textmeta-client.toml`)

`animations`, `effectIntensity` (0 to 1; lower = subtler movement), `effectLocations.*` (`world`, `chat`, `tooltip`, `bossBar`, `title`, `actionBar`, `itemName`, `scoreboard`, `screen`, `jade`, `book`: play effects only where you want), `disabledGroups` (names from `"_group"`; all of these can also be switched in the **Settings** tab of `/textmetademo`), `keepIconsPlain` (keeps icon glyphs, such as the hunger icons of icon resource packs, free of colour, outline and character-swap effects; on by default), `rubyScale`, `bookPreview`, `markup.chat`, `markup.tooltip`, `markup.render`, `markup.tooltipRubySpacer`, `markup.signInput`

## License

MIT. See [LICENSE](LICENSE).
