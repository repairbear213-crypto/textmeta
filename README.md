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
| outline | `outline=red` | outline colour |
| blur | `blur=0.8` | ink bleed (0 to 1) |
| sup / sub | `sup` `sub` | superscript / subscript |
| emphasis | `emphasis=dot` `emphasis=circle` | emphasis dots (below the text when ruby is used) |
| underline / strike | `underline=double` `strike=dashed` | `double` `dashed` `dotted` (plain `underline` is a solid line) |
| link | `link="https://example.com"` | clickable link (http / https only). Click to open, in chat and on any screen |
| fx | `fx=wave` / `fx="fade(from=none,to=red,time=1) wave"` | see Effects |
| cooldown, stagger, delay, repeat | `cooldown=10~20` | timing of effects |

### Nesting

```
{{{{{{ダイア}fx=wave}{{モンド}fx=spin}}color=aqua}{{の}size=0.5}}ruby=だいやのもんど}
```

Color, format and font: the inner one wins. Size: multiplied. Effects: each layer plays on its own. Ruby: applies to the whole group.

### Effects

Play in order with a space (or `>`), or at the same time with `+`: `fx="fade(from=none,to=blue,time=1) bob(time=1) spin(turns=2)"`

| Name | Arguments |
|---|---|
| bob / wave | speed, amp, phase, time |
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

Notes:
- `swap` shows the new text in the same slots as the original, so keep the length similar. `,` `(` `)` `=` cannot be used in the text.
- `shuffle` works on up to 64 characters per group.
- `smooth=0.4` on `shuffle` / `swap` cross-fades the change instead of switching instantly.
- `shatter(fall=250,fade=1,back=0)` makes the pieces fall away and fade out.
- `flip` squashes the text instead of mirroring it.

### Named styles (`metadata_key`)

Define a long style once in a resource pack and use it by a short name. This is useful where input length is limited (signs, anvil, chat).

`assets/<namespace>/textmeta_styles.json`:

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

Style any translatable text with `assets/textmeta/key_styles.json` in a resource pack (reload with F3+T):

```json
{ "attribute.name.generic.attack_damage": "fx=wave,color=gold" }
```

Markup inside lang values (`"key": "{{text}fx=wave}"`) also works.

## Commands

- `/textmeta preview <markup>`, `/textmeta say <markup>` (op)
- `/textmetademo` (client_side): **Editor** for free input (every preset is shown below, scroll with the mouse wheel), **Effects** to preview every effect (including those from other mods), **Keys** for the keys that work without effects, **Styles** to check resource pack styles

## API

```java
Component c = TextMetaApi.parse("{{漢字}ruby=かんじ}");
Component t = TextMetaApi.transform(component);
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

`animations`, `rubyScale`, `markup.chat`, `markup.tooltip`, `markup.render`, `markup.tooltipRubySpacer`, `markup.signInput`

## License

MIT. See [LICENSE](LICENSE).
