# Country pack template

Copy this folder to `packs/<locale>/` (e.g. `packs/es-ES/`) and replace every example value.
The full recipe and the verification rules are in [`CONTRIBUTING-packs.md`](../../CONTRIBUTING-packs.md); the pack
design is in [`docs/PACKS.md`](../../docs/PACKS.md). Working examples: [`packs/pt-PT`](../pt-PT),
[`packs/en-GB`](../en-GB).

## manifest.json (JSON has no comments, so the fields are explained here)

| Field | Required | Meaning |
|---|---|---|
| `format` | yes | Always `1`. |
| `type` | yes | `"country"` for this kind of pack (`"hero"` packs carry art and are built differently). |
| `id` | yes | Reverse-DNS, only `a-z 0-9 . _ -`, 3-64 characters, e.g. `org.example.kids.country.es-es`. A higher `version` with the same id replaces the installed pack. |
| `version` | yes | Integer, 1 or more. Increase it for every release. |
| `name`, `author`, `licence` | yes | Shown in the parent settings. `licence` is an SPDX id such as `CC-BY-4.0`. |
| `credits` | no | Who made the list, words and voice. |
| `minApp` | no | Pack level the app must support (1). |
| `locale` | yes | `xx` or `xx-YY` (`pt-PT`, `en-GB`, `es`). |
| `displayName` | yes | Name of the language/country in that language. |
| `flag` | no | `flag.webp` or `.png`, up to 1280x800. |
| `content.hl`, `content.gl` | no | YouTube interface language and region used for the home rows and searches. |
| `strings` | no | `strings.json`: overrides of the app's `kids_*` texts. Only `{name}` and `{hero}` tokens are allowed. Not needed when the app already has the language. |
| `quiz` | no | `quiz.json`: the challenge words (format below). |
| `allowlist` | no | `allowlist.txt`: the approved channels (format in the file's comments). |
| `language` | no | `language.json`: markers of this language variant against a close one. |
| `names` | no | Folder of the names library in the zip (`names/`), built from `names.txt`. |
| `voice.phrases` | no | `phrases.txt`: the hero's phrases, same keys in every language. |
| `voice.clips` | no | Folder of the generic clips in the zip (`voice/`). |
| `voice.generator` | no | Read by `build_pack.py`: `engine` (`edge-tts`), `voice` (see `python -m edge_tts --list-voices`), `rate`, `pitch`, `effect` (`child` turns an adult voice into a child's voice, `none` for a voice that is already a child's), `hero` (hero name used in the named clips). |

Paths are relative, with `/`, never `..` or absolute.

## quiz.json

Pictures are drawn by position, so `count.objects` (apple, star, balloon, fish, flower, car), `animals`
(cow, cat, dog, duck, sheep, pig), `shapes` (circle, square, triangle, star) and `colors` (red, blue, yellow,
green, orange, purple, black, white) have a **fixed number, order and `clip` id** - translate only the words.
`firstLetter` is free: each `clip` needs a `q_comeca_<clip>` line in `phrases.txt`. `letters` is the alphabet used
by the letter questions, `easyLetters` the letters asked first. Templates use `{word}`, `{n}`, `{x}`, `{target}`,
`{sound}`, `{name}`; an object may carry its own `prompt`/`morePrompt` when grammar needs it (gender, plural).

## Other files

- `strings.json`: example keys only; copy the keys you need from `common/src/main/res/values/kids_strings.xml`.
- `allowlist.txt`, `phrases.txt`, `names.txt`, `language.json`: the format is explained at the top of each file.
- `LICENSE.txt`: required in every pack. Keep the note that channels/videos belong to their owners.

Check and build: `python tools/packs/build_pack.py packs/<locale> --no-voice` (offline), then without `--no-voice`
to generate the voice clips.
