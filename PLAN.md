# SmartTubeKids — Plano técnico

Fork do SmartTube (https://github.com/yuliskov/SmartTube) para uma criança portuguesa, com filtro de idioma (pt-PT e outros idiomas à escolha) e um modo infantil.
Equipamento alvo: Alcatel Pixi 3 (10), Android 5.0.1 (API 21), armeabi-v7a, 1 GB de RAM, sem Google Play Services.

---

## 1. Estado do repositório

- Clonado em `C:\Users\JoseRibeiro\SmartTubeKids` com `git clone --recurse-submodules`. **Todos os submódulos foram clonados sem erros:**
  - `MediaServiceCore` @ `09a1e13d` (com o submódulo aninhado `MediaServiceCore/SharedModules` @ `3ba376dd`)
  - `SharedModules` @ `3ba376dd`
  - `exoplayer-amzn-2.10.6` está no repositório principal (não é submódulo).
- HEAD = `b6a1c822` (24-11-2026), `git describe` = `32.83-3-gb6a1c8221`. O `master` já está **à frente da 32.80s** (versionName `32.83`, versionCode 2473). As tags `32.80`, `32.80s` e `32.83` existem. Se for preciso partir exatamente da versão testada no tablet: `git checkout 32.80s && git submodule update --recursive`. Recomendo, ainda assim, partir do `master`: o YouTube muda a API com frequência e as correções mais recentes interessam.
- Ficheiros locais que não vão para o git: `local.properties` (já está no `.gitignore`) e `.tools/` (acrescentado a `.git/info/exclude`).

---

## 2. Mapa do código

Abreviaturas usadas nos caminhos:
- `APP` = `common/src/main/java/com/liskovsoft/smartyoutubetv2/common/app`
- `COMMON` = `common/src/main/java/com/liskovsoft/smartyoutubetv2/common`
- `YT` = `MediaServiceCore/youtubeapi/src/main/java/com/liskovsoft/youtubeapi`
- `IF` = `MediaServiceCore/mediaserviceinterfaces/src/main/java/com/liskovsoft/mediaserviceinterfaces`

### 2a. Onde se constroem as listas de vídeos

**Ponto central de passagem (o mais importante):** todas as listas convertem `MediaGroup` (camada da API) em `VideoGroup` (camada da UI) através de:
- `APP/models/data/VideoGroup.java`
  - `from(MediaGroup, BrowseSection, int)`: linhas ~95–126, com o ciclo `Video.from(item)` → `videoGroup.add(video)` nas linhas 120–123
  - `from(VideoGroup, MediaGroup)` (continuações/paginação): linhas 128–149
  - `add(int idx, Video video)`: **linha 456–457**. Aqui o código já recusa vídeos com `isChannelBlocked(video) || isWatchedSuggestion(video)`.
  - `isChannelBlocked()`: linha 479. Usa `BlockedChannelData`, a lista negra de canais que já existe.
  - Este é o sítio natural para encaixar `KidsContentFilter.isAllowed(video)`, porque cobre Home, Subscrições, Pesquisa, Canal, Sugestões, Histórico e Playlists de uma só vez.
- Adaptador da UI: `smarttubetv/src/main/java/com/liskovsoft/smartyoutubetv2/tv/adapter/VideoGroupObjectAdapter.java` (`add(VideoGroup)` linha 75, `add(List<Video>)` linha 89).

| Ecrã | Ficheiro | Linhas |
|---|---|---|
| Secções da Home/Browse (Home, Shorts, Trending, **Kids Home**, Música, Gaming, Notícias, Subscrições, Histórico, Canais, Playlists) | `APP/presenters/BrowsePresenter.java` | mapeamento das secções 189–211; `mRowMapping`/`mGridMapping` 216–229; `updateVideoRows` 709–765 (`VideoGroup.from` na 747); `updateVideoGrid` 767–830 (802); continuação 846–861 |
| Fontes da API para a Home e o resto | `YT/service/YouTubeContentService.java` | `getKidsHomeObserve` 299; `getRssFeed` 113 |
| Kids Home do YouTube (`FEkids_home`) | `YT/browse/v2/BrowseService2.kt` 56–70; `YT/browse/v2/BrowseApiHelper.kt` 31–32, 109–114 | |
| Pesquisa | `APP/presenters/SearchPresenter.java` | `onSearch` 158; `loadSearchResult` 171–200 (`VideoGroup.from` 187); continuação 227; `startSearch` 268 |
| Canal | `APP/presenters/ChannelPresenter.java` | `openChannel` 144/149; `updateRows` 191; `getChannelObserve` 209; `VideoGroup.from` 229/263; pesquisa no canal 392–399 |
| Sugestões/relacionados (no player) | `APP/models/playback/controllers/SuggestionsController.java` | `appendSuggestions` 375–430 (o modo infantil limita as linhas na 404; `VideoGroup.from` 421); fila remota 450–455 |
| **Próximo vídeo / autoplay** | `SuggestionsController.getNext()` 287–309 (fila → playlist RD → secção seguinte → `nextMediaItem`); `APP/models/playback/controllers/VideoLoaderController.java` `loadNext` 153, `onNextClicked` 130–138 (o modo infantil já termina em vez de avançar), `waitMetadataSync`, `openVideoInt` 363; `APP/models/data/Video.java` ~855–880 (próximo vídeo na fila remota, já filtra canais bloqueados) | |
| Início de reprodução (porta final) | `VideoLoaderController.loadVideo` 204; `loadFormatInfo` 248–267 (`allowRestrictedVideos(!childMode)` na 259); `processFormatInfo` 269+ (é aqui que chegam os metadados completos do player) | |
| Entrada por intents/links | `APP/presenters/SplashPresenter.java` | pesquisa 212–219, canal 231–238, playlist 246–251, vídeo 260–274, `checkMasterPassword` 341 |
| Comando remoto ("ver na TV" a partir do telemóvel) | `APP/models/playback/controllers/RemoteController.java` 530 (`openVideo`) | |
| `PlaybackPresenter.openVideo(Video)` | `APP/presenters/PlaybackPresenter.java` 112 | |

### 2b. Metadados de cada vídeo

`IF/data/MediaItem.java` expõe: `getType`, `getVideoId`, `getTitle`, `getSecondTitle` (autor • visualizações • data), `getAuthor`, `getChannelId`, `getBadgeText`, `getDurationMs`, `isLive`, `isUpcoming`, `isShorts`, `isMovie`, `getPlaylistId`, `getParams`, `getCardImageUrl`, `getContentType`, `getProductionDate`, `getPublishedDate`, `getSearchQuery`, entre outros.
**Não há campo de idioma, país nem descrição** nos itens das listas.

- Mapeamento para a UI: `APP/models/data/Video.java` `from(MediaItem)` linhas 130–166 (campos 42–107: `title`, `secondTitle`, `description`, `channelId`, `author`, `badge`, `isShorts`, `isLive`…).
- Implementação: `YT/common/models/impl/mediaitem/MediaItemImpl.kt` (`WrapperMediaItem` 11+). Os renderers vêm de `YT/common/models/gen/CommonItems.kt` `ItemWrapper` 218+ (`tileRenderer` do cliente TV, `videoRenderer`, `compactVideoRenderer`, `reelItemRenderer`, …). O cliente TV (`TVHTML5`) devolve `tileRenderer`, que **não traz excerto de descrição**.
- Metadados da página "watch" (`IF/data/MediaItemMetadata.java`): `getDescription`, `getChannelId`, `getAuthor`, `getSuggestions`, `getNextVideo`… Implementação em `YT/next/v2/impl/MediaItemMetadataImpl.kt` (`getDescription` 212). `Video.sync(MediaItemMetadata)` está na linha 744.
- Formato/Player (`IF/data/MediaItemFormatInfo.java`): `getTitle`, `getAuthor`, `getDescription`, `getChannelId`, `getSubtitles()` → `MediaSubtitle.getLanguageCode()`/`getVssId()`/`getType()`; `getAdaptiveFormats()` → `MediaFormat.getLanguage()`/`getAudioTrackId()`. `Video.sync(MediaItemFormatInfo)` está na linha 784.

### 2c. Dados de idioma que as respostas InnerTube expõem (o que o SmartTube interpreta)

| Sinal | Onde | Notas |
|---|---|---|
| `captions.playerCaptionsTracklistRenderer.captionTracks[].languageCode`, `vssId`, `kind` (`asr` = legendas automáticas) | `YT/innertube/models/PlayerResult.kt` 10, 50–56, `CaptionTrack` 160–167; `YT/videoinfo/models/VideoInfo.java` 40, 414–436; `YT/innertube/impl/MediaSubtitleImpl.kt` 14/25 | A faixa `asr` indica o **idioma falado** detetado pelo YouTube, mas só como `pt`, **sem região**. Distingue português de inglês/espanhol, não distingue PT de BR. |
| `streamingData.adaptiveFormats[].audioTrack.{id, displayName, audioIsDefault, isAutoDubbed}` | `PlayerResult.kt` 125 e `AudioTrack` 153–158; `YT/videoinfo/models/formats/VideoFormat.java` 53–57; `MediaFormatImpl.kt` 93; `googlecommon/common/helpers/YouTubeHelper.java` `getSabrLanguage` 314–339 | Só existe em vídeos com várias faixas de áudio. O id é do tipo `pt-BR.4` (o `.4` marca a faixa original), o que permite distinguir a região, **mas é raro** em conteúdo infantil português. Tem de se ignorar `isAutoDubbed`. |
| `videoDetails` (`title`, `channelId`, `shortDescription`, `author`) | `PlayerResult.kt` 174–188 | Texto para heurísticas. A descrição completa só existe ao nível do player/watch. |
| `microformat.playerMicroformatRenderer` | `PlayerResult.kt` 66–77; `VideoInfo.java` 84/87 | Hoje só se lê `uploadDate`/`liveBroadcastDetails`. Os campos `isFamilySafe`, `availableCountries` e `category` podem existir (sobretudo no cliente WEB), mas **não são interpretados**. Teriam de ser acrescentados, e o cliente TV pode nem os enviar. |
| `defaultAudioLanguage` | — | **Não existe** nas respostas InnerTube que o SmartTube usa. Só a YouTube Data API v3 (`snippet.defaultAudioLanguage`) o tem, e essa API exige chave e quota. É opcional e fica fora do plano base. |
| País do canal | — | **O SmartTube não o interpreta.** Está no painel "Acerca" do canal (`aboutChannelViewModel.country`, um pedido de browse/continuação à parte). É declarado pelo próprio dono do canal e vem muitas vezes vazio. |
| Parâmetros `hl`/`gl` | `googlecommon/common/locale/LocaleManager.java` `initLang` 61–73 (`locale.toLanguageTag()` / `getCountry()`), `getLocale` 81+ (usa `LocaleUpdater.getSavedLocale`, ou seja, a língua escolhida nas definições da app); `YT/common/helpers/PostDataHelper.java` 59–66 (injeta `hl`/`gl` no contexto de todos os POST InnerTube); `YT/common/helpers/QueryBuilder.kt` 37–38; pesquisa: `YT/search/v2/SearchService2.kt` 69–73 e `search/v1/SearchService.java` 69–72 (**só o `gl` é enviado, o `hl` está comentado**); `SearchApi2.java` 15 (tags de pesquisa com `hl=en&gl=us` fixos) | Forçar `pt-PT`/`PT` é trivial (ver 3.v). |

### 2d. Funcionalidades que já existem e podem ser reaproveitadas

- **Modo infantil ("Child mode")**:
  - `COMMON/prefs/GeneralData.java` 385–390 (`isChildModeEnabled`), persistido no índice 34.
  - Ativação: `APP/presenters/settings/GeneralSettingsPresenter.java` 597–609 e `enableChildMode` 739–777. Esconde todos os botões do topo exceto contas (o que **esconde a lupa de pesquisa**: `MainUIData.TOP_BUTTON_SEARCH` 73, `NavigateTitleView.java` 229), desativa secções exceto Histórico/Playlists/Subscrições/Canais, põe o modo de reprodução em `PLAYBACK_MODE_LIST` e desliga pesquisas populares.
  - No player: o modo infantil reduz as sugestões (`SuggestionsController` 404), faz com que "Seguinte" termine em vez de avançar (`VideoLoaderController` 130–138) e desliga a autenticação no pedido do player (`allowRestrictedVideos(false)`, linha 259; ver `YT/videoinfo/V2/VideoInfoService.java` 31/51/82). **Atenção:** isto **não** é o "Modo restrito" do YouTube.
- **Palavras-passe**: `GeneralData` `getSettingsPassword` 365 e `getMasterPassword` 375; diálogos em `GeneralSettingsPresenter` 781–825. A master password é pedida no arranque (`SplashPresenter.checkMasterPassword` 341).
- **Lista negra de canais**: `COMMON/prefs/BlockedChannelData.java` (231 linhas, com `addChannel`/`removeChannel`/`containsChannel`, perfis e persistência). Menu de contexto em `APP/presenters/dialogs/menu/VideoMenuPresenter.java` 460–485; secção `TYPE_BLOCKED_CHANNELS` em `BrowsePresenter` 204–205. **É o molde para a `AllowedChannelData`.**
- **Grupos de canais locais (subscrições sem conta)**: `IF/ChannelGroupService.java` (importa de NewPipe/GrayJay/ficheiro) e `YT/channelgroups/ChannelGroupServiceImpl.kt`. Feed por RSS: `YT/rss/RssService.kt` (`getFeed(channelIds)` 25) e `YouTubeContentService.getRssFeed` 113. Isto permite montar uma "Home" **só com canais aprovados, sem conta Google**.

---

## 3. Desenho do filtro

### Arquitetura

Novo pacote `COMMON/kids/`:
- `KidsData` (preferências): modo (Desligado/Estrito/Equilibrado), idiomas permitidos (`pt-PT`, `pt-BR`, `en`, `es`, `fr`…), ação para "desconhecido" (bloquear/permitir), forçar `hl`/`gl`, pesquisa (escondida/filtrada), PIN.
- `AllowedChannelData`: copiado de `BlockedChannelData` (id + nome do canal, perfis, persistência), mais uma lista negra opcional de canais BR conhecidos.
- `ChannelInfoCache`: cache persistente `channelId → {country, detectedVariant, score, timestamp}`.
- `KidsContentFilter.evaluate(Video [, FormatInfo]) → ALLOW | BLOCK | UNKNOWN`, com motivo para depuração.

Pontos de encaixe:
1. **Listas**: em `VideoGroup.add(int, Video)` (linha 457), acrescentar `|| !KidsContentFilter.allowInList(video)`. Cobre Home, Subscrições, Pesquisa, Canal, Sugestões e continuações. Exceções: capítulos e itens de continuação; os itens de canal/playlist são avaliados pelo `channelId`.
2. **Porta de reprodução (obrigatória)**: em `VideoLoaderController.processFormatInfo` (269), antes de preparar o player, chamar `KidsContentFilter.allowPlayback(video, formatInfo)`. Se o vídeo não passar, mostrar a mensagem "Vídeo não permitido", não reproduzir e voltar atrás. Aqui já há `channelId`, título, descrição, legendas e faixas de áudio. **Cobre links, intents, o comando remoto, o autoplay, a fila e o `CrashRestorer`** sem ter de tratar cada origem à parte.
3. **Próximo vídeo**: em `SuggestionsController.getNext()` (287–309), saltar candidatos rejeitados em `allowInList` (o resto já é apanhado pela porta 2). No modo infantil, manter `PLAYBACK_MODE_LIST` (só a playlist/fila atual) ou "parar no fim".
4. **Canal**: em `ChannelPresenter.openChannel` (144/149) e na entrada por intent (`SplashPresenter` 231), recusar canais que não estejam na lista de permitidos quando o modo é Estrito.
5. **Intents/links**: em `SplashPresenter` 212–274, com o modo infantil ativo, ignorar intents de pesquisa e de canal não permitido. Os vídeos passam pela porta 2.
6. **Comando remoto**: com o modo infantil ativo, desligar o emparelhamento/receção (`RemoteControlData`, `RemoteControlService`).

### Os cinco sinais e a sua fiabilidade

| # | Sinal | Fiabilidade | Custo | Uso proposto |
|---|---|---|---|---|
| i | **Lista de canais permitidos** (`channelId`) | **Fiável (determinístico)** | Nenhum | Base do modo **Estrito**: só passa o que está na lista. É a única garantia real de pt-PT e de conteúdo adequado. |
| ii | **País do canal == PT** | **Best-effort.** É autodeclarado, vem muitas vezes vazio e há canais BR registados em PT e vice-versa. Não diz nada sobre se o conteúdo é adequado. | Um pedido extra por canal desconhecido (página "Acerca") | Só no modo Equilibrado, em segundo plano, com cache de 30 dias. Nunca é pedido item a item durante o scroll; corre em lote e com limite de pedidos (1 GB de RAM). |
| iii | **Idioma do áudio/legendas** (`audioTrack.id`, `captionTracks[kind=asr].languageCode`) | **Média para o idioma** (pt vs en vs es). **Fraca para PT vs BR**: o ASR diz só `pt`, e o `audioTrack` com região é raro. | Exige a resposta do player, por isso só está disponível na porta 2 | Na porta de reprodução: se o ASR indicar um idioma fora dos permitidos, bloquear. Se `audioTrack.id` começar por `pt-BR` e `pt-BR` não for permitido, bloquear. Ignorar faixas `isAutoDubbed`. |
| iv | **Heurística de texto PT vs BR** (título + nome do canal; descrição na porta 2) | **Best-effort.** Os títulos são curtos e muitos não têm marcadores, o que dá "desconhecido". Há falsos positivos possíveis. | Barato e local | Pontuação: marcadores PT +, marcadores BR −. Se `|score| < limiar`, o resultado é UNKNOWN. O resultado por canal vai para a cache (média dos últimos N títulos). |
| v | **Forçar `hl=pt-PT`, `gl=PT`** | **Fiável de aplicar**, **best-effort no efeito**: muda a regionalização da Home, do Trending e da pesquisa, mas não filtra nada. | Nenhum | Ligado por omissão no modo infantil. |

**Marcadores para a heurística iv** (minúsculas; normalizar acentos à parte para a ortografia):
- Vocabulário pt-PT (+): `autocarro, comboio, ecrã, telemóvel, equipa, pequeno-almoço, gelado, casa de banho, miúdos, miúda, giro, fixe, rapariga, sumo, frigorífico, rebuçado, pastilha, desenhos animados, apelido, propina, carrinha`.
- Construções pt-PT (+): `a + infinitivo` depois de `estar/andar/ficar` (`estou a brincar`, `está a fazer`), `tu` com a 2.ª pessoa (`tu tens`, `vais`), `vocês`/`você` raro.
- Ortografia pt-PT (+): `facto, receção (BR: recepção), registo, contacto (BR: contato), António, bebé, génio, económico, cómico, ténis, polícia, Fátima` (agudos `é/ó` onde o BR usa `ê/ô`).
- Vocabulário pt-BR (−): `ônibus, trem, tela, celular, time (=equipa), café da manhã, sorvete, banheiro, legal (=fixe), galera, moleque, garota, suco, geladeira, bala, chiclete, desenho (=desenhos animados), sobrenome`.
- Construções pt-BR (−): gerúndio `estou brincando, está fazendo, vamos aprendendo`, `você`, `a gente` (peso baixo, também se usa em PT), `pra`, `né`, `tá`, `cê`.
- Ortografia pt-BR (−): `fato` (=facto), `registro, Antônio, bebê, gênio, econômico, cômico, tênis`.
- Lista negra opcional de canais BR infantis muito vistos (Galinha Pintadinha, Mundo Bita, Luccas Neto…), mantida por `channelId`.
- Idioma em geral (pt/en/es/fr): um detetor leve por palavras funcionais (`de, que, não, o, a, os` / `the, and, is` / `el, los, y, es`) chega. **Não usar ML Kit**: aumenta o tamanho e a memória, e um 1 GB é pouco.

### Modos

- **Estrito (recomendado para a criança)**: passa só a lista de permitidos. A Home passa a ser um feed RSS/uploads dos canais permitidos (reaproveitando `getRssFeed` e os grupos de canais). As sugestões e o autoplay ficam limitados aos canais permitidos. A pesquisa está escondida, ou filtrada de modo a só mostrar resultados de canais permitidos.
- **Equilibrado**: lista de permitidos + canais com `ChannelInfoCache` aprovado (país PT, ou heurística ≥ limiar, e idioma permitido). O "desconhecido" é **bloqueado** por omissão.
- **Desligado**: comportamento normal do SmartTube.

### Modo infantil (a estender o "Child mode" que já existe)

- Ativar o modo infantil liga o filtro (modo Estrito), força `hl/gl`, esconde a secção Shorts, Trending, Música, Gaming e Notícias, desliga o comando remoto e os botões "abrir canal", "playlists" e "fila" quando não forem necessários.
- **Pesquisa** com duas opções: (a) esconder (é o que o modo infantil já faz hoje); (b) filtrar os resultados pelo mesmo `KidsContentFilter`, via `VideoGroup.add`, e desligar as sugestões de pesquisa/autocomplete (`MediaServiceSearchTagProvider`, `SearchData.setPopularSearchesDisabled`) e a pesquisa por voz. Se todos os resultados forem filtrados, mostrar "Sem resultados permitidos".
- Vídeos não permitidos abertos por **link/intent/remoto/autoplay**: bloqueados na porta 2.
- **Conta**: recomendo usar sem conta Google (anónimo) e com "subscrições" locais (grupos de canais). Uma conta de adulto traria histórico e recomendações de adulto.

### Ecrã de definições "SmartTubeKids" (para os pais)

- Novo `KidsSettingsPresenter` em `APP/presenters/settings/`, registado ao lado de `GeneralSettingsPresenter`.
- Protegido por PIN, reaproveitando `showPasswordDialog` e `getSettingsPassword` (`GeneralSettingsPresenter` 781–800). Sugiro um PIN próprio do Kids e, se ninguém o definir, usar a master password.
- Opções:
  - Modo do filtro
  - Idiomas permitidos (multi-seleção; `pt-PT` por omissão)
  - Ação para desconhecido
  - Forçar `hl/gl`
  - Pesquisa (esconder/filtrar)
  - **Lista de canais permitidos**: listar e remover; adicionar a partir do menu de contexto de um vídeo/canal ("Permitir este canal", seguindo `VideoMenuPresenter` 460–485 que já existe para bloquear); importar/exportar uma lista de `channelId` em texto ou a partir de um grupo de canais
  - Limpar a cache de canais
- O próprio menu de contexto "Permitir canal" também tem de pedir o PIN.

### Outras alterações necessárias no fork

- `applicationId`: por exemplo `org.smarttubekids` (em `smarttubetv/build.gradle`, flavor `ststable`), para poder coexistir com o SmartTube. Ajustar também as authorities que dependem do id (comentário na linha 52 do `build.gradle`).
- **Desligar o verificador de atualizações** (`appupdatechecker2`); caso contrário, a app oferece-se para "atualizar" para o SmartTube normal.
- Remover `smarttubetv/google-services.json`/Crashlytics do flavor usado (ou usar `stfdroid`) para não enviar dados.
- Nome e ícone da app.

### Resumo da fiabilidade

- **Fiável**: a lista de permitidos (i); a porta de reprodução que bloqueia links, autoplay e remoto; esconder a pesquisa; forçar `hl/gl` como parâmetro (v); o PIN.
- **Best-effort**: o país do canal (ii); o idioma pelo ASR/audioTrack (iii), que é bom para o idioma e fraco para PT/BR; a heurística PT/BR (iv); o efeito do `hl/gl` no conteúdo (v); a filtragem de resultados de pesquisa fora da lista de permitidos.
- **Conclusão:** para uma criança, o modo Estrito (lista de permitidos) deve ser o padrão. Os sinais ii–iv servem para **sugerir** canais aos pais (por exemplo, um ecrã "canais candidatos pt-PT") e não para aprovar sozinhos.

---

## 4. Requisitos de compilação

Lidos do repositório:

| Item | Valor | Origem |
|---|---|---|
| Gradle (wrapper) | **7.5** | `gradle/wrapper/gradle-wrapper.properties` |
| Android Gradle Plugin | **7.4.2** | `build.gradle` (raiz) |
| Kotlin | 1.8.10 | `SharedModules/constants.gradle` |
| JDK | **17** (o AGP 7.4 exige ≥ 11; o Gradle 7.5 suporta até ao 18). **O Java 8 do PATH não serve.** | |
| compileSdk | **34** (`android.suppressUnsupportedCompileSdk=34` em `gradle.properties`) | `SharedModules/constants.gradle` |
| buildToolsVersion | **30.0.3** | idem |
| minSdk | **17** em `ststable`/`stbeta` (valor global); **21** em `stfdroid`. Em qualquer dos casos é ≤ 21, por isso a API 21 do tablet é suportada. **Não subir acima de 21 no fork.** | idem e `smarttubetv/build.gradle` |
| targetSdk | 27 global; o flavor define `targetSdkVersion = compileSdk (34)` | |
| NDK | `ndkVersion "21.0.6113669"` declarado, só para retirar símbolos de depuração dos `.so` pré-compilados (`libj2v8.so`). **Não é preciso instalar**: sem NDK, o AGP só avisa que não pôde fazer o strip. Os módulos ExoPlayer com JNI (ffmpeg/flac/opus/vp9) não são dependências da app. | |
| Flavor "stable" | `ststable` (`applicationId org.smarttube.stable`). Os splits ABI geram um APK `armeabi-v7a` à parte. | `smarttubetv/build.gradle` |
| Tarefa | `:smarttubetv:assembleStstableDebug` → `smarttubetv/build/outputs/apk/ststable/debug/SmartTube_stable_<versão>_armeabi-v7a.apk` | |

**O que tem de ser instalado** (fontes oficiais):
- **JDK 17**: Eclipse Temurin (https://adoptium.net/temurin/releases/?version=17, zip para Windows x64) ou Microsoft Build of OpenJDK 17 (https://learn.microsoft.com/java/openjdk/download). O utilizador já instalou `C:\Program Files\Microsoft\jdk-17.0.21.102-hotspot`, e o script de build usa esse JDK quando o encontra.
- **Android SDK command-line tools**: https://developer.android.com/studio#command-line-tools-only (ficheiro usado: https://dl.google.com/android/repository/commandlinetools-win-13114758_latest.zip).
- Pacotes do SDK: `platforms;android-34` e `build-tools;30.0.3`. Não é preciso `platform-tools`, NDK nem emulador.

**Instalação portátil feita aqui (sem admin, nada instalado no sistema):**
- `.tools\jdk\jdk-17.0.21.1+2`: Temurin 17 portátil (fica como alternativa).
- `.tools\android-sdk\cmdline-tools\latest`, `platforms\android-34`, `build-tools\30.0.3` (licenças aceites).
- `.tools\gradle-home`: `GRADLE_USER_HOME` local (cache do Gradle e das dependências).
- `local.properties`: `sdk.dir=C\:/Users/JoseRibeiro/SmartTubeKids/.tools/android-sdk`. Atenção: com barras invertidas simples, o Gradle falha com "A sintaxe do nome do ficheiro … é incorreta".
- Script: `.tools\build.sh` (Git Bash). Uso: `C:/Users/JoseRibeiro/SmartTubeKids/.tools/build.sh` (por omissão corre `:smarttubetv:assembleStstableDebug`) ou `.tools/build.sh <tarefa>`.

## 5. Resultado da compilação

**A compilação funcionou** com o código original, sem alterações (24-11-2026): `BUILD SUCCESSFUL in 5m 19s`, 479 tarefas, com JDK 17 + SDK 34 + build-tools 30.0.3 portáteis. O log completo está em `.tools\build3.log`.

APKs gerados em `smarttubetv\build\outputs\apk\ststable\debug\`:
- **`SmartTube_stable_32.83_armeabi-v7a.apk`** (31,6 MB). `aapt dump badging` indica: `package org.smarttube.stable`, versionCode 2473, `sdkVersion:'17'` (ou seja, instala na API 21) e `native-code: 'armeabi-v7a'`. Inclui `libj2v8`, `libcronet.105`, `libconscrypt_jni` e `libglide-webp` em versão armeabi-v7a.
- Também `arm64-v8a`, `x86` e `universal`.

Notas:
- Aviso esperado, sem consequências: "Unable to strip … packaging them as they are", porque o NDK não está instalado.
- A primeira tentativa falhou só por causa do escape de `sdk.dir` no `local.properties`; já está corrigido.
- O APK de debug está assinado com a chave de debug local e usa o **mesmo `applicationId` do SmartTube stable** (`org.smarttube.stable`). Se o SmartTube oficial estiver instalado no tablet, a instalação falha por assinatura diferente. Por isso, o primeiro passo do fork é mudar o `applicationId`.
- O APK não foi instalado nem testado no tablet, como pedido (sem adb).

## 6. Próximos passos sugeridos

1. Criar o ramo `kids` e mudar `applicationId`, nome e ícone; desligar o verificador de atualizações e o Crashlytics.
2. Implementar `KidsData`, `AllowedChannelData` e `KidsContentFilter` (só o modo Estrito), com os encaixes em `VideoGroup.add` e em `VideoLoaderController.processFormatInfo`.
3. Fazer o ecrã de definições com PIN e a ação "Permitir canal" no menu de contexto.
4. Criar a Home Kids a partir do RSS/uploads dos canais permitidos e forçar `hl/gl`.
5. Depois: o modo Equilibrado (cache de país, heurística PT/BR, ASR/audioTrack).
