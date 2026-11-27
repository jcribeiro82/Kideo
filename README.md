# Kideo — vídeos para crianças, baseado no SmartTube

> **English summary.** Kideo (kids + video) is an unofficial, child-safe fork of [SmartTube](https://github.com/yuliskov/SmartTube)
> for Android tablets and TV boxes (Android 5.0+). Children only see videos from channels their parents approved,
> with a friendly original hero who talks, plays learning challenges, calls movement breaks and says goodbye when screen
> time is over. Made for a Portuguese child on a 2015 tablet (1 GB RAM, Android 5), it works offline with saved videos,
> needs no Google account or Google services, has no analytics, and keeps names on the device. The interface, quiz,
> hero phrases and channel lists come from **country packs** (built-in: Portugal; example: English UK), so anyone can
> make one for their language. Download the single **universal APK** from
> [Releases](https://github.com/jcribeiro82/Kideo/releases).

Versão do SmartTube pensada para crianças pequenas: **só canais aprovados pelos pais**, um **herói original** que fala
com a criança, desafios de aprender, pausas para mexer, tempo de ecrã e hora de dormir. Feita para equipamentos
modestos (Alcatel Pixi 3 (10): Android 5.0.1, 1 GB de RAM, sem Google Play Services).

> Kideo é um fork não oficial do SmartTube (yuliskov, MIT); não é afiliado ao YouTube/Google. Também não é afiliado,
> patrocinado nem aprovado pelo autor do SmartTube, nem pela Marvel/Disney ou qualquer outro titular de personagens.
> YouTube é uma marca da Google LLC. A versão do Kideo (ex.: 1.0.0) e a do SmartTube em que se baseia (ex.: 32.83)
> aparecem em *Definições → Kideo (pais) → Acerca*.

## Capturas de ecrã

| | | |
|---|---|---|
| ![Início](docs/screenshots/home.png)<br/>Início: uma linha por secção, ícones e voz | ![Pausa](docs/screenshots/pausa.png)<br/>Pausa para mexer | ![Desafio contar](docs/screenshots/desafio-contar.png)<br/>Desafio: contar |
| ![Desafio dedos](docs/screenshots/desafio-dedos.png)<br/>Desafio: dedos | ![Desafio dominó](docs/screenshots/desafio-domino.png)<br/>Desafio: dominó | ![Álbum](docs/screenshots/album.png)<br/>Álbum de autocolantes |
| ![Adeus](docs/screenshots/adeus.png)<br/>Fim do tempo / hora de dormir | ![Bloqueado](docs/screenshots/bloqueado.png)<br/>Vídeo fora da lista | ![Pais](docs/screenshots/pais.png)<br/>Definições dos pais (PIN) |
| ![Balões](docs/screenshots/baloes.png)<br/>Balões enquanto o vídeo carrega | | |

## Funcionalidades

- **Só canais aprovados**: a lista de canais (com secções) é dos pais. Modo estrito por omissão (pelo ID do canal);
  links, fila, autoplay e "próximo vídeo" passam pela mesma porta. Canais da lista nunca são bloqueados pelo filtro de língua.
- **Herói original** (menino com máscara-faixa azul, estrela amarela, fato azul e capa vermelha), desenhado em código e
  animado: cumprimenta pelo nome, comenta, festeja, boceja à hora de dormir. Nome do herói à escolha.
- **Voz**: frases inteiras com voz de criança (sem colagens). Com o nome da criança — feitas **no próprio tablet**
  (ver [Voz](#voz)).
- **Desafios antes de alguns vídeos**: contar, dedos, dominó, números, "onde há mais", letras, primeira letra, cores,
  formas, animais e sons, sombras, tamanhos. Dificuldade adaptativa.
- **Tempo de ecrã**: limite diário por tempo de reprodução, pausas para mexer com exercícios, hora de dormir com
  "vídeos calminhos" antes, despedida com o herói. Os pais podem dar mais tempo (PIN).
- **Navegar sem ler**: ícones por secção e o herói diz o nome da linha; favoritos com coração; álbum de autocolantes.
- **Vídeos guardados / sem internet**: os vídeos vistos ficam guardados (480p) e voltam a tocar sem rede; os favoritos
  ficam sempre guardados; opção de completar vídeos em segundo plano (Wi-Fi, a carregar, ecrã desligado).
- **Leve**: 480p AVC, buffer baixo, miniaturas em disco, sem pré-visualizações animadas.
- **Pacotes** de herói e de país (dados apenas): importar, escolher, créditos. Ver [Pacotes](#pacotes).
- **Exportar/importar configuração** (nomes, definições, lista de canais, favoritos, nível dos desafios, autocolantes e,
  opcionalmente, a voz) num zip; a importação junta e pede confirmação.
- **Atualizações**: verificação opcional (desligada por omissão) nas Releases do GitHub; só mostra a versão e o link,
  nunca instala nada.
- Guia detalhado de tudo isto: [README_KIDS.md](README_KIDS.md).

## Descarregar e instalar

1. Em [Releases](https://github.com/jcribeiro82/Kideo/releases) descarregar
   **`Kideo_<versão>_universal.apk`**. É um único APK que funciona em tablets e telemóveis ARM de
   32 e 64 bits (incluindo Android 5) e em x86 (emuladores, algumas boxes). Pode verificar com `SHA256SUMS.txt`.
2. Permitir "instalar apps desconhecidas" para o navegador/gestor de ficheiros e abrir o APK.
3. Instala-se ao lado do SmartTube normal (pacote `io.github.jcribeiro82.kideo`).
4. Quem tinha uma versão de teste anterior (pacote `org.smarttube.kids`): nessa versão, *Exportar configuração*;
   instalar o Kideo e *Importar* (`Download/smarttubekids_config.zip` também é lido); depois desinstalar a antiga.

## Primeira utilização

1. Escolher o **país e língua** (Portugal vem incluído; English (UK) é um exemplo). Pode mudar depois em *Pacotes*.
2. Escrever o **nome da criança**. Nas definições dos pais pode também mudar o nome do herói e o **"Como se diz"**
   (como a voz deve pronunciar os nomes); "Preparar a voz" faz as frases com o nome (precisa de internet).
3. Os pais entram com um **toque longo no logótipo** e criam o **PIN** no primeiro acesso.

## Para os pais

*Definições → Kideo (pais)*, com PIN: modo do filtro, canais (adicionar por ID/URL, importar/exportar a lista
`Download/kideo_canais.txt` no formato dos pacotes), línguas permitidas, nomes e voz, tempo de ecrã e hora de
dormir, desafios, diversão, vídeos guardados, modo bloqueado, **Pacotes**, **Exportar / importar configuração**
(`Download/kideo_config.zip`), **Atualizações**.

## Pacotes

- **Pacote de país** (`packs/<locale>/`): textos da interface, palavras dos desafios, frases do herói e respetivos clips,
  lista de canais com secções, marcadores de língua (ex.: pt-PT vs pt-BR), `hl`/`gl`, configuração da voz,
  **biblioteca de nomes** (frases com os ~200 nomes mais comuns, para não ser preciso gerar no tablet) e uma
  **fotografia do Início** (vídeos por secção, mostrada logo na primeira utilização).
- **Pacote de herói**: nome, cores, imagens (WebP/PNG), voz.
- Só dados (JSON, texto, imagens, áudio), validados na importação (tipos, tamanhos, caminhos). Os pacotes publicados vão
  como ficheiros nas Releases; importam-se a partir da pasta Download em *Pacotes → Importar*.
- Criar um pacote ou uma lista de canais para outro país: **[CONTRIBUTING-packs.md](CONTRIBUTING-packs.md)**
  (`find_channels.py`, `verify_list.py`, `build_pack.py`). Desenho: [docs/PACKS.md](docs/PACKS.md).

## Voz

As frases do herói são geradas com o serviço de voz online da Microsoft (o mesmo que o "Ler em voz alta" do Edge) e
transformadas numa **voz de criança** (efeito "Change gender" do Praat: formantes ×1,22, mediana 270 Hz, variação ×1,5,
duração ×0,88).

- **No tablet**: depois de escrever os nomes, a app faz só as ~30 frases com nomes (≈1 minuto num tablet antigo, com
  barra de progresso; sem internet usa as frases sem nome e tenta mais tarde). Usa a mesma voz e o mesmo efeito, este
  em Java (validado contra o Praat por `tools/voice/validate_child_effect.py`).
- **No computador** (pacotes completos, mais qualidade): `tools/voice/gen_voice.py`.

  ```sh
  pip install -r tools/voice/requirements.txt        # edge-tts, praat-parselmouth, soundfile, numpy
  python tools/voice/gen_voice.py --bundle           # frases genéricas para dentro da APK (assets, não versionadas)
  python tools/voice/gen_voice.py --name Rita --hero Herói --zip   # pacote pessoal -> tools/voice/out/voz.zip
  python tools/voice/gen_voice.py --preset coach=pt-PT-RaquelNeural,+0%,+0Hz,child ...   # predefinições de voz
  python tools/voice/validate_child_effect.py        # efeito Java vs Praat (F0, centroide, duração)
  ```
  Voz por omissão: `pt-PT-DuarteNeural`, +0%, +0Hz, efeito `child`. As frases estão em `tools/voice/phrases.txt`
  (`chave | genérica | com {nome}/{heroi}`). Os ficheiros gerados (`tools/voice/out/`, `assets/voice/`, `packs/*/voice`,
  `packs/*/names`, `dist/`) **não entram no git**.
- Efeitos sonoros: sintetizados em código; para os ouvir no computador: `sh tools/sfx_preview/run.sh`.

> **Aviso:** a voz usa um serviço **não oficial** da Microsoft (o endpoint do Edge "Ler em voz alta"), que pode mudar ou
> deixar de funcionar a qualquer momento; a utilização é da responsabilidade de quem usa. O texto enviado são só as
> frases com os nomes. Se o serviço falhar, a app continua a funcionar com as frases sem nome (ou em silêncio, com texto).

## Privacidade

- Sem contas, sem Google Play Services, sem Firebase/Crashlytics, sem estatísticas nem anúncios próprios.
- Os nomes da criança e do herói ficam **só no equipamento** (e no zip de configuração, se os pais o exportarem). Só
  saem para gerar a voz com nomes (serviço da Microsoft, acima).
- O registo de diagnóstico (`kids_perf.log`) fica no equipamento.
- A verificação de atualizações (desligada por omissão) contacta apenas `api.github.com`.

## Termos de utilização

Tal como o SmartTube, esta app acede ao YouTube sem a app oficial; isso pode não estar de acordo com os Termos de
Serviço do YouTube. A lista de canais é da responsabilidade dos pais: a app não aprova conteúdos sozinha. Use por sua
conta e risco.

## Compilar

Requisitos: JDK 17, Android SDK (`platforms;android-34`, `build-tools;30.0.3`). Ramo `kids` com submódulos:

```sh
git clone --recurse-submodules -b kids https://github.com/jcribeiro82/Kideo.git
.tools/build.sh :smarttubetv:assembleStkidsDebug      # Git Bash; ou gradlew com JAVA_HOME e local.properties
```

- **Release assinada**: criar a chave uma vez (`keytool -genkeypair -v -keystore kideo.jks -alias kideo
  -keyalg RSA -keysize 4096 -validity 10000`) e um `keystore.properties` na raiz (`storeFile`, `storePassword`,
  `keyAlias`, `keyPassword`; nunca vai para o git). Versão e nome do APK: `kideoVersion` e `kidsApkBaseName` em
  `gradle.properties`. Depois `tools/release/build_release.sh` → `dist/` com o APK
  universal `Kideo_<versão>_universal.apk`, os pacotes (pt-PT, nomes, en-GB) e
  `SHA256SUMS.txt` (`--abis` também copia os APK por arquitetura, para uso local). Notas: [CHANGELOG.md](CHANGELOG.md).
- Testes: `gradlew :common:testStfdroidDebugUnitTest --tests "*Kids*"` e `python -m unittest discover tools/packs/tests`.
- Capturas de ecrã (só builds de depuração): `adb shell am start -n io.github.jcribeiro82.kideo/com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity --es kids_demo <ecrã>`
  (ver `KidsDemo.java`).

### Checklist de instalação limpa (antes de cada release)

Desinstalar (`adb uninstall io.github.jcribeiro82.kideo`), instalar o APK novo e verificar, num tablet 1280x800 e num
telemóvel:

1. Arranque: ecrã inicial neutro (escudo + "Kideo"), escolha de país/língua (pré-selecionada pela língua do
   equipamento), nome da criança.
2. Barra de cima: **um** só botão do álbum (estrela) à esquerda, sem botão de conta nem de língua, sem pesquisa (a não
   ser que os pais a liguem); saudação centrada, sem tocar no relógio (o relógio esconde-se se não couber); logótipo
   com o escudo, "Kideo" legível e a bandeira + código do país por baixo.
3. Primeiro Início: linhas com vários vídeos logo à partida (fotografia do Início do pacote do país), títulos dos
   cartões a começar no início (sem texto a deslizar), depois atualizados pela rede.
4. Tocar num vídeo: o herói e os balões aparecem logo (nunca ecrã preto) até o vídeo começar.
5. Desafios (contar, dedos, dominó), pausa, álbum, adeus, vídeo bloqueado: tema neutro, herói grande, voz.
6. Pais: segurar o logótipo 3 s, PIN, menus fecham-se sozinhos (15 s; modo pais 60 s); *Pacotes* → "Herói das
   teias" muda fundo/escudo/carregamento para o tema das teias.
7. Ecrãs para o README: `adb shell am start -n io.github.jcribeiro82.kideo/com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity
   --es kids_demo <home|pausa|desafio-count|desafio-fingers|desafio-domino|album|adeus|bloqueado|pais>
   --es kids_demo_name José --es kids_demo_hero Herói` (builds de depuração).

## Contribuir

Listas de canais e pacotes de país: [CONTRIBUTING-packs.md](CONTRIBUTING-packs.md) e o formulário
"Novo pacote / nova lista" nos Issues. Código: pull requests pequenos no ramo `kids`.

## Créditos e licenças

- **SmartTube** © 2020-presente yuliskov e contribuidores, licença MIT ([LICENSE](LICENSE)); README original em
  [README_SMARTTUBE.md](README_SMARTTUBE.md). O Kideo é um trabalho derivado sob a mesma licença MIT (fork não oficial; não é afiliado ao YouTube/Google).
- Submódulos (`MediaServiceCore`, `SharedModules`) e bibliotecas (ExoPlayer, OkHttp, etc.) com as respetivas licenças.
- Tipos de letra: Fredoka (SIL OFL 1.1), Luckiest Guy (Apache 2.0) — `tools/fonts/`.
- Voz: Microsoft Edge TTS (via o protocolo do [edge-tts](https://github.com/rany2/edge-tts)); efeito inspirado no
  "Change gender" do [Praat](https://www.fon.hum.uva.nl/praat/) (usado no gerador via
  [Parselmouth](https://github.com/YannickJadoul/Parselmouth)).
- Herói, ícones e ilustrações: originais deste projeto; a palavra "Kideo" do logótipo usa a Fredoka (OFL).
