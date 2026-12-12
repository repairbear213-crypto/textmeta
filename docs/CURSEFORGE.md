# TextMeta 窶・CurseForge project page text

## Project settings
- Name: TextMeta / Slug: textmeta
- Summary (max 250 chars): Per-character text metadata library: color, size, font, ruby (furigana) and scheduled animation effects for chat, signs, tooltips, boss bars, titles and more. 譁・ｭ怜腰菴阪・陬・｣ｾ(繝ｫ繝薙・貍泌・)繝ｩ繧､繝悶Λ繝ｪ縲・- Category: Library & API (and/or Miscellaneous / Utility)
- License: MIT License
- Source: https://github.com/repairbear213-crypto/textmeta
- Issues: https://github.com/repairbear213-crypto/textmeta/issues

## File upload
- Game version: 1.20.1 / Mod loader: Forge / Java: 17
- Environment: Client and Server (works with either side only)
- Release type: Beta recommended for the first versions
- File: build/libs/textmeta-1.20.1-<version>.jar  (not the -sources jar)
- Dependencies: none

## Description (paste into the project description)

**TextMeta** lets you attach metadata to individual characters: color, size, font, bold/italic, **ruby (furigana)** and **scheduled animation effects**. It works anywhere Minecraft draws a text component: chat, signs, item tooltips, the hotbar item name, boss bars, titles and the action bar.

**TextMeta** 縺ｯ譁・ｭ励＃縺ｨ縺ｫ濶ｲ繝ｻ繧ｵ繧､繧ｺ繝ｻ繝輔か繝ｳ繝医・陬・｣ｾ繝ｻ**繝ｫ繝・*繝ｻ**繧ｹ繧ｱ繧ｸ繝･繝ｼ繝ｫ貍泌・**繧剃ｻ倥￠繧峨ｌ繧九Λ繧､繝悶Λ繝ｪMod縲ゅメ繝｣繝・ヨ縲∫恚譚ｿ縲√ヤ繝ｼ繝ｫ繝√ャ繝励√・繝・ヨ繝舌・縺ｮ繧｢繧､繝・Β蜷阪√・繧ｹ繝舌・縲√ち繧､繝医Ν縲√い繧ｯ繧ｷ繝ｧ繝ｳ繝舌・縺ｧ菴ｿ縺医∪縺吶・
### Syntax
`{{text}key=value,...}` 窶・groups can be nested.

```
{{貍｢蟄抑ruby=縺九ｓ縺・color=gold}
{{WAVE}fx=wave,color=red}
{{{{{{繝繧､繧｢}fx=wave}{{繝｢繝ｳ繝厭fx="spin(turns=2) tilt(dir=right,deg=25)"}}color=aqua}{{縺ｮ}size=0.5}{{蜑｣}fx="rainbow+wave"}}ruby=譛繧ゆｽｿ縺・・繧後◆蜑｣}
```

### Features
- Ruby with automatic spacing, nested / overlapping decoration
- Effects: bob, wave, shake, spin, tilt, fade (color change), rainbow 窶・in sequences, in parallel, with cooldown (`cooldown=10~20`)
- Translation keys: give any lang key an effect with a resource pack (`assets/textmeta/key_styles.json`)
- `/textmetademo`: interactive demo screen
- Works client-only or server-only. If a Mixin cannot be applied the game does not crash.

Docs & source: https://github.com/repairbear213-crypto/textmeta
