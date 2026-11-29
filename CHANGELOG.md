# Changelog

Release notes of Kideo (`major.minor.patch`; the SmartTube version it is based on is given in each release).
Copy the section of a release into its GitHub release notes.

## Template

```markdown
## <version> (<YYYY-MM-DD>) — based on SmartTube <upstream version>

**Download:** `Kideo_<version>_universal.apk` (one APK for 32/64-bit ARM and x86, Android 5.0+).
Check it with `SHA256SUMS.txt`. Packs (optional, import from Download in Pacotes):
`io.github.jcribeiro82.kideo.country.pt-pt-<v>.zip`, the names library in parts
`io.github.jcribeiro82.kideo.country.pt-pt-names-<n>-<v>.zip` (import all of them; the hero then says the ~200
commonest names without generating them), `io.github.jcribeiro82.kideo.country.en-gb-<v>.zip`.

### Novidades / New
- ...

### Correções / Fixes
- ...

### Notas / Notes
- Kideo é um fork não oficial do SmartTube (yuliskov, MIT); não é afiliado ao YouTube/Google. The on-device voice uses Microsoft's unofficial
  read-aloud service (may stop working).
```

## 1.0.0 (unreleased) — based on SmartTube 32.83

First public release (formerly tested as "SmartTube Kids PT-PT", package `org.smarttube.kids`;
move the settings with Export/Import configuration).

### Novidades / New
- Only parent-approved channels (strict mode by default), kids Home with one row per section, favourites, sticker album.
- Original animated hero with voice (child voice), greetings and chatter levels, learning challenges (counting, fingers,
  dominoes, numbers, letters, first letter, colours, shapes, animals, shadows, sizes), adaptive difficulty.
- Screen time by playback time, movement breaks, bedtime with calm videos, goodbye screen.
- Saved videos and offline playback, background completion, fast start, low-memory defaults for Android 5 tablets.
- Country and hero packs (data only), first-run country/language choice, built-in Portugal + English (UK) example pack.
- Names spoken by the hero, made on the device (Microsoft Edge TTS + child voice effect), or from the pack's names library.
- Export/import configuration; optional update check against GitHub Releases (never installs).
