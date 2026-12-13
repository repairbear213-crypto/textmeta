# TextMeta

Per-character text metadata library for Minecraft Forge 1.20.1 — color, size, font, ruby (furigana) and scheduled animation effects, usable anywhere Minecraft renders a text Component (chat, signs, tooltips, hotbar item name, boss bar, title, action bar, ...).

Minecraft Forge 1.20.1 向けの、文字単位メタデータ(色・サイズ・フォント・ルビ・スケジュール演出)ライブラリMod。チャット、看板、ツールチップ、ホットバーのアイテム名、ボスバー、タイトル、アクションバーなど、Component を描画するあらゆる場所で使えます。

- Mod ID: `textmeta` / License: MIT / Author: repairbear
- Works client-only or server-only (the server side only adds `/textmeta` commands). No other mod required.

## Syntax / 記法

```
{{target text}key=value,key=value,flag}
```

Quote values that contain `,` `}` or spaces: `ruby="a,b"`. Commas inside parentheses do not split a value, so `fx=fade(from=none,to=red,time=1) wave(time=3)` needs no quotes. `\` escapes the next character. Invalid markup is shown as plain text.

| Key | Example | Notes |
|---|---|---|
| color | `red`, `#FF8800` | vanilla style |
| bold / italic / underline / strike / obfuscated, `format=bold\|italic` | `bold` | vanilla style |
| font | `font=minecraft:alt` | vanilla style |
| size | `size=2` (0.25–4) | multiplies when nested |
| ruby (rubi), ruby_size | `ruby=かんじ` `ruby_size=0.8` | over the whole group |
| fx | `fx=wave` / `fx="step step+step"` | see below |
| cooldown, stagger, delay, repeat | `cooldown=10~20` | cycle control |

### Nesting / 入れ子

```
{{{{{{ダイア}fx=wave}{{モンド}fx="spin(turns=2) tilt(dir=right,deg=25)"}}color=aqua}{{の}size=0.5}{{剣}fx="rainbow+wave"}}ruby=最も使い慣れた剣}
```

Colors/format/font: inner wins · size: multiplied · effects: each layer plays independently · ruby: whole group.

### Effects / 演出

Sequence with spaces (or `>`), parallel with `+`: `fx="fade(from=none,to=blue,time=1) bob(time=1) spin(turns=2)"`

| Name | Arguments |
|---|---|
| bob / wave | speed (Hz), amp (px), phase, time |
| shake | speed, amp, time |
| spin | speed (turns/s), turns, dir=cw\|ccw, ease=smooth\|linear |
| tilt | dir=left\|right\|up\|down, deg, in, hold, back=same\|fast, out |
| fade | from, to (color / none), time |
| rainbow | speed, sat (default 0.35), bri, spread |

### Named styles / 名前付きスタイル (`metadata_key`)

Long specifications can be defined once in a resource pack and referenced by a short key, which helps where the input length is limited (signs, anvil, chat).

`assets/<namespace>/textmeta_styles.json`:

```json
{ "intro": "fx=\"fade(from=none,to=gold,time=1) wave(time=3)\",cooldown=5~10,color=gold" }
```

```
{{Hello}metadata_key=intro}          // namespace omitted = textmeta:   (aliases: style=, mk=)
{{Hello}metadata_key=mymod:intro}
```

Values written next to `metadata_key` win over the definition. Definitions cannot reference other definitions. Colour/format/font from a definition are applied when the text is parsed on the client (chat, tooltips, signs, hotbar...); if the text was parsed on the server (`/textmeta say`), only effects, size and ruby are resolved on the client.
`/textmetademo` → **Styles** tab lists what is loaded.

### Translating effect names / 演出の名前と説明の翻訳

The demo screen's **Effects** tab shows `textmeta.effect.<namespace>.<path>.name` and `.desc` (use `.` for `/` in the path), e.g. `textmeta.effect.mymod.bounce.name`. Add them to your mod's lang files; without them the `EffectInfo` summary is shown. Do not write `{{` in lang values.

### Translation keys / 翻訳キー

`assets/textmeta/key_styles.json` in any resource pack (reload with F3+T):

```json
{ "attribute.name.generic.attack_damage": "fx=wave,color=gold" }
```

Markup inside lang values (`"key": "{{text}fx=wave}"`) also works; `%s` arguments are preserved.

## Commands

- `/textmeta preview <markup>`, `/textmeta say <markup>` (op)
- `/textmetademo` (client): tabs - **Editor** (free input), **Effects** (every effect key with preview, including other mods'), **Styles** (resource-pack definitions)

## API

```java
Component c = TextMetaApi.parse("{{漢字}ruby=かんじ}");        // common (server safe)
Component t = TextMetaApi.transform(component);                 // resolve markup in an existing Component
TextEffects.register(new ResourceLocation("mymod", "bounce"), params -> new MyEffect(params),
        new EffectInfo("Bouncing", "speed amp", "mymod:bounce"));   // shown in the demo screen's Effects tab
```

## Compatibility & performance notes

- One Mixin hook on Font's per-glyph output, plus two small ones on Component → text conversion. Ordinary glyphs return after a single field check. No replacement of vanilla rendering and no tooltip/GUI-specific hooks.
- Modern UI: supported. When Modern UI's text engine is enabled, a separate Mixin (applied only if Modern UI is installed) hands text that carries TextMeta layers to a compatibility renderer built on `Font#drawInBatch`; all other text is left to Modern UI untouched. No compile-time dependency on Modern UI. Text with a background colour and glow-ink sign outlines are handled too. Known difference: kerning between an animated glyph and its neighbours is not applied.
- The Mixin config is `required: false`: if a Mixin cannot be applied (e.g. another mod conflicts), the game does not crash — only color/format/font remain.
- All parsing is bounded (input length, nesting depth, work budget); decoded data is cached.
- Known limitations: size changes do not affect layout measurement (tooltip box width, wrapping); underline/strikethrough do not follow rotation or scaling; ruby does not change line height (a blank line is added in tooltips; use the vanilla "Line Spacing" option for chat).

## Building

Requires JDK 17.

```
./gradlew build        # jar: build/libs/textmeta-1.20.1-<version>.jar
./gradlew runClient
```

## Config (`config/textmeta-client.toml`)

`animations`, `rubyScale`, `markup.chat`, `markup.tooltip`, `markup.render`, `markup.tooltipRubySpacer`, `markup.signInput`

## License

MIT — see [LICENSE](LICENSE).
