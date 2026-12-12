# TextMeta — CurseForge project page text

## Project settings
- Name: TextMeta / Slug: textmeta
- Summary (max 250 chars): Per-character text metadata library: color, size, font, ruby (furigana) and scheduled animation effects for chat, signs, tooltips, boss bars, titles and more. 文字単位の装飾(ルビ・演出)ライブラリ。
- Category: Library & API (and/or Miscellaneous / Utility)
- License: MIT License
- Source: https://github.com/repairbear/textmeta
- Issues: https://github.com/repairbear/textmeta/issues

## File upload
- Game version: 1.20.1 / Mod loader: Forge / Java: 17
- Environment: Client and Server (works with either side only)
- Release type: Beta recommended for the first versions
- File: build/libs/textmeta-1.20.1-<version>.jar  (not the -sources jar)
- Dependencies: none

## Description (paste into the project description)

**TextMeta** lets you attach metadata to individual characters: color, size, font, bold/italic, **ruby (furigana)** and **scheduled animation effects**. It works anywhere Minecraft draws a text component: chat, signs, item tooltips, the hotbar item name, boss bars, titles and the action bar.

**TextMeta** は文字ごとに色・サイズ・フォント・装飾・**ルビ**・**スケジュール演出**を付けられるライブラリMod。チャット、看板、ツールチップ、ホットバーのアイテム名、ボスバー、タイトル、アクションバーで使えます。

### Syntax
`{{text}key=value,...}` — groups can be nested.

```
{{漢字}ruby=かんじ,color=gold}
{{WAVE}fx=wave,color=red}
{{{{{{ダイア}fx=wave}{{モンド}fx="spin(turns=2) tilt(dir=right,deg=25)"}}color=aqua}{{の}size=0.5}{{剣}fx="rainbow+wave"}}ruby=最も使い慣れた剣}
```

### Features
- Ruby with automatic spacing, nested / overlapping decoration
- Effects: bob, wave, shake, spin, tilt, fade (color change), rainbow — in sequences, in parallel, with cooldown (`cooldown=10~20`)
- Translation keys: give any lang key an effect with a resource pack (`assets/textmeta/key_styles.json`)
- `/textmetademo`: interactive demo screen
- Works client-only or server-only. If a Mixin cannot be applied the game does not crash.

Docs & source: https://github.com/repairbear/textmeta
