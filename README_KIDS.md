# SmartTube Kids PT-PT

Versão do [SmartTube](https://github.com/yuliskov/SmartTube) pensada para uma criança portuguesa. Os vídeos vêm só de canais aprovados pelos pais, e existe um filtro de idioma (pt-PT por omissão).
Foi pensada para equipamentos modestos, como o Alcatel Pixi 3 (10): Android 5.0.1, armeabi-v7a, 1 GB de RAM e sem Google Play Services.

> Fork não oficial do SmartTube. **Não é afiliado, patrocinado nem aprovado pelo YouTube nem pela Google**, nem pelo autor
> do SmartTube. Todo o código está no ramo `kids`. As alterações são pequenas e marcadas com `SmartTubeKids`, para ser
> fácil acompanhar o upstream. YouTube é uma marca da Google LLC.

## Funcionalidades

- **Identidade própria**:
  - Flavor `stkids`, com o pacote `org.smarttube.kids` e o nome "SmartTube Kids". Pode ser instalada ao lado do SmartTube normal.
  - Sem Firebase/Crashlytics e sem Google Play Services.
  - O atualizador automático está desligado; de outro modo ofereceria a "atualização" para o SmartTube normal.
- **Lista de canais permitidos**:
  - Vem com uma semente de canais pt-PT verificados: `allowlist/pt-PT.txt`, só as linhas ativas.
  - Os pais podem adicionar canais por ID/URL, pelo menu do vídeo ("Permitir este canal (pais)", com PIN), ou importar/exportar um ficheiro de texto.
- **Filtro** com três modos:
  - **Estrito** (por omissão): só aparecem e só tocam vídeos dos canais permitidos. É **fiável**, porque a comparação é feita pelo ID do canal.
  - **Equilibrado**: os canais permitidos mais as **sugestões** para os pais. Os canais vistos são pontuados por heurísticas pt-PT/pt-BR e pelo idioma das legendas automáticas e da faixa de áudio. Estas heurísticas nunca aprovam um canal sozinhas. Opcionalmente (está desligado por omissão), podem mostrar-se vídeos de outros canais se o idioma parecer permitido; isto é *aproximado*.
  - **Desligado**.
- **Links para vídeos** (por exemplo `youtube.com/watch?v=…`): tocam se o canal for permitido; senão aparece o herói
  a encolher os ombros com o botão de voltar. Se nada acontecer em 15 s, aparece também esse ecrã (nunca são
  ignorados em silêncio). Cada link que chega fica em `kids_perf.log` (`intent: …`, `link: …`).
- **Onde atua o filtro**:
  - Em todas as listas: Início, Subscrições, Pesquisa, Canal, Sugestões e Histórico.
  - Numa **porta final antes de reproduzir**, que apanha links, intents, a fila e o autoplay.
  - No "próximo vídeo" e na abertura de canais.
- **Modo infantil ligado por omissão**, que estende o "Modo criança" do SmartTube:
  - Pesquisa escondida. Opcionalmente pode ficar visível, com os resultados filtrados.
  - Menus reduzidos, sem sugestões no fim do vídeo e reprodução só da lista atual.
  - Comando remoto e "ver na TV" desligados.
  - **Início = vídeos recentes dos canais permitidos** (feed RSS, sem conta Google).
- **Língua**: `hl=pt-PT`, `gl=PT` forçados (pode desligar-se). A interface também fica em pt-PT.
- **Definições dos pais** em *Definições → SmartTube Kids (pais)*, protegidas por PIN. Se ainda não houver PIN, o primeiro acesso pede para o criar. O PIN é a palavra-passe das definições do SmartTube, por isso passa a proteger todas as definições.
- **Predefinições para equipamentos fracos**:
  - Qualidade máxima 480p em AVC/H.264 (descodificação por hardware).
  - Buffer baixo.
  - Sem pré-visualizações animadas, sem reprodução em segundo plano, sem SponsorBlock e sem mensagens de ligação/casting.
- **Modo bloqueado (opcional, desligado por omissão)**: ver a secção própria mais abaixo.
- **Aspeto infantil**:
  - Tema próprio em vermelho e azul, com teias de aranha discretas no fundo.
  - Ícone, banner e logótipo com um super-herói menino **original** e as palavras **KIDS / PT-PT**.
  - Cartões maiores, só com miniatura e título.
  - Início com **uma linha por canal permitido**.
  - Sem botão de conta nem secção de Definições visível. Os pais entram com um **toque longo no logótipo/título** e o PIN.
- **Destaques**: no topo do Início aparece uma linha "Destaques" com os vídeos dos canais permitidos cujo título contém palavras escolhidas pelos pais (nenhuma por omissão: a linha só aparece depois de os pais escreverem palavras), dos mais recentes para os mais antigos. A linha liga-se/desliga-se e as palavras-chave editam-se nas definições dos pais.
- **Cache**:
  - As miniaturas ficam guardadas em disco (até 150 MB), também no Android 5. No SmartTube normal, no Android 5 não há cache em disco e o limite é de 10 MB.
  - As listas do Início (RSS de cada canal) ficam em memória durante 45 minutos.
- **Diagnóstico**: cada decisão do filtro na reprodução fica registada no logcat com a etiqueta `KidsFilter` (`adb logcat -s KidsFilter`).
- **Lista inicial de canais**: os canais ativos de `allowlist/pt-PT.txt` vêm incluídos na app. Em cada atualização, só são acrescentados os canais novos da lista; um canal que os pais tenham retirado nunca volta a ser adicionado.

### Tema e ilustrações

Todas as ilustrações (ícone adaptativo e clássico, banner, logótipo e fundo com teias) são **originais**, desenhadas como VectorDrawable. São geradas por `tools/kids_art/gen_kids_art.sh`, que escreve os ficheiros em `smarttubetv/src/stkids/res/`.
O tema é inspirado no género "super-herói com teias", mas **não é afiliado, patrocinado nem aprovado pela Marvel, pela Disney nem por qualquer outro titular de direitos**. Não usa nomes, logótipos, emblemas, máscaras nem personagens de terceiros. A personagem tem cabelo visível, máscara-faixa azul com olhos redondos, estrela amarela, fato azul e capa vermelha.

### Nomes da criança e do herói

Nas definições dos pais escolhe-se o **nome da criança** (vazio por omissão) e o **nome do herói** ("Herói" por omissão). Aparecem nos textos ("Olá, Ana! Eu sou o Herói 👋") e no pack de voz.
Os nomes ficam **só nas preferências da app**: não vão para o repositório nem são enviados para lado nenhum.
Quem usa a app escolhe estes nomes e é responsável pela escolha. O projeto só traz valores neutros.

## Início, desafios, tempo de ecrã e voz

- **Início por secções**:
  - Há uma linha por secção da lista de canais: os cabeçalhos `# Secção` do ficheiro (canções, contos, ciência…), com um emoji.
  - Cada linha junta os vídeos dos canais da secção (alternando entre canais para nenhum dominar) e ordena-os assim:
    primeiro os 3 que a criança mais vê nessa secção (vezes vistas, vídeos vistos até ao fim; os Favoritos contam
    muito), depois até 3 novos (dos últimos 7 dias) e depois o resto baralhado uma vez por dia (igual durante o dia,
    diferente no dia seguinte), sem dois vídeos seguidos do mesmo canal sempre que possível. Máximo 40 por linha.
    Destaques e Favoritos mantêm a sua ordem.
  - Vídeos que falham (erro nos dados, "indisponível", erro a tocar, ou sem imagem em 30 s) ganham uma penalização:
    saem dos primeiros lugares e vão para o fim da linha (mais erros, mais atrás); com 3 ou mais erros deixam de
    aparecer nas linhas (continuam na página do canal) e não são pré-carregados. Cada vez que um vídeo toca até ao
    fim tira um erro, e os erros esquecem-se 7 dias depois do último (`video error penalty <id>: n (motivo)`).
    Se um vídeo que já tinha falhado (e cuja penalização já tinha passado) falhar outra vez, fica **escondido para
    sempre** nas linhas e nunca é pré-carregado (`… permanent`). Só os pais limpam: *Vídeos guardados → Vídeos com
    erro (N) - Limpar*.
  - A ordem é "⭐ Destaques" primeiro e os concertos no fim.
  - Os vídeos guardados no disco aparecem logo. Os canais desatualizados (mais de 3 h) e os que ainda não estão guardados são pedidos em segundo plano, aos poucos.
  - `adb logcat -s KidsPerf` mostra os tempos: arranque até à primeira linha, tempo de cada canal, toque até começar o vídeo e tamanho da cache de miniaturas.
- **Desafio antes do próximo vídeo**:
  - É uma pergunta rápida: contar objetos, contar dedos (a mão do herói), dominó, números, "onde há mais?", letras, cores ou formas.
  - Tem 3 botões grandes, ajuda à 2.ª tentativa, e à 3.ª mostra a resposta e segue. Nunca bloqueia.
  - Por omissão só faz perguntas de contar, com números até 5.
  - **Por tempo**: no máximo um desafio por cada 10 min a ver vídeos (5/10/15/20 min ou desligado), mostrado antes do
    vídeo seguinte. As opções "a cada 1/2/3 vídeos" continuam disponíveis como alternativa.
  - Os pais configuram a frequência, os tipos de perguntas, a dificuldade e as "perguntas ao contrário".
- **Tempo de ecrã**:
  - Limite diário: só conta o tempo a ver vídeos. É de 45 min por omissão.
  - Hora de dormir: desligada por omissão.
  - Ao chegar ao limite aparece "Por hoje chega! Até amanhã 👋" e o vídeo pára. Os pais (PIN) podem dar +15 min, +30 min ou tirar o limite até amanhã.
  - 5 minutos antes do fim aparece o aviso "Mais 5 minutos!".
- **Contagem por tempo**: as crianças mudam muito de vídeo, por isso um vídeo só conta (vídeos hoje, pausas, desafios,
  estatísticas) depois de 30 s a ser visto; só o tempo real de vídeo é somado. Instalações antigas passam uma vez para
  estes valores (os que os pais tinham mudado ficam).
- **Fim do vídeo**: ~2 s depois de acabar, o leitor fecha e volta ao Início (no mesmo sítio) e o herói diz "Escolhe
  outro vídeo!". Se acabar com a app em segundo plano, fecha sem falar. Opção dos pais "Continuar com o próximo vídeo
  da mesma linha" (desligada): toca o vídeo seguinte da linha, passando pelo tempo de ecrã, pausa e desafio.
- **Pausas para mexer**: a cada 20 minutos de vídeo (por omissão; "a cada N vídeos" está desligado), aparece um ecrã (60 s por omissão) onde o herói faz
  **um exercício de cada vez**: "Estica os braços para cima!", "Salta!" (três saltos com "um, dois, três"), "Toca com as
  mãos nos pés!" (visto de lado, para se verem as pernas e as mãos nas botas), "Dá uma volta!", "Bate palmas!" (com som),
  "Abana os braços!", "Marcha sem sair do lugar!". Cada exercício dura 8–12 s; a frase é dita quando o movimento começa
  e repetida a meio. À esquerda há um pictograma grande do exercício e à direita um anel que se vai enchendo (sem
  contador de segundos). A criança não o pode saltar; os pais (PIN) podem.
- **O herói fala mais** (opção dos pais *O herói fala*: Só o essencial / Pouco / Normal / Muito; Normal por omissão):
  - **Saudação** ao abrir: 2–4 frases curtas conforme a hora, o fim de semana e se é a primeira vez no dia ou um
    regresso ("Bom dia! Eu sou o … Hoje vamos ver vídeos, contar e saltar! Estás pronto?", "Voltaste! Que bom!").
    Cada frase é um clip próprio e começa o seu movimento (acenar → apontar para as linhas → festejar).
  - **Conversa** só no Início (nunca durante um vídeo): ao voltar de um vídeo, depois de 45 s sem mexer, depois de
    ganhar um autocolante; curiosidades e elogios. No máximo uma vez a cada 12/6/3 min (Pouco/Normal/Muito), nunca a
    mesma frase duas vezes no mesmo dia. O herói (corpo inteiro, ~30% da altura) entra pelo canto, fala e sai.
  - *Só o essencial*: só a saudação curta e as instruções (desafios, pausas).
- **O herói mostra tudo** (a criança ainda não sabe ler): desenhado em código, corpo inteiro (cerca de 70% da altura
  do ecrã nas pausas e despedidas, metade nos desafios), com braços e pernas articulados (ombro/cotovelo, anca/joelho),
  linha do chão e sombra. Os movimentos começam quando a frase começa e o passo seguinte espera pelo fim da frase
  (`KidsScript`); sem a frase gravada usa a voz do Android ou um tempo estimado.
  - **Fim do tempo**: o herói acena adeus; à hora de dormir também boceja ("Está na hora de dormir! Boa noite!").
  - **Vídeo não permitido**: o herói encolhe os ombros e aponta para um botão grande de voltar ("Toca aqui para voltar!").
  - **Desafios**: ao perguntar, o herói aponta para a imagem ou para as respostas. Se a criança erra, abana a cabeça
    com simpatia; nas perguntas de contar aponta para cada objeto enquanto a voz conta "um, dois, três…" e repete a
    pergunta; à 2.ª tentativa aponta para a resposta certa. Ao acertar, salta e festeja. Opção dos pais: "O herói
    conta primeiro". As respostas são sempre imagens, números ou letras (nunca palavras).
  - Para ver as poses sem o tablet: `sh tools/hero_snapshots/run.sh` gera `build/hero-snapshots/*.png` (1280x800) com
    o mesmo código de desenho da app; `KidsHeroRigTest` verifica as poses (mãos acima da cabeça, mãos nos pés, pés
    fora do chão no salto, figura sempre dentro do ecrã).
- **Voz do herói**:
  - São frases pt-PT inteiras, pré-geradas por `tools/voice/gen_voice.py` a partir de `tools/voice/phrases.txt`.
    Voz do herói: `pt-PT-DuarteNeural` original (rate +0%, pitch +0Hz) transformada numa voz de menino pelo efeito
    `child` (Praat "Change gender" via `praat-parselmouth`: pitch 75–600 Hz, formantes ×1,22, mediana 270 Hz,
    amplitude ×1,5, duração ×0,88), normalizada ao pico 0,95 e gravada em Ogg Vorbis mono com `soundfile`
    (não precisa de ffmpeg). `pip install -r tools/voice/requirements.txt`. Os parâmetros mudam-se com
    `--formant/--median/--range/--duration` (ou `--effect none`) e ficam registados em `pack.json`.
  - As frases com o nome da criança ou do herói são geradas inteiras, por exemplo "Muito bem, Ana!".
  - O áudio **não é guardado no repositório**.
  - Para o meter no aparelho: `python tools/voice/gen_voice.py --name Ana --hero Herói --zip`, copiar `voz.zip` para `Download/` e usar *Importar pack de voz*. Em alternativa, `--bundle` mete as frases genéricas dentro do APK.
  - Se faltar uma frase, fica em silêncio (o herói e os pictogramas continuam a mostrar o que fazer) e o
    `kids_perf.log` regista `voice: missing clip <chave>`. A voz do Android só é usada se os pais ligarem
    **Voz do sistema** (Outros, desligada por omissão) e só se for mesmo pt-PT (nunca pt-BR nem a voz por omissão).
  - Todas as frases usam a voz do herói (`heroi`: Duarte + efeito `child`). O gerador tem também a predefinição
    `treinadora` (Raquel, +12%, +10Hz), não usada por omissão. Em `phrases.txt` uma quarta coluna `@voz=<predefinição>` escolhe a voz;
    `--preset nome=VOZ,RATE,PITCH` muda ou acrescenta predefinições e `--only ex_` gera só essas frases.
  - Importar o pack só acontece quando os pais escolhem *Importar pack de voz*: as frases são **juntadas** (nada é
    apagado) e, se o pack instalado for mais recente (`created` em `pack.json`), só entram as frases em falta.

## Arranque rápido, memória e páginas de canal

- **Arranque rápido** (Definições dos pais → Outros, **ligado** por omissão): os dados do vídeo são pedidos primeiro
  a clientes que podem dar URLs diretos, por esta ordem: `ANDROID` (o que funciona no Pixi 3), `ANDROID_VR`, `IOS`,
  `MWEB`, `TV_EMBED`, `WEB_EMBED`, `WEB` (5 s cada). O primeiro que der URLs fica escolhido e é lembrado durante 24 h
  (também depois de reiniciar a app). Se nenhum der, usa-se a cadeia
  normal de clientes durante 2 h. Cada tentativa fica em `kids_perf.log` com o motivo (sem resposta, "unplayable: …",
  só SABR, quantos formatos), e o pedido normal fica decomposto em `player data: …` (pedido de cada cliente, PoToken,
  JS do leitor, desafios n/sig, processamento dos formatos).
  - Os dados de cada vídeo ficam guardados ~20 min (voltar a um vídeo é imediato).
  - **Pré-carregamento**: quando o Início aparece, os dados do primeiro vídeo dos "Destaques" e dos "Favoritos";
    quando um vídeo começa, os do vídeo seguinte na mesma linha. Um de cada vez, alguns segundos depois.
  - `kids_perf.log`: `player data from ANDROID_VR…`, `prefetch <id>: N ms`, `… recent/prefetched`.
- **Favoritos em tempo real**: tocar no coração atualiza logo a linha "Favoritos" do Início (aparece, muda ou desaparece).
- **Memória (1 GB)**: as caches de imagens em memória do Glide ficam em ~1,5 ecrãs (em vez de 2) e ~1 ecrã de bitmaps
  reutilizáveis (em vez de 4); os sons sintetizados são libertados quando o Android pede memória (`onTrimMemory`).
- **Páginas de canal guardadas**: a página de um canal aparece logo a partir do disco (`files/kids_channels/`, até 4
  linhas de 40 vídeos, com as miniaturas guardadas como no Início) e é substituída pela versão nova quando chega.
  Sem internet fica a versão guardada.

## Navegar sem ler, desafios novos, hora de dormir e álbum

- **Ícones grandes nas linhas**: cada linha do Início tem um ícone desenhado (nota musical, televisão, balão de fala
  riscado, livro, máscara, violino, folha, ABC, bola, estrela, coração). Quando a criança passa para outra linha, ou
  toca no título, o herói diz o nome ("Canções!", "Desenhos animados!"…).
- **Desafios novos** (ligados por omissão, não precisam de saber ler nem contar): **animais** ("Qual é a vaca?" ou
  "Qual faz muuu?", com seis animais desenhados), **sombras** ("Qual é a sombra?") e **tamanhos** ("Qual é o maior?" /
  "Qual é o mais pequeno?"). Os sons dos animais são ditos pela voz (onomatopeias), não há gravações de animais.
- **Dificuldade automática** (ligada por omissão): o maior número sobe (3 → 5 → 10 → 20, até ao máximo escolhido pelos
  pais) depois de 5 respostas certas à primeira e desce depois de 2 perguntas falhadas seguidas.
- **Hora de dormir** (com a hora de dormir ligada): nos 30 min antes, o Início mostra só os canais marcados como
  `calma` na lista (nas notas: "calma"/"calmo"; na semente: Molang, Minúsculos, Baby Einstein, smalin), fica mais
  escuro e o herói boceja: "Está quase na hora de dormir! Agora só vídeos calminhos!". Se não houver canais calmos,
  mostra todos.
- **Álbum de autocolantes**: cada desafio completo dá um autocolante (24, desenhados em código) que aparece logo no
  ecrã. O álbum abre-se com o botão grande da estrela na barra do Início; o herói festeja. Não há sequências nem
  nada a perder. Os pais podem recomeçar o álbum em *Diversão e favoritos*.

## Vídeos guardados e modo sem internet

Opção dos pais em **Definições → Vídeos guardados (sem internet)**. **Desligada por omissão.**

- Guarda só o que a criança vê (nada é descarregado antecipadamente).
  - Se o YouTube ainda enviar o formato progressivo único (vídeo + áudio, itag 18 / 360p), é esse que se guarda.
  - Hoje quase sempre só vêm formatos adaptativos (DASH: vídeo e áudio em ficheiros separados). Com a opção ligada,
    o leitor fica com **uma só faixa de vídeo** (AVC, até 360p) e **uma só faixa de áudio** (AAC, itag 140 se
    existir), sempre escolhidas da mesma maneira, para que ver outra vez peça os mesmos bytes.
  - Chave na cache = ID do vídeo + itag (os URLs do YouTube expiram). Um vídeo DASH fica "completo" quando as duas
    faixas estão inteiras; os detalhes dos formatos ficam guardados para o abrir depois sem pedido ao YouTube.
  - Respostas só em SABR (sem URLs) não se conseguem guardar. Por isso, com a opção ligada, os dados do vídeo são
    pedidos primeiro ao cliente `ANDROID_VR` (URLs diretos, sem PoToken nem desafio JavaScript); se falhar, ou se o
    vídeo der erro ao tocar, usa-se a cadeia normal de clientes. Esta opção está no submódulo `MediaServiceCore`
    (ramo local `kids`, `UrlFormatsOption`, desligada por omissão) e só a versão Kids a liga.
  - KidsPerf regista o cliente usado, se vieram URLs e o tempo do pedido (`player data from ANDROID_VR`).
  - `adb logcat -s KidsPerf` (ou `kids_perf.log`) mostra os formatos oferecidos (`offered`), o caminho escolhido e
    se a cache foi ligada (`cache attached` / `not cached`).
- Espaço: 0,5 / 1 / 1,5 (omissão) / 2 / 3 / 4 GB, em `files/kids_video_cache` (não é apagado ao sair).
  Nunca deixa o espaço livre do aparelho descer abaixo de ~1 GB (o limite é reduzido e registado em KidsPerf).
- Quando falta espaço, saem primeiro os vídeos vistos menos vezes (e, em empate, os vistos há mais tempo).
  Os **Favoritos** da criança contam como os mais vistos: são os últimos a sair.
  O vídeo que está a tocar nunca é apagado.
- Um vídeo completamente guardado começa logo a partir do aparelho (sem pedido ao YouTube).
- Sem internet, o Início mostra só **"Sem internet — vídeos guardados"** (os mais vistos primeiro). Desafios,
  pausas e tempo de ecrã continuam a funcionar. Quando a ligação volta, o Início normal regressa sozinho.
- Mostra o espaço usado e o número de vídeos completos; **"Limpar vídeos guardados"** apaga tudo.
- **Completar vídeos guardados em segundo plano** (desligado por omissão): com Wi-Fi, a carregar, bateria ≥ 50% e o
  ecrã desligado há 5 min (ou a app em segundo plano), uma tarefa periódica acaba de guardar vídeos começados.
  Primeiro os **Favoritos** (todos, os mais recentes primeiro, até ~1 GB só para eles), depois os vídeos vistos 2+
  vezes ou guardados a meio, pela ordem dos mais vistos (até 20% do espaço). No máximo 10 por vez; só canais
  permitidos, sem penalização de erro, com URLs diretos (respostas só SABR ficam de fora); nunca apaga um vídeo mais
  visto para arranjar espaço; pára logo quando o ecrã liga ou começa um vídeo. Os Favoritos nunca saem da cache
  enquanto forem favoritos (se não couberem todos, ficam os favoritos mais recentes). O ecrã dos pais mostra a última
  vez, os vídeos completados, os MB usados e "Favoritos guardados: N de M". Registo: `background complete: …`.
  **Atenção:** tal como guardar vídeos, isto pode não ser permitido pelos Termos de Serviço do YouTube; é
  responsabilidade de quem usa a app.
- Diretos ("Em direto", 24/7) ficam escondidos no Início por omissão (não acabam, não se guardam e não
  combinam com o tempo de ecrã). Opção **"Mostrar diretos"** em Definições → Outros.

**Aviso:** guardar vídeos para ver sem ligação pode não ser permitido pelos Termos de Serviço do YouTube.
Cumprir esses termos é responsabilidade de quem usa a app; por isso a opção vem desligada.

## Diversão e favoritos

Opções dos pais (com PIN) em **Definições → Diversão e favoritos**:

- **Animações divertidas** (ligado por omissão) liga ou desliga tudo isto:
  - **Balões enquanto espera**: quando aparece o herói a carregar (Início) ou o vídeo está a carregar, o herói passa
    para o canto inferior esquerdo, pendurado numa teia que vem do canto superior esquerdo, e sobem balões coloridos no
    resto do ecrã. Um toque rebenta o balão com um "POP" bem audível: o balão desaparece logo, voam bocados de borracha da cor do
    balão, o fio cai e aparece uma estrela amarela com "POP!"; o herói dá um pulinho e aparece outro balão.
    Há um contador "balões: N". No Início, os toques fora dos balões passam para o ecrã de baixo. No leitor, a camada
    dos balões fica com todos os toques (não aparecem os controlos do leitor), exceto no canto do botão de voltar;
    deslizar para baixo continua a fechar o leitor. Com as animações desligadas, o herói fica ao centro como antes.
  - **Ferramentas** ao tocar num vídeo (até 600 ms, ao mesmo tempo que o pedido do vídeo): ao acaso, um martelo
    bate no cartão, uma chave abre um cadeado no cartão, ou o herói (mais de 1/3 da altura do ecrã) lança uma teia
    que puxa o cartão.
  - **Pequenas surpresas**: o herói (metade da altura do ecrã) acena no primeiro Início do dia, com a saudação da
    voz; confettis no primeiro vídeo do dia; autocolante **"Vídeos hoje: N"** no início de cada vídeo. Não há
    sequências nem pressão para voltar.
- **Sons** (ligado por omissão): pequenos efeitos (balão, confettis, certo/errado nos desafios). São **sintetizados
  no código** (`KidsSfx`: buffers PCM curtos gerados no momento, tocados com `AudioTrack`); não há ficheiros de
  áudio de terceiros. A voz do herói tem a sua própria opção.
- **Favoritos (coração nos vídeos)** (ligado por omissão):
  - Coração no canto do cartão, no menu do vídeo (toque longo: "Pôr nos favoritos"/"Tirar dos favoritos") e no
    leitor (canto superior direito, aparece com o botão de voltar).
  - Linha **"Favoritos"** no Início, logo a seguir aos "Destaques" (aparece na próxima abertura do Início).
  - Ficam só no aparelho (`files/kids_favorites.json`). **"Limpar favoritos (N)"** apaga a lista.
- Nova frase de voz: `fav_added` ("Guardado nos favoritos!"), em `tools/voice/phrases.txt`.

Tudo é leve para o Pixi 3: no máximo 5 balões (um `ValueAnimator` cada, só mudam de posição), uma vista e um
animador para as ferramentas e para os confettis, nada de GIFs nem vídeos.

## Lista de canais: formato do ficheiro

Um canal por linha. As linhas começadas por `#` são comentários.

```
UCxxxxxxxxxxxxxxxxxxxxxx | Nome do canal | notas
- UCxxxxxxxxxxxxxxxxxxxxxx | Canal desativado (aparece por marcar nas definições dos pais)
UCxxxxxxxxxxxxxxxxxxxxxx # Nome do canal
https://www.youtube.com/channel/UCxxxxxxxxxxxxxxxxxxxxxx
```

- Importar: copiar o ficheiro para `Download/smarttubekids_canais.txt` no tablet (ou para `Android/data/org.smarttube.kids/files/`) e escolher *Canais permitidos → Importar*.
- Exportar: grava no mesmo sítio.
- Os URLs `@handle` ainda **não** são aceites, porque precisam de uma pesquisa online (está em TODO). Use o ID `UC…`, que aparece em *Partilhar → Copiar ligação* na página do canal, ou numa ferramenta de "channel ID".

## Compilar

Requisitos: JDK 17, Android SDK (`platforms;android-34`, `build-tools;30.0.3`). Não é preciso NDK.

O código usa submódulos (`MediaServiceCore`, `SharedModules`); a versão Kids precisa do ramo `kids` do
`MediaServiceCore` deste fork:

```sh
git clone --recurse-submodules -b kids <url-deste-repositório> SmartTubeKids
# ou, num clone já feito:
git submodule update --init --recursive
```

```sh
# Git Bash. O script usa o JDK 17 instalado (ou o portátil em .tools/) e o SDK portátil em .tools/
.tools/build.sh :smarttubetv:assembleStkidsDebug
# APK: smarttubetv/build/outputs/apk/stkids/debug/SmartTube_kids_<versão>_armeabi-v7a.apk
```

Para compilar sem o script: definir `JAVA_HOME` (JDK 17), criar `local.properties` com `sdk.dir=C\:/caminho/para/android-sdk` e correr `gradlew :smarttubetv:assembleStkidsDebug`.

Para a versão release, correr `assembleStkidsRelease`. Fica sem assinatura, a não ser que exista `keystore.properties`.

## Modo bloqueado (fixar a app)

Está **desligado por omissão**: no tablet, a criança também precisa de abrir outras apps, como jogos. Faz mais sentido no telemóvel de um dos pais.

- Liga-se em *SmartTube Kids (pais) → Bloquear na app ao abrir* (ou *Bloquear na app agora*). Sai-se com *Sair do modo bloqueado*.
- **Sem device owner** (o caso normal), usa-se a afixação de ecrã do Android: o sistema pede confirmação. Para desafixar, mantêm-se premidos *Voltar + Vista geral*. O Android só pede o PIN do dispositivo se essa opção estiver ligada em *Definições → Segurança → Afixação de ecrã*.
- **Limitação técnica**: o lock task prende o utilizador numa só *task*, mas o SmartTube abre cada ecrã na sua própria task (`singleInstance`). Por isso a opção só fica disponível:
  - na compilação de **tarefa única**: `.tools/build.sh :smarttubetv:assembleStkidsDebug -PkidsSingleTask`. Esta compilação muda o `launchMode` das atividades para `singleTask` (ver `smarttubetv/src/stkids/singletask/AndroidManifest.xml`). Altera a navegação interna e **tem de ser testada no aparelho**;
  - ou, no Android 6+, quando a app é *device owner*.
- **Device owner (opcional, só para quem quer um quiosque a sério)**:

  ```sh
  adb shell dpm set-device-owner org.smarttube.kids/com.liskovsoft.smartyoutubetv2.common.kids.KidsDeviceAdminReceiver
  ```

  - Só funciona se o aparelho **não tiver contas** configuradas (Google ou outras) e não houver outro device owner. Normalmente isto exige remover as contas antes, ou fazer uma reposição de fábrica.
  - Com device owner, a app fica autorizada (`setLockTaskPackages`): bloqueia sem pedir confirmação e os botões do sistema não a desafixam.
  - Enquanto for device owner, a app **não pode ser desinstalada**. Para a retirar: *SmartTube Kids (pais) → Remover device owner*, que chama `clearDeviceOwnerApp()`, e depois desinstalar normalmente.
  - Nada na app exige device owner.

## Arranque lento dos vídeos (40–60 s no Pixi 3)

Causas prováveis encontradas no código (`MediaServiceCore/youtubeapi`):

1. **Desafios JavaScript do YouTube (nsig/assinatura)**. O `base.js` do leitor tem vários MB e é descarregado e executado no **J2V8** (`libj2v8.so`, ~24 MB), em `app/nsigsolver/*`. Num CPU Cortex-A7 de 32 bits isto pode levar dezenas de segundos na primeira vez.
2. **PoToken (BotGuard)**, em `app/PoTokenGate.kt` e `app/potokennp2/*`. É gerado por WebView ou V8. A WebView do Android 5 é antiga e lenta.
3. **Troca sucessiva de clientes**, em `service/internal/FormatInfoWrapper.kt` (`CLIENT_LIST`): se um cliente falhar, tenta o seguinte (TV, TV_SAMSUNG, WEB, …). Cada falha soma tempo.
4. **Formato por omissão pesado**: em API ≤ 23 com suporte VP9, o SmartTube escolhe **VP9 1080p60** (`PlayerData.getDefaultVideoFormat`). A versão Kids passa para 480p AVC.

O que pode ajudar:
- Os 480p AVC e o buffer baixo já são o padrão da versão Kids.
- *Definições → Leitor → "Forçar codecs antigos"* usa formatos progressivos (360p) e evita parte do processamento DASH.
- Depois do primeiro vídeo, a cache do leitor e do PoToken reduz o tempo dos seguintes.
- Se a rede for o problema, pode experimentar outro motor de rede (Cronet/OkHttp) em *Definições → Geral → Rede*.
- Não foi feita nenhuma medição no aparelho.

## Limitações e TODO

- `@handle`/URLs personalizados na importação (precisam de resolução online).
- O país do canal (página "Acerca") ainda não é usado nas sugestões.
- O autocompletar da pesquisa (quando a pesquisa está visível) vem do YouTube e não é filtrado.
- Mudar o modo Estrito/Equilibrado exige reiniciar a app, por causa do tipo da secção Início.
- Itens sem ID nem nome de canal (por exemplo, algumas playlists) são escondidos no modo Estrito.
- A compilação `-PkidsSingleTask` e o modo bloqueado não foram testados num aparelho.
- O PIN só é pedido nas definições e no menu "Permitir canal". Sem PIN definido, as definições ficam abertas até o primeiro acesso ao ecrã dos pais criar um.

## Tipos de letra

A versão Kids traz dois tipos de letra (só no flavor `stkids`, em `smarttubetv/src/stkids/assets/fonts/`):

- **Fredoka** (SemiBold e Bold), © The Fredoka Project Authors, licença **SIL Open Font License 1.1**
  (`tools/fonts/OFL-Fredoka.txt`): títulos das linhas, cartões, menu lateral, saudação, botões, números e letras dos
  desafios, ecrãs de pausa e de despedida, definições.
- **Luckiest Guy**, © Astigmatic, licença **Apache 2.0** (`tools/fonts/LICENSE-LuckiestGuy.txt`): só a saudação grande
  e as palavras de festejo.

Vêm do repositório oficial `google/fonts` e são reduzidos a Latin + Latin-1 + Latin Extended-A (todos os acentos pt-PT)
por `tools/fonts/make_fonts.py` (`pip install fonttools`), ~120 KB no total. As licenças vão também dentro da app.

## Sons

Todos os efeitos são **sintetizados no código** (`KidsSfxSynth`), sem ficheiros de áudio nem sons de terceiros:
palmas (3–4 estalos curtos filtrados em banda 1,3–2 kHz, corpo ~600 Hz e cauda de sala; 4 variantes que alternam),
balão (estalo + baque, afinados para altifalantes pequenos), certo (dois sinos a subir), confettis (arpejo de sinos com
brilhos) e errado ("uh-oh" suave). Para os ouvir num computador: `sh tools/sfx_preview/run.sh` →
`build/sfx-preview/*.wav` (mesmo código da app).

## Licença e créditos

O SmartTube é © 2020-presente **yuliskov** e está distribuído sob a **licença MIT** (ver [`LICENSE`](./LICENSE), mantida sem alterações). O SmartTube Kids é um trabalho derivado e está sob a mesma licença MIT. O aviso de copyright e de licença original tem de acompanhar todas as cópias.
Os submódulos (`MediaServiceCore`, `SharedModules`) e as bibliotecas incluídas (ExoPlayer, J2V8, etc.) mantêm as respetivas licenças.
Créditos: yuliskov e todos os contribuidores do SmartTube.
