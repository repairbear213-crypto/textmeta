# TextMeta
## Currently in BETA!!
There are known rendering issues, primarily with signs!!

## About
**TextMeta** lets you attach metadata to individual characters: color, size, font, bold/italic, **ruby (furigana)** and **scheduled animation effects**. It works anywhere Minecraft draws a text component: chat, signs, item tooltips, the hotbar item name, boss bars, titles and the action bar.
- License: MIT License
- Source: https://github.com/repairbear213-crypto/textmeta
- Issues: https://github.com/repairbear213-crypto/textmeta/issues

## Requirements
- Game version: 1.20.1 / Mod loader: Forge / Java: 17
- Environment: Client and Server (works with either side only)
- Dependencies: none

### Syntax
`{{text}key=value,...}` — groups can be nested.

```
{{漢字}ruby=かんじ,color=gold}
{{WAVE}fx=wave,color=red}
{{{{{{ダイア}fx=wave}{{モンド}fx="spin(turns=2) tilt(dir=right,deg=25)"}}color=aqua}{{の}size=0.5}{{剣}fx="rainbow+wave"}}ruby=最も使い慣れた剣}
```

### Features
- Ruby with automatic spacing, nested / overlapping decoration
- Effects: bob, wave, shake, spin, tilt, fade (color change), rainbow, flip (3D turn), obfuscate, scramble, shuffle, swap (change the text), fadein / fadeout, blink, fly, shatter, outline, pulse, glitch (any effect can also run only on random characters) — in sequences, in parallel, with cooldown (`cooldown=10~20`)
- Styling keys: `opacity`, `outline`, `blur`, `sup` / `sub`, `emphasis` (dots), `underline` / `strike` styles (`double` / `dashed` / `dotted`), `link`
- Translation keys: give any lang key an effect with a resource pack (`assets/textmeta/key_styles.json`)
- Named styles: define effects in a resource pack and use `{{text}metadata_key=NAME}` (great for length-limited inputs)
- `/textmetademo`: demo screen with Editor / Effects list with previews / Styles tabs
- Works client-only or server-only. If a Mixin cannot be applied the game does not crash.

# Compatibility:
- Compatible with Modern UI's text engine (ruby / effects still render).