# Moving from the old test app to Kideo

The test builds before the rename were `SmartTube Kids PT-PT` (package `org.smarttube.kids`). Kideo has its own package
(`io.github.jcribeiro82.kideo`), so it installs as a new app. Two ways to bring the settings over:

## A. With adb (no PIN needed) — `export_old_app.sh`

For the old **debug** build (adb `run-as` works only with debuggable apps):

```sh
tools/migrate/export_old_app.sh                 # settings, channel list, favourites, quiz level, stickers, voice clips
tools/migrate/export_old_app.sh --include-pin   # ... and keep the same parent PIN
tools/migrate/export_old_app.sh --no-voice --no-push   # only write build/kideo_config.zip
```

It reads `shared_prefs/org.smarttube.kids_preferences.xml`, `files/kids_favorites.json` and `files/voice/*` with
`adb exec-out run-as org.smarttube.kids`, writes a zip in the same format as the app's *Exportar configuração*
(`config.json`, `allowlist.txt`, `favorites.json`, `voice/`) and pushes it to `/sdcard/Download/kideo_config.zip`.
The exported keys follow the skip list of `KidsConfig.java` (read from the source, so it stays in sync); day counters
and run state are never exported.

Then install Kideo: on the first run (fresh install, no PIN yet) it offers **"Importar configuração encontrada"** —
one tap shows the summary and imports (merge); the old web theme is kept. Without `--include-pin` it then asks to
create a PIN ("Cancelar" = later).

### The parent PIN (`--include-pin`)

- Copied **as the old app stores it** (the settings-password field of the `general_data` preference — same format in
  both builds), into a separate zip entry `migration/pin.json`. It is never printed or logged (the script says only
  "copied (hidden)"; the app logs "PIN kept").
- Applied **only** on the first-run import of a fresh install, **only** if the device has no PIN yet, and **only** for
  a zip made by this script (`"migration": "export_old_app"` in `config.json`). The in-app export never contains the
  PIN, and once a PIN exists every import stays behind it.
- Delete `Download/kideo_config.zip` after the migration (it holds the PIN when `--include-pin` was used).

## B. Without a computer

In the old app: *Definições → SmartTube Kids (pais) → Exportar / importar configuração → Exportar com as frases da
voz* (PIN needed there). Install Kideo; the first run offers to import `Download/smarttubekids_config.zip`. A new PIN
is created after it.

Not carried over either way: saved videos, watch statistics, the Home cache (downloaded again).
Android 6+: Kideo needs the storage permission to see the file in Download (Android 5 tablets have it at install).
