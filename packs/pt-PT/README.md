# Pacote de país pt-PT (Português de Portugal)

Fonte do pacote de país incluído na app. `tools/packs/build_pack.py packs/pt-PT` gera o zip
(`io.github.jcribeiro82.kideo.country.pt-pt-<versão>.zip`).

| Ficheiro | O quê |
|---|---|
| `manifest.json` | id, versão, locale, hl/gl (`pt-PT`/`PT`), voz (edge-tts `pt-PT-DuarteNeural`, efeito `child`) |
| `allowlist.txt` | cópia de `smarttubetv/src/stkids/res/raw/kids_allowlist_seed.txt` (lista de canais aprovados) |
| `phrases.txt` | cópia de `tools/voice/phrases.txt` |
| `quiz.json` | palavras e perguntas dos desafios (o mesmo conteúdo que `KidsQuestion`) |
| `strings.json` | textos `kids_*` gerados a partir dos recursos da app (não editar aqui à mão) |
| `language.json` | marcadores pt-PT contra pt-BR (cópia do `variant` de `common/src/main/res/raw/kids_language.json`) |
| `names.txt` | ~200 nomes próprios mais registados em Portugal: a biblioteca de nomes (`names/<nome>/<chave>__nome.ogg`) |
| `LICENSE.txt` | CC BY 4.0 (dados); voz e canais com as notas indicadas |

**Por agora, `tools/voice/phrases.txt` e `kids_allowlist_seed.txt` continuam a ser os originais**: ao mudar um
deles, copiar para aqui (ou o contrário) até a app passar a ler só o pacote.

Construir:

```
python tools/packs/build_pack.py packs/pt-PT --no-voice                 # só dados (offline)
python tools/packs/build_pack.py packs/pt-PT                            # + voz genérica (voice/)
python tools/packs/build_pack.py packs/pt-PT --names-limit 20           # + 20 nomes da biblioteca
python tools/packs/build_pack.py packs/pt-PT --snapshot                 # + snapshot/home.json (vídeos atuais)
```

Rever a lista: `python tools/packs/verify_list.py packs/pt-PT/allowlist.txt` (ver `CONTRIBUTING-packs.md`).
