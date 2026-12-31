import type { Localized } from './model';

type FeatureCopy = { name: string; summary: string; usage: string; limits?: string };
type Extra = Pick<Feature, 'server' | 'experimental'>;
export type Feature = {
  id: string;
  group: 'qol' | 'optimizations';
  source: string;
  /** What Unified Server changes: 'multiplayer' needs it on servers, 'details' gets more information from it. */
  server?: 'multiplayer' | 'details';
  experimental?: true;
  copy: Localized<FeatureCopy>;
};

const qol = 'docs/qol/specifications/';
const opt = 'docs/optimizations/specifications/';

function feature(id: string, spec: string, en: FeatureCopy, pt: FeatureCopy, extra: Extra = {}): Feature {
  return { id, ...extra, group: spec.startsWith(opt) ? 'optimizations' : 'qol', source: spec, copy: { 'en-US': en, 'pt-BR': pt } };
}

export const features = [
  feature('target_info', qol + 'target-info-v1.md', {
    name: 'Target Info',
    summary: 'Inspect the block or entity under your crosshair.',
    usage: 'Aim at a block or entity with the overlay enabled. Ordinary details come from the client: villager profession and level, horse speed (blocks per second) and jump height (blocks), llama strength, armor, baby mobs, zombie villagers being cured, lectern and jukebox contents; the Entity details setting hides the entity rows. Authoritative placed Shulker Box summaries, exact trial spawner cooldowns, the owners of horses and other tamed animals the client cannot name, furnace, brewing, beehive, comparator and lectern progress, and mob timers (growing up, breeding, love, curing, eggs and scutes, villager restocks) need a server with Unified Server that offers them.',
    limits: 'On Paper before 1.21.4 the exact trial spawner cooldown is not available, because Paper does not offer it to plugins.',
  }, {
    name: 'Informações do Alvo',
    summary: 'Inspecione o bloco ou a entidade na mira.',
    usage: 'Aponte para um bloco ou uma entidade com o painel ativado. Os detalhes comuns vêm do cliente: profissão e nível de aldeões, velocidade (blocos por segundo) e altura de salto (blocos) de cavalos, força de lhamas, armadura, filhotes, aldeões zumbis em cura, e se atris e toca-discos têm algo; a opção Detalhes da entidade oculta as linhas de entidades. O resumo de caixas de shulker colocadas, o tempo exato de recarga de geradores do desafio, o dono de cavalos e outros animais domesticados que o cliente não sabe identificar e o progresso de fornalhas, suportes de poções, colmeias, comparadores e atris e os temporizadores de criaturas (crescimento, procriação, paixão, cura, ovos e escamas, reabastecimentos de aldeões) dependem de um servidor com o Unified Server que os ofereça.',
    limits: 'No Paper antes da 1.21.4, a recarga exata dos geradores do desafio não está disponível, porque o Paper não a oferece a plugins.',
  }, { server: 'details' }),
  feature('food_hud', qol + 'food-hud-v1.md', {
    name: 'Food HUD',
    summary: 'See hunger and saturation information before you eat.',
    usage: 'Hold food to preview recovery on the HUD, or inspect the item tooltip. The health preview is an estimate based on the data the client has.',
  }, {
    name: 'HUD de Comida',
    summary: 'Veja informações de fome e saturação antes de comer.',
    usage: 'Segure um alimento para prever a recuperação no HUD ou consulte a descrição do item. A previsão de vida é uma estimativa baseada nos dados disponíveis no cliente.',
  }),
  feature('chat_heads', qol + 'chat-heads-v1.md', {
    name: 'Chat Heads', summary: 'Show player heads in chat and command suggestions.',
    usage: 'Heads in command suggestions shows a face after each known player name in player arguments. Turn it off to keep heads only in messages. Minecraft supplies the skins. With Chat Heads installed, the external mod draws both.',
  }, {
    name: 'Cabeças no chat', summary: 'Mostra as cabeças dos jogadores no chat e nas sugestões de comandos.',
    usage: 'A opção Cabeças nas sugestões de comandos mostra uma cabeça após o nome de cada jogador conhecido em argumentos de jogador. Desative a opção para manter as cabeças só nas mensagens. O Minecraft fornece as skins. Com o Chat Heads instalado, o mod externo controla as duas exibições.',
  }),
  feature('keyboard_map', qol + 'keymap-v1.md', {
    name: 'Keyboard Map', summary: 'Explore and edit key bindings on a visual keyboard.',
    usage: 'Open the map from the controls interface. Switch between US ANSI and ABNT2, filter by mod or binding state and inspect modifiers. Free keys have no registered binding. Other shortcuts may still apply. Select an action to remap it.',
  }, {
    name: 'Mapa do teclado', summary: 'Explore e edite atalhos em um teclado visual.',
    usage: 'Abra o mapa pela interface de controles. Alterne entre US ANSI e ABNT2, filtre por mod ou estado e inspecione modificadores. Teclas livres não têm atalhos registrados. Outros atalhos ainda podem funcionar. Selecione uma ação para reatribuí-la.',
  }),
  feature('sound_control', qol + 'sound-control-v1.md', {
    name: 'Sound Control', summary: 'Adjust volume or mute individual sound events.',
    usage: 'Find an event in Unified Settings and set its volume or mute it. Sounds that share an event, such as vanilla TNT and creeper explosions, share the rule.',
  }, {
    name: 'Controle de Som', summary: 'Ajuste o volume ou silencie eventos sonoros individuais.',
    usage: 'Localize o evento nas configurações do Unified e ajuste o volume ou silencie-o. Sons do mesmo evento, como as explosões de TNT e de creepers no jogo base, compartilham a regra.',
  }),
  feature('shulker_preview', qol + 'shulker-preview-v1.md', {
    name: 'Shulker Preview', summary: 'Preview a Shulker Box item and its capacity as you browse inventory.',
    usage: 'Hover over the box item and hold Shift for the grid preview. With an inventory search active and nested search enabled, the preview shows the grid automatically. Yellow marks matching items and turquoise marks containers with matches. Both capacity bars still describe the entire box. Placed boxes use Target Info instead.',
  }, {
    name: 'Prévia de Shulker', summary: 'Veja o conteúdo e a capacidade de uma caixa de shulker no inventário.',
    usage: 'Passe o cursor sobre a caixa e segure Shift para ver a grade. Durante uma busca que inclui recipientes, a prévia mostra a grade automaticamente. Amarelo indica os itens encontrados e turquesa indica recipientes com resultados. As duas barras continuam mostrando a capacidade da caixa inteira. Para caixas colocadas, use Informações do Alvo.',
  }),
  feature('zoom', qol + 'zoom-v1.md', {
    name: 'Zoom', summary: 'Bring distant details closer with adjustable camera zoom.',
    usage: 'Hold the zoom key (Z by default) and scroll to adjust magnification. The binding can be changed in Minecraft Controls.',
  }, {
    name: 'Zoom', summary: 'Aproxime detalhes distantes com zoom de câmera ajustável.',
    usage: 'Segure a tecla de zoom (Z por padrão) e role a roda para ajustar a ampliação. O atalho pode ser alterado nos controles do Minecraft.',
  }),
  feature('shulker_access', qol + 'shulker-access-v1.md', {
    name: 'Shulker Access', summary: 'Use a Shulker Box without placing it, while it stays in your inventory or in an open container.',
    limits: 'It does not work yet on Fabric before Minecraft 26.1: every container is refused there, and no item is moved or lost. On Paper it works only on 26.3 builds 273, 277 and 278. Multiplayer with NeoForge or Forge is not fully tested yet. Dropping items straight from a box is not available. Storage changed by some mods, such as Lithium after a hopper touched the container, stays read-only.',
    usage: 'Point at a box item: Alt + wheel selects an item, Alt + click takes it, and a middle-click opens a floating panel for boxes in your inventory. Every change is made and checked by the server. It works in singleplayer for the world’s owner, and on servers whose administrators turn it on in Unified Server.',
  }, {
    name: 'Acesso à Caixa de Shulker', summary: 'Use uma caixa de shulker sem colocá-la no chão, no seu inventário ou em um recipiente aberto.',
    limits: 'Ainda não funciona no Fabric antes do Minecraft 26.1: todos os recipientes são recusados, e nenhum item é movido ou perdido. No Paper, funciona apenas nas builds 273, 277 e 278 da 26.3. O multijogador com NeoForge ou Forge ainda não foi totalmente testado. Não é possível largar itens direto de uma caixa. Armazenamentos alterados por alguns mods, como o Lithium depois que um funil toca o recipiente, ficam somente para leitura.',
    usage: 'Aponte para o item da caixa: Alt + roda seleciona um item, Alt + clique o pega e o clique do meio abre um painel flutuante para caixas do seu inventário. Cada mudança é feita e conferida pelo servidor. Funciona no modo um jogador para o dono do mundo e em servidores cujos administradores ativem o recurso no Unified Server.',
  }, { server: 'multiplayer' }),
  feature('container_access', qol + 'container-access-v1.md', {
    name: 'Container Access', summary: 'Open a chest by clicking the sign or item frame attached to it.',
    usage: 'Right-click a sign or item frame attached to a chest, barrel, Ender Chest or Shulker Box to open the container. Sneak and right-click to edit the sign or turn the framed item. Dyes, ink and honeycomb still work on signs. The server decides what you may open. On servers with sign shops, sneak to use the sign or turn off wall signs in the settings. The idea comes from the ClickThrough mod.',
  }, {
    name: 'Acesso a Recipientes', summary: 'Abra um baú clicando na placa ou moldura presa a ele.',
    usage: 'Clique com o botão direito em uma placa ou moldura presa a um baú, barril, baú de Ender ou caixa de shulker para abrir o recipiente. Agache e clique para editar a placa ou girar o item da moldura. Corantes, bolsas de tinta e favos continuam funcionando nas placas. O servidor decide o que você pode abrir. Em servidores com lojas em placas, agache para usar a placa ou desative as placas de parede nas configurações. A ideia vem do mod ClickThrough.',
  }),
  feature('light_overlay', qol + 'light-overlay-v1.md', {
    name: 'Light Overlay', summary: 'See light levels as numbers on the surfaces around you.',
    usage: 'Choose a key for Light Overlay in Controls or the Keyboard Map (it has none at first) and press it to show or hide the numbers. Block light is yellow and shown by default; sky light is blue and optional. You can change the range. An optional frame marks dark surfaces where monsters may be able to spawn: it is an estimate, because the server also applies its own rules.',
  }, {
    name: 'Níveis de Luz', summary: 'Veja os níveis de luz como números nas superfícies ao seu redor.',
    usage: 'Escolha uma tecla para Níveis de Luz nos Controles ou no Mapa do teclado (ela começa sem tecla) e pressione-a para mostrar ou ocultar os números. A luz de blocos é amarela e aparece por padrão; a luz do céu é azul e opcional. Você pode mudar o alcance. Um contorno opcional marca superfícies escuras onde monstros talvez possam surgir: é uma estimativa, porque o servidor também aplica as próprias regras.',
  }),
  feature('inventory_tabs', qol + 'inventory-tabs-v1.md', {
    name: 'Inventory Tabs', summary: 'Switch between an open container and the Shulker Boxes stored in it.',
    limits: 'It has the limits of Shulker Access, so it does not work yet on Fabric before Minecraft 26.1.',
    usage: 'Turn on Enable experimental features on the Unified Settings home page. Open a chest, barrel or Ender Chest that holds Shulker Boxes: the first tab is the container and the others are its boxes. Selecting a box shows its contents in place of the container’s grid. Escape or the first tab returns to the container. Tabs appear only where Shulker Access is available.',
  }, {
    name: 'Abas de Inventário', summary: 'Alterne entre o recipiente aberto e as caixas de shulker guardadas nele.',
    limits: 'Tem os mesmos limites do Acesso à Caixa de Shulker. Por isso, ainda não funciona no Fabric antes do Minecraft 26.1.',
    usage: 'Ative Habilitar funcionalidades experimentais na página inicial das configurações do Unified. Abra um baú, barril ou baú de Ender que contenha caixas de shulker: a primeira aba é o recipiente e as outras são as caixas. Selecionar uma caixa mostra o conteúdo dela no lugar da grade do recipiente. Esc ou a primeira aba volta ao recipiente. As abas aparecem só onde o Acesso à Caixa de Shulker está disponível.',
  }, { server: 'multiplayer', experimental: true }),
  feature('mouse_tweaks', qol + 'mouse-tweaks-v1.md', {
    name: 'Inventory Mouse Tweaks', summary: 'Move stacks using drag and scroll gestures.',
    usage: 'Use supported gestures in inventory screens. Transfers use vanilla clicks and follow server authority.',
  }, {
    name: 'Ajustes do Mouse no Inventário', summary: 'Mova pilhas arrastando ou rolando a roda do mouse.',
    usage: 'Use os gestos compatíveis nas telas de inventário. As transferências usam cliques do jogo base e respeitam a autoridade do servidor.',
  }),
  feature('inventory_search', qol + 'inventory-search-v1.md', {
    name: 'Inventory Search', summary: 'Highlight matching slots, including items inside containers.',
    usage: 'Type in the inventory search field. Name, alias, identifier and #tag queries highlight matches visually. Hover over the item count for a breakdown. The ≥ sign means the count is a lower bound. You can turn off searching inside Shulker Boxes and bundles.',
  }, {
    name: 'Busca no Inventário', summary: 'Destaque espaços correspondentes, inclusive itens dentro de recipientes.',
    usage: 'Digite no campo de busca do inventário. Consultas por nome, apelido, identificador ou #tag destacam as correspondências. Passe o cursor sobre a quantidade de itens para ver os detalhes. O sinal ≥ indica a quantidade mínima confirmada. Você pode desativar a busca dentro de caixas de shulker e trouxas.',
  }),
  feature('enhanced_statistics', qol + 'enhanced-statistics-v1.md', {
    name: 'Enhanced Statistics', summary: 'Search and sort the statistics Minecraft already records.',
    usage: 'Open the statistics screen to filter counters and see exact totals with localized units.',
  }, {
    name: 'Estatísticas Avançadas', summary: 'Pesquise e ordene as estatísticas que o Minecraft já registra.',
    usage: 'Abra a tela de estatísticas para filtrar contadores e consultar totais exatos com unidades localizadas.',
  }),
  feature('enhanced_debug', qol + 'enhanced-debug-v1.md', {
    name: 'Enhanced Debug', summary: 'Color the F3 debug screen and add Unified debug metrics.',
    usage: 'Press F3 + F6 and click the swatch beside an entry to pick its color. Before Minecraft 1.21.9 that screen does not exist, so the colors are in Unified Settings. Configure Unified debug metrics, such as the mobs in the targeted block and the Food HUD food and saturation line, in the Enhanced Statistics settings. In multiplayer, counts include only entities the client tracks.',
  }, {
    name: 'Depuração Avançada', summary: 'Personalize as cores da tela de depuração (F3) e adicione métricas de depuração do Unified.',
    usage: 'Pressione F3 + F6 e clique na amostra ao lado de uma entrada para escolher sua cor. Antes do Minecraft 1.21.9 essa tela não existe, e as cores ficam nas configurações do Unified. Configure as métricas de depuração do Unified, como as criaturas no bloco em foco e a fome e saturação do HUD de Comida, nos ajustes das Estatísticas Avançadas. No multijogador, as contagens incluem só as entidades que o cliente acompanha.',
  }),
  feature('effect_hud', qol + 'effect-hud-v1.md', {
    name: 'Effect HUD', summary: 'Read effect duration and level on the vanilla status panels.',
    usage: 'Configure the duration bar and level separately. Levels can use Roman or Arabic numerals.',
  }, {
    name: 'HUD de Efeitos', summary: 'Veja a duração e o nível nos painéis de efeitos do jogo base.',
    usage: 'Configure a barra de duração e o nível separadamente. Os níveis podem usar algarismos romanos ou arábicos.',
  }),
  feature('armor_hud', qol + 'armor-hud-v1.md', {
    name: 'Armor HUD', summary: 'Keep equipped armor visible beside the hotbar.',
    usage: 'Four equipment slots appear next to the offhand slot. Numeric durability is optional.',
  }, {
    name: 'HUD de Armadura', summary: 'Mantenha a armadura equipada visível ao lado da barra rápida.',
    usage: 'Quatro espaços de equipamento aparecem ao lado da mão secundária. A durabilidade numérica é opcional.',
  }),
  feature('enhanced_item_tooltip', qol + 'enhanced-item-tooltip-v1.md', {
    name: 'Enhanced Item Tooltip', summary: 'Check durability and enchantment limits in item tooltips.',
    usage: 'Hover over an item to see configured details such as current and maximum enchantment levels and attack damage adjusted for enchantments.',
  }, {
    name: 'Informações Avançadas de Itens', summary: 'Consulte durabilidade e limites de encantamentos nas descrições dos itens.',
    usage: 'Passe o cursor sobre o item para ver detalhes configurados, como nível atual e máximo dos encantamentos e dano de ataque ajustado pelos encantamentos.',
  }),
  feature('unified_search', qol + 'unified-search-v1.md', {
    name: 'Unified Search', summary: 'Find items by localized names, English names and aliases.',
    usage: 'Use the creative inventory or recipe book search. Typo tolerance is a fallback when strict matching finds nothing. The same matching applies inside JEI and REI where the integration is available.',
    limits: 'Inside JEI it works on Minecraft 1.21.1, 1.21.11 and 26.1.2 or later; on Forge, on 1.21.1 only. Inside REI it works on Fabric and NeoForge, except on NeoForge 26.2 or later: Unified stays out of REI there because of a fault in REI. EMI keeps its own search.',
  }, {
    name: 'Busca Unificada', summary: 'Encontre itens pelo nome localizado, pelo nome em inglês e por apelidos.',
    usage: 'Use a busca do inventário criativo ou do livro de receitas. A tolerância a erros de digitação entra quando a busca estrita não encontra resultados. A mesma busca vale dentro do JEI e do REI onde a integração está disponível.',
    limits: 'No JEI, funciona no Minecraft 1.21.1, no 1.21.11 e a partir do 26.1.2; no Forge, só no 1.21.1. No REI, funciona no Fabric e no NeoForge, exceto no NeoForge a partir da 26.2: ali o Unified fica fora do REI por causa de uma falha do REI. O EMI mantém a própria busca.',
  }),
  feature('fast_ip_ping', opt + 'fast-ip-ping-v1.md', {
    name: 'Fast IP Ping', summary: 'Skip reverse DNS for server-list pings to non-public literal IPs.',
    usage: 'Use a non-public IP literal as the server-list address. Hostnames, public IPs and joining retain their normal path.',
  }, {
    name: 'Fast IP Ping', summary: 'Evita DNS reverso na lista de servidores para endereços IP literais não públicos.',
    usage: 'Use um IP literal não público como endereço na lista. Nomes de host, IPs públicos e a conexão ao servidor seguem o fluxo normal.',
  }),
  feature('fast_quit', opt + 'fastquit-v1.md', {
    name: 'FastQuit', summary: 'Return to the menu while a singleplayer world finishes saving.',
    usage: 'Exit a singleplayer world normally. Reopening the same world still waits for the save to finish.',
  }, {
    name: 'FastQuit', summary: 'Volte ao menu enquanto o mundo de um jogador termina de salvar.',
    usage: 'Saia normalmente do mundo de um jogador. Para reabrir o mesmo mundo, é preciso aguardar a conclusão do salvamento.',
  }),
] satisfies Feature[];
