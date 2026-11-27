# Country pack en-GB (English, United Kingdom)

A small second country pack, mainly to test language switching. The app already has English resources, so there
is no `strings.json`; the pack brings the quiz words, the hero's phrases, the language markers and a short list
of channels that **teach English to young children** (phonics, alphabet, numbers, colours, simple vocabulary songs).

| File | What |
|---|---|
| `manifest.json` | id `io.github.jcribeiro82.kideo.country.en-gb`, hl/gl `en-GB`/`GB`, voice `en-GB-MaisieNeural` (a child voice, so no effect) |
| `allowlist.txt` | official teaching channels, in four rows; disabled lines (`- `) explain why |
| `quiz.json` | alphabet (26 letters), number words, count objects, first-letter words, colours, shapes, animals |
| `phrases.txt` | the hero's phrases in British English, same keys as `tools/voice/phrases.txt` |
| `language.json` | en-GB markers (colour, favourite, mum, nappy...) against en-US (color, favorite, mom, diaper...) |
| `LICENSE.txt` | CC BY 4.0 (data) |

No `names.txt`: en-GB uses the on-device name generation only.

Build: `python tools/packs/build_pack.py packs/en-GB` (add `--no-voice` to build offline).

## Contributions welcome

This list is deliberately short. If you know an **official** channel that teaches English to 3-6 year olds
(British English preferred), check it with `tools/packs/find_channels.py "<name>" --pack packs/en-GB`, read at
least 10 recent titles, and open a pull request (see `CONTRIBUTING-packs.md`). Corrections to the phrases and quiz
words by native speakers are very welcome too.
