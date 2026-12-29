import type { Localized } from './model';

export const sections = ['features', 'docs', 'engineering', 'downloads', 'changelog', 'credits'] as const;
export type Section = typeof sections[number];
type Text = {
  nav: Record<Section, string>;
  skip: string; home: string; language: string; theme: string; system: string; light: string; dark: string;
  source: string; prerelease: string; tagline: string; pitch: string; explore: string;
  overview: string; products: [string, string, string]; productCopy: [string, string, string];
  featureIntro: string; docsIntro: string; install: string; installCopy: string; configure: string;
  configureCopy: string; companionCopy: string; roadmap: string; releasePlan: string; spec: string;
  engineeringIntro: string; downloadsIntro: string; compatibility: string; clientTarget: string; serverTarget: string;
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
      'An optional server mod or Paper plugin can add details to Target Info, such as exact trial spawner cooldowns, and lets administrators allow Shulker Access.',
    ],
    featureIntro: 'These features exist in development builds only; none has been published. Inclusion in the first public release depends on its acceptance checks.',
    docsIntro: 'Unified Client contains the QoL and Optimizations components and their shared settings. It works without the optional server companion.',
    install: 'Installation and compatibility',
    installCopy: 'There is no public installer or release JAR yet. Once official builds are published, follow the Minecraft and loader versions listed for the release. Install the client JAR in the client instance’s mods folder; on Fabric, also install its required Fabric API version.',
    configure: 'Find your settings',
    configureCopy: 'Open Unified from Minecraft’s Options screen. Choose a module in the tabs at the top, then use the sidebar to find its features and controls. An optional Mod Menu entry can also open the settings workspace.',
    companionCopy: 'Administrators can add Unified Server separately on a Fabric, NeoForge or Forge dedicated server, or as a Paper plugin. Use /unified status and /unified validate for local checks. In the game, the Unified Server tab of the settings shows the companion’s versions and state; administrators can read its configuration and, with the configuration permission, change it. Remote Shulker Summary is off by default and uses vanilla reach and access rules. It does not consult third-party protection. Enabling a provider can require players to reconnect.',
    roadmap: 'Project roadmap', releasePlan: 'Release plan', spec: 'Read the repository specification',
    engineeringIntro: 'Technical notes grounded in repository evidence. Each article identifies what was measured or tested and links to the original method and results.',
    downloadsIntro: 'Unified is in pre-release development. There are no official downloads yet.',
    compatibility: 'Current development targets',
    clientTarget: 'Minecraft Java Edition 26.1 to 26.4.1 with Fabric, NeoForge or Forge. NeoForge and Forge builds are newer: they start on each of these versions, but most of their feature tests have run on 26.3 only. Builds for Minecraft 1.21 to 1.21.11 are being tested and are not supported yet. On 1.21.2, NeoForge itself only has beta versions, so the Unified build for it is a beta, tested with NeoForge 21.2.1-beta.',
    serverTarget: 'The optional Unified Server is in development as one JAR for Fabric, NeoForge and Paper, with a separate JAR for Forge. Paper is limited to 26.3 for now, and NeoForge and Forge have been tested on real dedicated servers on 26.3 only. Release validation is not complete.',
    changelogIntro: 'Official history begins with the first public release. The repository keeps separate records of development changes.',
    noHistory: 'No official releases yet.', devHistory: 'Development changelogs', history: 'Official feature history',
    sources: 'Original evidence', commits: 'Source commits', creditsIntro: 'Unified is created by Brener Renan Duemes Fregulia. Its original source code is licensed under Apache-2.0.',
    creditsCopy: 'Unified Server for Paper, and the server JAR that includes it, will be distributed under GPL-3.0-only because Paper uses that license. No download contains third-party code. Features inspired by other mods reproduce their behavior, never their code or artwork, and each specification names its inspiration.',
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
      'Um módulo de servidor opcional, como mod ou plugin Paper, pode acrescentar detalhes às Informações do Alvo, como a recarga exata de geradores de desafio, e permite que administradores liberem o Acesso à Caixa de Shulker.',
    ],
    featureIntro: 'Estes recursos existem apenas em versões de desenvolvimento; nenhum foi publicado. A inclusão no primeiro lançamento público depende dos critérios de aceitação.',
    docsIntro: 'O Unified Client inclui os componentes de qualidade de vida e otimizações e suas configurações compartilhadas. Ele funciona sem o módulo opcional do servidor.',
    install: 'Instalação e compatibilidade',
    installCopy: 'Ainda não há instalador nem JAR de lançamento público. Quando houver versões oficiais, siga as versões de Minecraft e do carregador indicadas para o lançamento. Coloque o JAR do cliente na pasta mods da instância; no Fabric, instale também a versão exigida do Fabric API.',
    configure: 'Encontre suas configurações',
    configureCopy: 'Abra o Unified pela tela de opções do Minecraft. Escolha um módulo nas abas do topo e use a barra lateral para encontrar os recursos e seus controles. Uma entrada opcional no Mod Menu também pode abrir as configurações.',
    companionCopy: 'Administradores podem instalar o Unified Server separadamente em um servidor dedicado Fabric, NeoForge ou Forge, ou como plugin Paper. Use /unified status e /unified validate para verificações locais. No jogo, a aba Unified Server das configurações mostra as versões e o estado do Unified Server; administradores podem ler a configuração e, com a permissão de configuração, alterá-la. O resumo remoto de shulker vem desativado e segue as regras de alcance e acesso do jogo base. Ele não consulta proteções de terceiros. Ativar um provedor pode exigir que os jogadores se reconectem.',
    roadmap: 'Roteiro do projeto', releasePlan: 'Plano de lançamento', spec: 'Ler a especificação no repositório',
    engineeringIntro: 'Notas técnicas baseadas em evidências do repositório. Cada artigo identifica o que foi medido ou testado e aponta para o método e os resultados originais.',
    downloadsIntro: 'O Unified está em desenvolvimento pré-lançamento. Ainda não há downloads oficiais.',
    compatibility: 'Alvos atuais de desenvolvimento',
    clientTarget: 'Minecraft Java Edition 26.1 a 26.4.1 com Fabric, NeoForge ou Forge. As versões para NeoForge e Forge são mais recentes: iniciam em cada uma dessas versões do jogo, mas a maior parte dos testes de recursos foi feita apenas na 26.3. As versões para o Minecraft 1.21 a 1.21.11 estão em teste e ainda não são compatíveis. Na 1.21.2, o próprio NeoForge só tem versões beta. Por isso, a versão do Unified para ela é beta, testada com o NeoForge 21.2.1-beta.',
    serverTarget: 'O Unified Server, opcional, está em desenvolvimento como um único JAR para Fabric, NeoForge e Paper, com um JAR separado para Forge. No Paper, ele se limita à 26.3 por enquanto; em NeoForge e Forge, os testes em servidores dedicados reais foram feitos apenas na 26.3. A validação de lançamento não foi concluída.',
    changelogIntro: 'O histórico oficial começa no primeiro lançamento público. O repositório mantém registros separados das alterações em desenvolvimento.',
    noHistory: 'Ainda não há lançamentos oficiais.', devHistory: 'Históricos de desenvolvimento', history: 'Histórico oficial do recurso',
    sources: 'Evidências originais', commits: 'Commits de origem', creditsIntro: 'O Unified é criado por Brener Renan Duemes Fregulia. Seu código-fonte original usa a licença Apache-2.0.',
    creditsCopy: 'O Unified Server para Paper, e o JAR de servidor que o inclui, serão distribuídos sob a GPL-3.0-only porque o Paper usa essa licença. Nenhum download contém código de terceiros. Os recursos inspirados em outros mods reproduzem o comportamento deles, nunca o código ou a arte, e cada especificação cita sua inspiração.',
    identity: 'A identidade geométrica do site foi criada para RM1 e aguarda aprovação visual.',
    missing: 'Página não encontrada', missingCopy: 'Escolha um idioma para voltar ao Unified ou acesse o catálogo de recursos.',
    method: 'Método', findings: 'Resultados', limits: 'Limitações', usage: 'Como usar',
    status: 'Em desenvolvimento, não lançado', footer: 'Este não é um produto oficial do Minecraft. Não é aprovado pela Mojang ou pela Microsoft nem associado a elas.',
  },
};
