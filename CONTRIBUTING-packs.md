# Contributing a country pack or a channel list

> **Resumo em português:** um pacote de país é uma pasta `packs/<locale>/` com dados (lista de canais, palavras
> dos desafios, frases do herói, marcadores de língua, nomes). Copiar `packs/_template`, procurar canais com
> `tools/packs/find_channels.py`, rever cada canal à mão (só canais oficiais, pelo menos 10 títulos recentes na
> variante certa da língua, sem reuploads, sem "AI slop", sem unboxing/partidas/brinquedos), verificar com
> `verify_list.py`, construir com `build_pack.py` e abrir um pull request. Conteúdo para crianças mais velhas
> fica na lista como desativado (`- `) com uma nota.

A country pack is data only (JSON, text, images, audio): no code. The app validates it on import with the same
rules as `tools/packs/build_pack.py`. Design: [`docs/PACKS.md`](docs/PACKS.md).

## Recipe

1. **Copy the template.** `cp -r packs/_template packs/<locale>` (e.g. `packs/es-ES`). Edit `manifest.json`
   (id, locale, displayName, `content.hl`/`gl`, voice), and read `packs/_template/README.md` for every field.
2. **Find channels.**
   ```
   python tools/packs/find_channels.py "canciones infantiles" "dibujos animados" --pack packs/es-ES --out draft.txt
   ```
   For each search it lists the channels (id, title, @handle, subscribers), reads each channel's RSS feed (15
   latest uploads), scores the titles with your `language.json` markers and flags: likely official, VEVO/Topic
   alias, mostly Shorts, live 24/7, inactive since YYYY, possible AI slop. `draft.txt` has suggested lines:
   enabled, `- ` disabled, or `# excluded: reason`.
3. **Review by hand.** Open every candidate channel on YouTube and apply the rules below. Copy the good lines
   into `allowlist.txt` under a single-line `# Section` header (the row title on the home screen), and write the
   reason in the notes column. Keep a `# Excluded: ...` comment for channels you rejected, so nobody re-adds them.
4. **Verify.**
   ```
   python tools/packs/verify_list.py packs/es-ES/allowlist.txt --aliases
   ```
   It re-checks every channel: dead or renamed, language drift, inactivity, duplicate ids, missing VEVO/Topic
   aliases. `--rewrite` writes the findings into the notes column (`[verify YYYY-MM-DD: ...]`), keeping
   everything else. Run it again before every release.
5. **Build and open a pull request.**
   ```
   python tools/packs/build_pack.py packs/es-ES --no-voice     # offline: checks and zips the data
   python tools/packs/build_pack.py packs/es-ES                # + the voice clips
   ```
   The zip goes to `dist/packs/<id>-<version>.zip` (not committed). Open a pull request with the `packs/<locale>/`
   folder (no audio, no zip) and fill in the checklist of the "New country pack" issue/PR template. You can also
   open an issue with the list attached if you don't use git.

## Verification rules

- **Official channels only**: the channel of the studio, broadcaster, publisher or artist (verified badge, links
  from the official website, or the "- Topic"/VEVO channel of the same artist as an alias).
- **Check at least 10 recent titles** (and some descriptions) for the language *and the regional variant*:
  pt-PT and pt-BR, es-ES and es-419, en-GB and en-US use different words; `language.json` helps but a human decides.
- **No fan re-uploads**, compilations of other people's videos, or "full episodes" channels that are not the
  owner's. A re-upload can be kept as disabled with a note only when there is no official alternative.
- **No AI slop**: mass-produced, templated titles ("Wrong Heads", "Finger Family" variations, surprise eggs),
  synthetic voices over random animations.
- **No unboxing, prank, toy-review or "challenge" channels**, no influencer families, no gaming.
- **Content for older children** (7+: action, fights, teen series) stays in the list as **disabled** (`- `) with
  a note such as `7+: ...`, so parents can enable it.
- **Dialogue-free channels** (no words, works in any language) are allowed in country packs **only if official**;
  write `sem diálogos` / `sem palavras` in the notes (the app recognises these words), and `calma`/`calmo` for
  calm content (allowed before bedtime).
- Inactive channels (no upload for 12+ months) may stay, enabled or not, with `inactive since YYYY` in the notes.
- No personal data, ever: no child's name, no photos of your family.

## The data files

- **`allowlist.txt`**: `UCmain[,UCalias...] | name | notes`, `- ` prefix = disabled, `#` comments. A single comment
  line right above channels (after a blank line) is the section title; the title is cut at `:` or ` - `, and a
  one-word `(bracket)` is kept. Same parser as the app (`AllowedChannelData.parseText`).
- **`strings.json`**: overrides of the app's `kids_*` texts (keys from `common/src/main/res/values/kids_strings.xml`).
  Only `{name}` and `{hero}` tokens are allowed. Not needed when the app already ships the language.
- **`quiz.json`**: the challenge words. Pictures are drawn by position, so count objects, animals, shapes and colours
  keep a fixed order and `clip` id; translate the words. See `packs/_template/README.md` and `packs/en-GB/quiz.json`.
- **`phrases.txt`**: the hero's phrases, `key | generic phrase | phrase with {nome}/{heroi}`. The keys are the same
  in every language (`tools/voice/phrases.txt` is the master list); every `firstLetter` word of `quiz.json` needs a
  `q_comeca_<clip>` line. `build_pack.py` warns about missing keys (the app falls back to on-device TTS).
- **`language.json`**: `{"variant": {"locale", "other", "positive": [...], "negative": [...], "positiveWeak",
  "negativeWeak", "positivePatterns", "negativePatterns"}}` - words of your variant (+2), words of the close variant
  (-2). The app uses it to warn parents about videos in the other variant; the tools use it to score channels.

## Names library

`names.txt` lists the most registered first names of children in the country (cite the public source in a comment),
one per line, optionally `Name | how to say it`. `build_pack.py` generates, for every name, only the phrases with
`{nome}` into `names/<normalised>/<key>__nome.ogg` (`José` -> `jose`, `Ana Rita` -> `ana_rita`), so the hero can say
the child's name without the parents recording anything. Use `--names-limit N` while testing. When the main zip
would be over ~30 MB or 2000 entries, the names go into parts `<id>-names-<n>-<version>.zip` (whole names, each part
within the import limits, ids `<id>.names-<n>`); each part is imported on its own and the app looks for a name in all
installed parts of the active language (they are not offered as countries). A pack
without `names.txt` uses on-device name generation only.

## Voice generation

```
pip install -r tools/voice/requirements.txt      # edge-tts >= 7.3, praat-parselmouth, soundfile, numpy
python -m edge_tts --list-voices | grep es-ES    # choose a voice
```

`build_pack.py` calls `tools/voice/gen_voice.py --generic-only` with the `voice.generator` settings of the manifest
(`effect: child` makes an adult neural voice sound like a child; use `none` if the voice is already a child's).
Clips are Ogg Vorbis mono (Android 5 compatible) and cached in `dist/packs/cache/<id>/`. Generated audio is not
committed to the repository.

## Limits (checked by build_pack.py and by the app on import)

| Item | Limit |
|---|---|
| Zip | 60 MB (country), 40 MB (hero), 2000 entries; the names library is split into parts above ~30 MB or 2000 entries |
| Entries | 2000, relative paths only (no `..`, no absolute paths, no `\`) |
| File types | `.json .txt .webp .png .ogg .mp3` and `LICENSE*`/`LICENCE*` |
| Text/JSON | 512 KB per file, UTF-8 |
| Audio | 1 MB per clip |
| Images | 4 MB per file, up to 1280x800 |

Run the tool tests with `python -m unittest discover tools/packs/tests`.
