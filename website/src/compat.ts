import type { Localized } from './model';

/** 'build': a development build exists. 'beta': the same, but the loader itself offers only beta versions there. */
export type Cell = 'build' | 'beta' | null;
export const platforms = ['Fabric', 'NeoForge', 'Forge', 'Paper'] as const;

// The site's test compares these rows with docs/development/qualification-ledger.json.
const row = (minecraft: string, neoforge: Cell, forge: Cell, paper: Cell) =>
  ({ minecraft, cells: ['build', neoforge, forge, paper] as Cell[] });

export const targets = [
  row('26.4.1', 'beta', 'build', null),
  row('26.4', 'beta', 'build', null),
  row('26.3', 'build', 'build', 'build'),
  row('26.2', 'build', 'build', 'build'),
  row('26.1.2', 'build', 'build', 'build'),
  row('26.1.1', 'beta', 'build', null),
  row('26.1', 'beta', 'build', null),
  row('1.21.11', 'build', 'build', 'build'),
  row('1.21.10', 'build', 'build', 'build'),
  row('1.21.9', 'beta', 'build', null),
  row('1.21.8', 'build', 'build', 'build'),
  row('1.21.7', 'beta', 'build', 'build'),
  row('1.21.6', 'beta', 'build', 'build'),
  row('1.21.5', 'build', 'build', null),
  row('1.21.4', 'build', 'build', 'build'),
  row('1.21.3', 'build', 'build', 'build'),
  row('1.21.2', 'beta', null, null),
  row('1.21.1', 'build', 'build', 'build'),
  row('1.21', 'build', 'build', 'build'),
];

type Limit = { title: string; text: string };

export const limitations: Localized<Limit[]> = {
  'en-US': [
    { title: 'Shulker Access on Fabric before 26.1', text: 'It does not work yet: it refuses every container, in singleplayer and on servers. No item is moved or lost. Inventory Tabs depends on it. The fix is planned before the first release.' },
    { title: 'Shulker Access on Paper', text: 'It works only on Paper 26.3 builds 273, 277 and 278. Every other build refuses it, and the rest of Unified Server keeps working.' },
    { title: 'NeoForge beta versions', text: 'Where the table says “Beta”, NeoForge has published only beta versions for that Minecraft release. Unified is tested with one exact NeoForge beta there.' },
    { title: 'NeoForge and Forge servers', text: 'Unified Server has run on a real dedicated NeoForge or Forge server only on Minecraft 26.3. Shulker Access is not fully tested in multiplayer with these loaders.' },
    { title: 'Paper before 1.21.4', text: 'Target Info does not get the exact trial spawner cooldown there, because Paper does not offer it to plugins.' },
    { title: 'JEI, REI and EMI', text: 'Unified Search works inside JEI on 1.21.1, 1.21.11 and 26.1.2 or later (on Forge, 1.21.1 only) and inside REI on Fabric and NeoForge. On NeoForge 26.2 or later it stays out of REI because of a fault in REI. EMI keeps its own search.' },
    { title: 'Windows', text: 'The automated tests that open the game window have not passed on Windows yet. They run on Linux.' },
  ],
  'pt-BR': [
    { title: 'Acesso à Caixa de Shulker no Fabric antes da 26.1', text: 'Ainda não funciona: o recurso recusa todos os recipientes, no modo um jogador e em servidores. Nenhum item é movido ou perdido. As Abas de Inventário dependem dele. A correção está prevista para antes do primeiro lançamento.' },
    { title: 'Acesso à Caixa de Shulker no Paper', text: 'Funciona apenas nas builds 273, 277 e 278 do Paper 26.3. Todas as outras recusam o recurso, e o restante do Unified Server continua funcionando.' },
    { title: 'Versões beta do NeoForge', text: 'Onde a tabela diz “Beta”, o NeoForge só publicou versões beta para aquela versão do Minecraft. Nela, o Unified é testado com uma única versão beta exata do NeoForge.' },
    { title: 'Servidores NeoForge e Forge', text: 'O Unified Server só foi executado em um servidor dedicado real NeoForge ou Forge no Minecraft 26.3. O Acesso à Caixa de Shulker ainda não foi totalmente testado no multijogador com esses carregadores.' },
    { title: 'Paper antes da 1.21.4', text: 'As Informações do Alvo não recebem a recarga exata dos geradores do desafio, porque o Paper não oferece esse dado a plugins.' },
    { title: 'JEI, REI e EMI', text: 'A Busca Unificada funciona dentro do JEI na 1.21.1, na 1.21.11 e a partir da 26.1.2 (no Forge, só na 1.21.1) e dentro do REI no Fabric e no NeoForge. No NeoForge a partir da 26.2, ela fica fora do REI por causa de uma falha do REI. O EMI mantém a própria busca.' },
    { title: 'Windows', text: 'Os testes automatizados que abrem a janela do jogo ainda não passaram no Windows. Eles são executados no Linux.' },
  ],
};
