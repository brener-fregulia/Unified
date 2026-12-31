import type { Localized } from './model';

export const sections = ['features', 'docs', 'engineering', 'downloads', 'changelog', 'credits'] as const;
export type Section = typeof sections[number];
type Text = {
  nav: Record<Section, string>;
  skip: string; home: string; language: string; theme: string; system: string; light: string; dark: string;
  source: string; prerelease: string; tagline: string; pitch: string; explore: string;
  overview: string; products: [string, string, string]; productCopy: [string, string, string];
  featureIntro: string; docsIntro: string; install: string; installCopy: string; configure: string;
  configureCopy: string; companionCopy: string[]; roadmap: string; releasePlan: string; spec: string;
  engineeringIntro: string; downloadsIntro: string; compatibility: string; compatibilityIntro: string;
  gameVersion: string; cellBuild: string; cellBeta: string; cellNone: string; tableCaption: string; legend: string;
  files: string; clientFiles: string; serverFiles: string; knownLimits: string; seeCompatibility: string;
  productTags: [string, string, string]; onPage: string; footerNav: string; breadcrumb: string;
  needsServer: string; betterWithServer: string; clientOnly: string; experimental: string;
  choose: string; chooseCopy: [string, string][];
  changelogIntro: string; noHistory: string; devHistory: string; history: string; sources: string; commits: string;
  creditsIntro: string; creditsCopy: string; identity: string; missing: string; missingCopy: string;
  method: string; findings: string; limits: string; usage: string; status: string; footer: string;
};

export const messages: Localized<Text> = {
  'en-US': {
    nav: { features: 'Features', docs: 'Documentation', engineering: 'Engineering', downloads: 'Downloads', changelog: 'Changelog', credits: 'Credits' },
    skip: 'Skip to content', home: 'Home', language: 'Language', theme: 'Theme', system: 'System', light: 'Light', dark: 'Dark',
    source: 'Source code', prerelease: 'Pre-release development', tagline: 'A clearer way\nto play Minecraft.',
    pitch: 'Unified brings practical overlays, better inventory tools and focused client optimizations together for Minecraft Java Edition.',
    explore: 'Explore features', overview: 'The Unified project',
    products: ['Unified: QoL', 'Unified: Optimizations', 'Unified Server'],
    productCopy: [
      'See what you need while you play, from armor durability to the block under your crosshair. Search and manage inventories with fewer steps.',
      'The client avoids unnecessary work in specific paths, including local server-list pings and returning to the menu while a world saves.',
      'A separate mod or Paper plugin for server administrators. It adds details to Target Info, such as exact trial spawner cooldowns, and lets administrators allow Shulker Access.',
    ],
    productTags: ['Part of Unified Client', 'Part of Unified Client', 'Optional, for servers'],
    onPage: 'On this page', footerNav: 'More pages', breadcrumb: 'Breadcrumb',
    needsServer: 'In multiplayer, needs Unified Server', betterWithServer: 'More details with Unified Server', clientOnly: 'Client only', experimental: 'Experimental',
    choose: 'Unified Client or Unified Server?',
    chooseCopy: [
      ['Unified Client', 'For players. One mod with every feature on this site. It works in singleplayer and on any server, including servers without Unified.'],
      ['Unified Server', 'For server administrators, and always optional. It has no features of its own for players: it answers questions that a Minecraft server normally does not, and only for players who use Unified Client. Everyone else can still join.'],
    ],
    featureIntro: 'These features exist in development builds only; none has been published. Inclusion in the first public release depends on its acceptance checks.',
    docsIntro: 'What each part of Unified does, how to install it and where to find the settings.',
    install: 'Installation and compatibility',
    installCopy: 'There is no public installer or release JAR yet. Once official builds are published, choose the file for your exact Minecraft version and loader, and put it in the mods folder of your game. On Fabric you also need Fabric API. NeoForge and Forge need nothing else.',
    configure: 'Find your settings',
    configureCopy: 'Open Unified from Minecraft’s Options screen. Choose a module in the tabs at the top, then use the sidebar to find its features and controls. An optional Mod Menu entry can also open the settings workspace.',
    companionCopy: [
      'Unified Server is optional. Without it, Unified Client works as usual: Target Info shows what the game itself knows, and Shulker Access is available only in your own singleplayer worlds.',
      'Administrators install it in the mods folder of a Fabric, NeoForge or Forge server, or in the plugins folder of a Paper server. The commands /unified status and /unified validate check the installation.',
      'In the game, the Unified Server tab of the settings shows its versions and state. Administrators can read its configuration there and, with the configuration permission, change it. Players may have to reconnect after a change.',
      'Shulker Access and the summary of placed Shulker Boxes are off until an administrator turns them on. The summary follows Minecraft’s own reach and access rules and does not ask protection plugins.',
    ],
    roadmap: 'Project roadmap', releasePlan: 'Release plan', spec: 'Read the repository specification',
    engineeringIntro: 'Technical notes grounded in repository evidence. Each article identifies what was measured or tested and links to the original method and results.',
    downloadsIntro: 'Unified is in pre-release development. There are no official downloads yet.',
    compatibility: 'Versions in development', seeCompatibility: 'Minecraft versions and loaders',
    compatibilityIntro: 'Unified is being developed for these combinations of Minecraft Java Edition and loader. A build exists for each one and testing continues. None has finished release testing, so none is officially supported yet.',
    tableCaption: 'Development builds by Minecraft version and loader', gameVersion: 'Minecraft',
    cellBuild: 'In testing', cellBeta: 'Beta', cellNone: 'None',
    legend: 'Fabric, NeoForge and Forge have both Unified Client and Unified Server. Paper has only Unified Server, because it is server software. “Beta” means that NeoForge itself has only beta versions there. “None” means that no Forge release or no stable Paper build exists for that version.',
    files: 'Which file will I need?',
    clientFiles: 'On Minecraft 26.1 or later, one file serves Fabric and NeoForge, and Forge has its own. On 1.21 to 1.21.11 each loader has its own file. Every file works only on the exact Minecraft version in its name.',
    serverFiles: 'You only need it if you run a server, and it is optional. On 26.1 or later one file serves Fabric and NeoForge, and also Paper on 26.3, 26.2 and 26.1.2. Forge has its own file. On 1.21 to 1.21.11 each platform has its own.',
    knownLimits: 'Known limitations',
    changelogIntro: 'Official history begins with the first public release. The repository keeps separate records of development changes.',
    noHistory: 'No official releases yet.', devHistory: 'Development changelogs', history: 'Official feature history',
    sources: 'Original evidence', commits: 'Source commits', creditsIntro: 'Unified is created by Brener Renan Duemes Fregulia. Its original source code is licensed under Apache-2.0.',
    creditsCopy: 'Unified Server for Paper, and the server JAR that includes it, will be distributed under GPL-3.0-only because Paper uses that license. The Forge client files for Minecraft 1.21.9 and earlier will include the MixinExtras library (MIT license); no other file contains third-party code. Features inspired by other mods reproduce their behavior, never their code or artwork, and each specification names its inspiration.',
    identity: 'The geometric website identity was created for RM1 and is awaiting visual approval.',
    missing: 'Page not found', missingCopy: 'Choose a language to return to Unified or browse the feature catalog.',
    method: 'Method', findings: 'Findings', limits: 'Limitations', usage: 'How to use it',
    status: 'In development, not released', footer: 'Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.',
  },
  'pt-BR': {
    nav: { features: 'Recursos', docs: 'Documentação', engineering: 'Bastidores Técnicos', downloads: 'Downloads', changelog: 'Histórico', credits: 'Créditos' },
    skip: 'Pular para o conteúdo', home: 'Início', language: 'Idioma', theme: 'Tema', system: 'Sistema', light: 'Claro', dark: 'Escuro',
    source: 'Código-fonte', prerelease: 'Desenvolvimento pré-lançamento', tagline: 'Mais clareza para\njogar Minecraft.',
    pitch: 'O Unified reúne painéis informativos, ferramentas de inventário e otimizações pontuais do cliente para Minecraft Java Edition.',
    explore: 'Explorar recursos', overview: 'O projeto Unified',
    products: ['Unified: QoL', 'Unified: Optimizations', 'Unified Server'],
    productCopy: [
      'Veja o que importa enquanto joga, da durabilidade da armadura ao bloco sob a mira. Pesquise e gerencie inventários com menos passos.',
      'O cliente evita trabalho desnecessário em situações específicas, como pings a endereços locais na lista de servidores e a volta ao menu enquanto um mundo é salvo.',
      'Um mod ou plugin Paper separado, para administradores de servidores. Ele acrescenta detalhes às Informações do Alvo, como a recarga exata dos geradores do desafio, e permite que administradores liberem o Acesso à Caixa de Shulker.',
    ],
    productTags: ['Parte do Unified Client', 'Parte do Unified Client', 'Opcional, para servidores'],
    onPage: 'Nesta página', footerNav: 'Mais páginas', breadcrumb: 'Trilha de navegação',
    needsServer: 'No multijogador, precisa do Unified Server', betterWithServer: 'Mais detalhes com o Unified Server', clientOnly: 'Só no cliente', experimental: 'Experimental',
    choose: 'Unified Client ou Unified Server?',
    chooseCopy: [
      ['Unified Client', 'Para jogadores. Um único mod com todos os recursos deste site. Funciona no modo um jogador e em qualquer servidor, inclusive nos que não usam o Unified.'],
      ['Unified Server', 'Para administradores de servidores, e sempre opcional. Ele não traz recursos próprios para os jogadores: responde a perguntas que um servidor de Minecraft normalmente não responde, e só para quem usa o Unified Client. Os demais jogadores continuam entrando normalmente.'],
    ],
    featureIntro: 'Estes recursos existem apenas em versões de desenvolvimento; nenhum foi publicado. A inclusão no primeiro lançamento público depende dos critérios de aceitação.',
    docsIntro: 'O que cada parte do Unified faz, como instalar e onde encontrar as configurações.',
    install: 'Instalação e compatibilidade',
    installCopy: 'Ainda não há instalador nem JAR de lançamento público. Quando houver versões oficiais, escolha o arquivo para a sua versão exata do Minecraft e o seu carregador e coloque-o na pasta mods do jogo. No Fabric, instale também o Fabric API. No NeoForge e no Forge, nada mais é necessário.',
    configure: 'Encontre suas configurações',
    configureCopy: 'Abra o Unified pela tela de opções do Minecraft. Escolha um módulo nas abas do topo e use a barra lateral para encontrar os recursos e seus controles. Uma entrada opcional no Mod Menu também pode abrir as configurações.',
    companionCopy: [
      'O Unified Server é opcional. Sem ele, o Unified Client funciona normalmente: as Informações do Alvo mostram o que o próprio jogo sabe, e o Acesso à Caixa de Shulker fica disponível apenas nos seus mundos de um jogador.',
      'Administradores o instalam na pasta mods de um servidor Fabric, NeoForge ou Forge, ou na pasta plugins de um servidor Paper. Os comandos /unified status e /unified validate verificam a instalação.',
      'No jogo, a aba Unified Server das configurações mostra as versões e o estado dele. Administradores podem ler a configuração ali e, com a permissão de configuração, alterá-la. Depois de uma mudança, talvez os jogadores precisem se reconectar.',
      'O Acesso à Caixa de Shulker e o resumo das caixas de shulker colocadas ficam desativados até que um administrador os ative. O resumo segue as regras de alcance e acesso do próprio Minecraft e não consulta plugins de proteção.',
    ],
    roadmap: 'Roteiro do projeto', releasePlan: 'Plano de lançamento', spec: 'Ler a especificação no repositório',
    engineeringIntro: 'Notas técnicas baseadas em evidências do repositório. Cada artigo identifica o que foi medido ou testado e aponta para o método e os resultados originais.',
    downloadsIntro: 'O Unified está em desenvolvimento pré-lançamento. Ainda não há downloads oficiais.',
    compatibility: 'Versões em desenvolvimento', seeCompatibility: 'Versões do Minecraft e carregadores',
    compatibilityIntro: 'O Unified está sendo desenvolvido para estas combinações de Minecraft Java Edition e carregador. Há uma versão de desenvolvimento para cada uma, e os testes continuam. Nenhuma concluiu os testes de lançamento. Por isso, nenhuma tem suporte oficial ainda.',
    tableCaption: 'Versões de desenvolvimento por versão do Minecraft e carregador', gameVersion: 'Minecraft',
    cellBuild: 'Em teste', cellBeta: 'Beta', cellNone: 'Não há',
    legend: 'Fabric, NeoForge e Forge têm o Unified Client e o Unified Server. O Paper tem só o Unified Server, porque é um software de servidor. “Beta” significa que o próprio NeoForge só tem versões beta ali. “Não há” significa que não existe versão do Forge ou build estável do Paper para aquela versão.',
    files: 'De qual arquivo vou precisar?',
    clientFiles: 'No Minecraft 26.1 ou mais recente, um único arquivo atende Fabric e NeoForge, e o Forge tem o seu. Do 1.21 ao 1.21.11, cada carregador tem o próprio arquivo. Cada arquivo funciona apenas na versão exata do Minecraft indicada no nome.',
    serverFiles: 'Só é necessário para quem administra um servidor, e é opcional. No 26.1 ou mais recente, um único arquivo atende Fabric e NeoForge, e também o Paper na 26.3, na 26.2 e na 26.1.2. O Forge tem o seu. Do 1.21 ao 1.21.11, cada plataforma tem o próprio arquivo.',
    knownLimits: 'Limitações conhecidas',
    changelogIntro: 'O histórico oficial começa no primeiro lançamento público. O repositório mantém registros separados das alterações em desenvolvimento.',
    noHistory: 'Ainda não há lançamentos oficiais.', devHistory: 'Históricos de desenvolvimento', history: 'Histórico oficial do recurso',
    sources: 'Evidências originais', commits: 'Commits de origem', creditsIntro: 'O Unified é criado por Brener Renan Duemes Fregulia. Seu código-fonte original usa a licença Apache-2.0.',
    creditsCopy: 'O Unified Server para Paper, e o JAR de servidor que o inclui, serão distribuídos sob a GPL-3.0-only porque o Paper usa essa licença. Os arquivos do cliente para Forge no Minecraft 1.21.9 e em versões anteriores incluirão a biblioteca MixinExtras (licença MIT); nenhum outro arquivo contém código de terceiros. Os recursos inspirados em outros mods reproduzem o comportamento deles, nunca o código ou a arte, e cada especificação cita sua inspiração.',
    identity: 'A identidade geométrica do site foi criada para RM1 e aguarda aprovação visual.',
    missing: 'Página não encontrada', missingCopy: 'Escolha um idioma para voltar ao Unified ou acesse o catálogo de recursos.',
    method: 'Método', findings: 'Resultados', limits: 'Limitações', usage: 'Como usar',
    status: 'Em desenvolvimento, não lançado', footer: 'Este não é um produto oficial do Minecraft. Não é aprovado pela Mojang ou pela Microsoft nem associado a elas.',
  },
};
