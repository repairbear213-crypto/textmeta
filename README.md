# TextMeta

A mod for Minecraft NeoForge 1.21.1 that lets you style text character by character: color, size, font, ruby (furigana) and animated effects. It works anywhere Minecraft shows text, such as chat, signs, tooltips, item names, boss bars, titles and the action bar.

- Minecraft 1.20.1 (Forge) is on the `main` branch.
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

### Tags

The same settings can be written as tags, which are easier to read when nested:

```
<ruby=だいやのもんど><color=aqua><fx=wave>ダイア</><fx=spin>モンド</></><size=0.5>の</></>
```

- `</>` closes the latest tag, and `</color>` closes by the first name in the tag (tags may overlap).
- A tag starts with a setting name or a defined style name (`<metal>`), and needs its closing tag. Anything else, such as `<Steve>`, stays as text.
- Write `\<` to show a tag as text. Quote values that contain `>`: `<fx="wave > spin">`.
- Tags can wrap `{{ }}`, but are not read inside `{{ }}`.

### Ranges

`[1-3].fx=wave` styles only those characters. Counting starts at 1, and `[-1]` is the last character. It works in tags and in `{{ }}`:

```
<color=aqua,[1-3].fx=wave,[-1].size=0.5>ダイアモンドの</>
```

Ranges count characters, so use them for text that does not change (translations may move the positions).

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
- `from` / `to` of `fade`, `tint` and `outline` also accept `lighter` and `darker`, based on the text colour.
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

Built-in styles for materials: `metal`, `cloth`, `paper`, `wood` and `magic`. Use them as `style=metal`, or just `metal` in key styles, and change the colour with `"metal,#FFD700"`. A style with the same name in a resource pack replaces the built-in one.

To base a style on another one, write its name first: `"dark_wood": "wood,#5C3A1E"`.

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

Which style wins: exact key > wildcard > group. Later packs win over earlier ones, and inside one pack the folder files win over `key_styles.json`. Text that already has its own colour keeps it unless you add `force_color`.

| You want to | Write |
|---|---|
| Match many keys | `*` (any text) or `?` (one character). The more specific pattern wins |
| Exclude keys from wildcards | `"!item.minecraft.petrified_*": ""` (put a wildcard in the value to exclude from that one only) |
| Set only a colour, or use a named style | `"#A0522D"`, `"wood"`, `"wood,#A0522D"`, `"wood,speed=2"` |
| Reuse another key | `"@copy:block.minecraft.chest,fx_add=shake"`. `*` is filled in: `"item.minecraft.*_spawn_egg": "@copy:entity.minecraft.*"` |
| Reuse a group style | `"@copy:@entity:monster"` |
| Change one effect value | `"@copy:block.minecraft.chest,bob.dir=up"` |
| Style a group | `@enchantment:curse`, `@item:#minecraft:swords`, `@attribute`, `@entity:<category>` (`monster`, `creature`, `ambient`, `water_creature`, `water_ambient`, `underground_water_creature`, `axolotls`, `misc`) |
| Style advancements by type | `@advancement:task`, `goal` or `challenge` (add `:description` for descriptions) |
| Change with a boss bar | `"<key>[bossbar=blue]"` (the bar colour) or `"<key>[health<50]"` (percent left; wins over a colour) |
| Include text added after a name | `scope=all` |
| Ignore `§` codes | `legacy=ignore` |
| Decorate icon characters too | `keep_icons=false` |

Each file can also have these settings:

- `"_group": "my_addon"` lets players switch the file off, and `"_intensity": 0.5` weakens its effects.
- `"_requires"`, `"_requires_any"` and `"_excludes"` (lists of mod IDs) load the file only when they apply.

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

## Jade, Better Advancements and books

- **Jade / Jade Addons**: effects, ruby, outlines and key styles work in the Jade tooltip.
- **Better Advancements**: styled titles and descriptions are shown.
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

Requires JDK 21.

```
./gradlew build
./gradlew runClient
```

## Config (`config/textmeta-client.toml`)

The settings can also be changed from the mod list in game.

`animations`, `effectIntensity` (0 to 1; lower = subtler movement), `effectLocations.*` (`world`, `chat`, `tooltip`, `bossBar`, `title`, `actionBar`, `itemName`, `scoreboard`, `screen`, `jade`, `book`: play effects only where you want), `disabledGroups` (names from `"_group"`; all of these can also be switched in the **Settings** tab of `/textmetademo`), `keepIconsPlain` (keeps icon glyphs, such as the hunger icons of icon resource packs, free of colour, outline and character-swap effects; on by default), `rubyScale`, `bookPreview`, `lightweight` (less drawing for outlines), `debugLog`, `markup.chat`, `markup.tooltip`, `markup.render`, `markup.tooltipRubySpacer`, `markup.signInput`

## License

MIT. See [LICENSE](LICENSE).
