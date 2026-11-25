# Packs: hero and country as data plugins (design)

Status: design only. Implementation starts after the video cache / offline work is delivered.

Goal: a neutral core app. The **hero** (art, palette, optional voice) and the **country** (language, strings,
quiz content, channel seed, voice) are importable zip files ("packs"), so other people can contribute them
without touching code. The app ships with one hero pack (the original hero, named "Herói") and the pt-PT
country pack, both built from this repository.

## Principles

- **Data only.** No code, no scripts, no HTML. JSON, text, PNG/WebP images, MP3/OGG Vorbis audio.
- **Bitmaps at runtime.** Android cannot inflate VectorDrawables from files. Imported packs therefore use PNG/WebP.
  The bundled default packs can keep the build-time vectors (`res/`), exposed through the same Java interface.
- **Validated on import**, copied into `files/packs/<type>/<id>/`, never executed or loaded from Download/.
- **Licence and credits are required** in every manifest and shown in the parent settings.
- **No third-party trademarks or characters.** The import screen says so. The user is responsible for what they import.
- **No personal data.** The child's name stays in app prefs. Packs never contain it. Named voice clips stay a
  separate, local voice pack (as today).

## Common layout

```
mypack.zip
  manifest.json        required
  LICENSE.txt          required (licence text or a link and summary)
  ...                  files referenced by the manifest (relative paths, no "..", no absolute paths)
```

Common manifest fields:

```json
{
  "format": 1,
  "type": "hero" | "country",
  "id": "org.example.hero.rocket",
  "version": 3,
  "name": "Rocket Girl",
  "author": "Jane Doe",
  "licence": "CC-BY-4.0",
  "credits": "Art: Jane Doe. Voice: generated with ...",
  "minApp": 1
}
```

`id` is a reverse-DNS string (`[a-z0-9._-]`, max 64 characters). A newer `version` with the same id replaces the
installed pack.

## Hero pack

```json
{
  "type": "hero",
  "displayName": "Herói",
  "spokenName": "Herói",
  "palette": { "primary": "#1565C0", "secondary": "#D32F2F", "accent": "#FFD54F", "background": "#0D3C8C" },
  "art": {
    "mark":      "art/mark.webp",
    "logo":      "art/logo.webp",
    "splash":    "art/splash.webp",
    "hero":      "art/hero.webp",
    "loader":    { "frames": ["art/loader_0.webp", "art/loader_1.webp", "art/loader_2.webp"], "frameMs": 120 },
    "cheer":     ["art/cheer_0.webp", "art/cheer_1.webp"],
    "greeting":  "art/greeting.webp",
    "breakPoses": { "jump": "art/move_jump.webp", "stretch": "art/move_stretch.webp", "spin": "art/move_spin.webp" },
    "glove":     "art/glove.webp",
    "background": "art/background.webp"
  },
  "voice": { "pt-PT": "voice/pt-PT/" }
}
```

- `mark`, `hero` and `glove` are required. Every other image falls back to the default hero's image.
- Loader: an image sequence (`AnimationDrawable`), at least 120 dp on screen, as today.
- `voice` is optional. It holds generic clips (no child name) per locale, using the keys from the country pack's
  `phrases.txt`. The voice lookup order stays: personal voice pack, then hero pack voice for the active locale,
  then TTS.

## Country pack

```json
{
  "type": "country",
  "locale": "pt-PT",
  "displayName": "Português (Portugal)",
  "flag": "flag.webp",
  "content": { "hl": "pt", "gl": "PT" },
  "strings": "strings.json",
  "quiz": "quiz.json",
  "allowlist": "allowlist.txt",
  "language": "language.json",
  "voice": {
    "phrases": "phrases.txt",
    "generator": { "engine": "edge-tts", "voice": "pt-PT-DuarteNeural", "rate": "+15%", "pitch": "+35Hz" },
    "clips": "voice/"
  }
}
```

- `strings.json`: `{ "kids_greet_morning": "Bom dia, {name}!", ... }`. It overrides only the `kids_*` strings
  (the upstream UI keeps the Android locale resources). Unknown keys are ignored, and `{name}`/`{hero}` tokens
  are checked.
- `quiz.json`: alphabet, first-letter words (`{ "letter": "A", "word": "ABELHA", "image": "quiz/abelha.webp" }`),
  number words 0–10, colour names and values, shape names. A missing image falls back to the word only.
- `allowlist.txt`: the current seed format (`id | name | notes`, `# Section` headers, `- ` = disabled,
  `UCmain,UCalias`). It is merged with the same "don't re-add what the parent removed" rule.
- `language.json`: markers for the language detector (`{ "positive": [...], "negative": [...],
  "negativeLocale": "pt-BR" }`).
- `voice.generator` is read by `tools/voice/gen_voice.py --pack <dir>`. The app only plays the clips.

## Limits (checked on import)

| Item | Limit |
|---|---|
| Zip size | 40 MB (hero), 60 MB (country with voice) |
| Entries | 2000. No symlinks, no `..`, no absolute paths, no nested zips |
| Allowed files | `.json .txt .webp .png .mp3 .ogg` (and `LICENSE*`) |
| Images | decoded size up to 1280x800; mark/hero/glove square up to 512x512; checked with `BitmapFactory` bounds |
| Text/JSON | 512 KB per file, UTF-8 |
| Audio | 1 MB per clip |

If a check fails, the import is rejected with a message, and nothing is installed (it is extracted to a temp
directory first, then renamed).

## App changes (when implemented)

- `kids/packs/PackManager`: import (validate, extract, register), list, activate, delete. Active ids are kept in
  prefs.
- `HeroPack` / `CountryPack` interfaces, each with two implementations: bundled (resources) and file (imported).
  The current code calls are replaced in one place each:
  - `R.drawable.kids_*` → `HeroPack.getDrawable(...)`
  - `R.string.kids_*` → `CountryPack.getString(...)`
  - `KidsQuestion` data → `CountryPack.quiz()`
  - seed raw file → `CountryPack.allowlist()`
  - `KidsVoice` lookup → adds the hero pack voice
- Theme colours: the browse theme keeps static styles. The pack palette is applied at runtime where we already
  draw (title bar, cards' selected colour, loader caption, quiz/break screens). Leanback widgets that only read
  theme attributes keep the default palette.
- Parent settings → **"Pacotes"**: import zip (from `Download/`), choose the active hero, choose the active
  country, view credits and licence, delete.
- Launcher icon: on Android 5 the icon cannot be changed at runtime (it can only be switched between
  activity-aliases declared in the manifest). The launcher icon stays the app default, and packs change in-app
  branding only. Optional later work: 2–3 neutral icon variants as aliases (the upstream app already uses one
  alias, `SplashActivityAlt`).

## Tooling

- `tools/packs/build_pack.py <folder> -o pack.zip`: reads `manifest.json`, checks every rule above (the same
  checks as the app), converts PNG to WebP when asked, and writes the zip in a stable order.
- `tools/packs/schema/hero.schema.json` and `country.schema.json` (JSON Schema draft-07), used by
  `build_pack.py` and documented here.
- The bundled defaults are produced from `tools/kids_art` (vectors). A `--raster` option exports PNG copies, so
  the default hero can also be shipped as an example pack.

## Plan and effort (estimate)

| Step | Work | Days |
|---|---|---|
| 1 | Manifest/schema, `build_pack.py` with validation, example packs exported from the defaults | 1.5 |
| 2 | `PackManager`: import, validation, extract and activate, with unit tests for the validation rules | 1.5 |
| 3 | `CountryPack`: strings, quiz data, seed, hl/gl, language markers; pt-PT pack from the current resources | 2 |
| 4 | `HeroPack`: drawables, loader sequence, palette at runtime; default hero from the vectors | 2 |
| 5 | Voice lookup through packs, `gen_voice.py --pack` | 0.5 |
| 6 | Parent settings "Pacotes" (import, choose, credits, delete) | 1 |
| 7 | Docs (this file becomes the user guide), device tests on API 21 (memory: decode images at screen size, recycle) | 1 |
| | **Total** | **~9.5** |

Risks:
- Memory on 1 GB devices: decode images with `inSampleSize` to the view size and cache them.
- Leanback theme attributes can't be changed at runtime, so the palette is partial.
- Translations: strings outside `kids_*` stay with the Android locale.
