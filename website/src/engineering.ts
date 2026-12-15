import type { Localized } from './model';

type ArticleCopy = {
  title: string;
  summary: string;
  method: string;
  findings: string[];
  limits: string;
};

export type Article = {
  id: string;
  evidence: Evidence[];
  commits: string[];
  records: string[];
  copy: Localized<ArticleCopy>;
};

export const evidenceLabels = {
  serialization: { 'en-US': 'Serialization measurement', 'pt-BR': 'Medição de serialização' },
  theory: { 'en-US': 'Theoretical analysis', 'pt-BR': 'Análise teórica' },
  functional: { 'en-US': 'Functional evidence', 'pt-BR': 'Evidência funcional' },
  performance: { 'en-US': 'Measured performance', 'pt-BR': 'Desempenho medido' },
  artifact: { 'en-US': 'Artifact inspection', 'pt-BR': 'Inspeção de artefatos' },
  expectation: { 'en-US': 'Unverified expectation', 'pt-BR': 'Expectativa não verificada' },
} satisfies Record<string, Localized<string>>;
type Evidence = keyof typeof evidenceLabels;

export const articles: Article[] = [
  {
    id: 'revision-caching',
    evidence: ['serialization', 'theory'],
    commits: ['6263c86', '55bdc8e'],
    records: ['docs/engineering/sc8-revision-caching.md', 'docs/architecture/unified-server-companion.md#144-revisions-and-payload-size-byte-counts-no-timing'],
    copy: {
      'en-US': {
        title: 'Revision caching on the wire',
        summary: 'A byte count for rechecking a targeted Shulker Box with Protocol V1.',
        method: 'The production codec encoded QUERY and RESULT frames for one block target and three summaries with short, typical and long item IDs. The baseline used the same frames without a revision. Minecraft 26.3, Protocol 0.1.0-SNAPSHOT, JDK 25.',
        findings: ['Serialization: a typical round trip used 114 B without a revision, 84 B when unchanged with a revision, and 130 B when changed. The short and long baselines used 108 B and 168 B. Both unchanged revisioned responses used 84 B.', 'Theoretical break-even: 34.8% unchanged for typical IDs, 40.0% for short IDs and 16.0% for long IDs.'],
        limits: 'The test counts serialized bytes. It measures neither timing nor CPU use, and how often boxes stay unchanged in play is unknown.',
      },
      'pt-BR': {
        title: 'Cache de revisões no protocolo',
        summary: 'Uma contagem de bytes ao consultar novamente uma caixa de shulker com o Protocolo V1.',
        method: 'O codec de produção codificou quadros QUERY e RESULT para um bloco e três resumos com IDs curtos, típicos e longos. A referência usou os mesmos quadros sem revisão. Minecraft 26.3, protocolo 0.1.0-SNAPSHOT, JDK 25.',
        findings: ['Serialização: uma ida e volta típica usou 114 B sem revisão, 84 B sem alteração com revisão e 130 B com alteração. As referências curta e longa usaram 108 B e 168 B. Ambas as respostas com revisão e sem alteração usaram 84 B.', 'Ponto de equilíbrio teórico: 34,8% de consultas sem alteração para IDs típicos, 40,0% para curtos e 16,0% para longos.'],
        limits: 'O teste conta bytes serializados. Não mede tempo ou uso de CPU, e a frequência com que as caixas permanecem inalteradas durante o jogo é desconhecida.',
      },
    },
  },
  {
    id: 'target-info-queries',
    evidence: ['functional', 'theory'],
    commits: ['2cf5398'],
    records: ['docs/engineering/target-info-query-discipline.md', 'docs/discovery/target-info-provider-discovery-ti-d2.md#6-network-efficiency', 'docs/qa/pending-manual-tests.md#integrated-server-data-and-shulker-summary-sc8--high-priority'],
    copy: {
      'en-US': {
        title: 'When Target Info queries the server',
        summary: 'The overlay filters targets before dispatching companion requests.',
        method: 'Development game tests counted QUERY frames separately from HELLO in one 60-tick window per scene on an integrated server (CachyOS, 30 FPS cap). Unit tests used a fake transport and clock.',
        findings: ['Functional: ordinary blocks, a pig, an idle spawner and hidden overlays produced zero queries in the tested scenes. A cooling trial spawner produced 1 and a filled Shulker Box produced 3 in 3 seconds.', 'Functional: only requests accepted by the transport enter the pending tracker. Estimated payloads and refresh rules for future providers are theoretical.'],
        limits: 'These are short functional windows. The PO separately confirmed Shulker Summary on a real Paper server after SC8.1. The broader remote regression and network counts remain pending.',
      },
      'pt-BR': {
        title: 'Quando Informações do Alvo consulta o servidor',
        summary: 'O painel filtra os alvos antes de enviar solicitações ao Unified Server.',
        method: 'Testes de jogo contaram quadros QUERY separadamente de HELLO em uma janela de 60 ticks por cena no servidor integrado (CachyOS, limite de 30 FPS). Testes unitários usaram transporte e relógio simulados.',
        findings: ['Funcional: blocos comuns, um porco, um gerador inativo e painéis ocultos geraram zero consultas nas cenas testadas. Um gerador de desafio em recarga gerou 1 e uma caixa de shulker cheia gerou 3 em 3 segundos.', 'Funcional: só solicitações aceitas pelo transporte ficam pendentes. As estimativas de tamanho e as regras de atualização de futuros provedores são teóricas.'],
        limits: 'São janelas curtas de teste funcional. O PO confirmou separadamente o resumo de shulker em um servidor Paper real após SC8.1. A regressão remota completa e as contagens de rede continuam pendentes.',
      },
    },
  },
  {
    id: 'java-migration',
    evidence: ['performance', 'functional', 'artifact'],
    commits: ['ff23128', 'c00e930', 'a8a395b', '4bfa11d', 'ec14f71', '9a7cf45', 'a98b3f2'],
    records: ['docs/engineering/kotlin-to-java-migration.md', 'docs/benchmarks/b1-kotlin-free-comparison.md', 'docs/discovery/unified-consolidation-java-rust.md#21-r21-implementation-record-optimizations-in-java'],
    copy: {
      'en-US': {
        title: 'From Kotlin to Java',
        summary: 'What B1 measured after removing Fabric Language Kotlin.',
        method: 'B1 used bench.py 1.2.0 and world-v1 on CachyOS, Ryzen 7 5700X, RX 9070, 32 GB and OpenJDK 25.0.5.1 (4 GB heap). Ten configurations used one cold and three warm runs each at 30 FPS, including Fabric API alone and R2.3 with FLK.',
        findings: ['Measured: R2.3 with FLK to R2.4 without FLK saved 30 ms at mods_resolved (confirmed, 35 ms at the separate checkpoint) and 98 ms at world.ready (possible, within noise).', 'Artifact inspection: the Unified classes were byte-identical between R2.3 and R2.4. The dependency changed. JAR size went from 880,926 B in R2.2 to 834,677 B in R2.4.'],
        limits: 'The implementation records make no performance claim for the Java rewrite itself. Unlimited-FPS samples were interrupted (n = 1–2 per comparison) and inconclusive.',
      },
      'pt-BR': {
        title: 'De Kotlin para Java',
        summary: 'O que B1 mediu após remover Fabric Language Kotlin.',
        method: 'B1 usou bench.py 1.2.0 e world-v1 no CachyOS com Ryzen 7 5700X, RX 9070, 32 GB e OpenJDK 25.0.5.1 (heap de 4 GB). Dez configurações tiveram uma execução fria e três aquecidas a 30 FPS, incluindo Fabric API isolado e R2.3 com FLK.',
        findings: ['Medido: de R2.3 com FLK para R2.4 sem FLK, mods_resolved caiu 30 ms (confirmado, 35 ms na verificação separada) e world.ready caiu 98 ms (possível, dentro do ruído).', 'Inspeção: as classes do Unified eram idênticas byte a byte entre R2.3 e R2.4. A dependência mudou. O JAR passou de 880.926 B em R2.2 para 834.677 B em R2.4.'],
        limits: 'Os registros da implementação não atribuem ganho de desempenho à reescrita em Java. As amostras sem limite de FPS foram interrompidas (n = 1–2 por comparação) e são inconclusivas.',
      },
    },
  },
  {
    id: 'search-internals',
    evidence: ['functional', 'theory', 'expectation'],
    commits: ['5d4a867'],
    records: ['docs/engineering/search-normalization-and-matching.md', 'docs/discovery/unified-search-item-discovery.md#9-unicode-normalization-experiment-e1', 'docs/qol/specifications/unified-search-v1.md'],
    copy: {
      'en-US': {
        title: 'Search across languages and typos',
        summary: 'How Unified folds accents and handles transposed letters.',
        method: 'E1 compared Unicode rules for 1,658 item names in 17 Minecraft 26.3 languages. E2 compared four fuzzy policies on 27 Portuguese and English queries against strict substring matching. E3 checked five official pt_BR files for historical names.',
        findings: ['Functional: Hindi name collisions went from 8 to 0 when folding was limited to combining-diacritics blocks. Japanese and Thai samples were preserved.', 'Functional: conservative Optimal String Alignment found the tested adjacent transpositions. Fuzzy matching runs only if strict matching finds nothing.'],
        limits: 'There is no timing measurement. Cost and index-build expectations are theoretical and the corpus does not establish correctness for every language.',
      },
      'pt-BR': {
        title: 'Busca entre idiomas e erros de digitação',
        summary: 'Como o Unified normaliza acentos e lida com letras trocadas de posição.',
        method: 'E1 comparou regras Unicode em 1.658 nomes de itens em 17 idiomas do Minecraft 26.3. E2 comparou quatro regras de aproximação em 27 consultas em português e inglês com a busca estrita por trecho. E3 verificou nomes históricos em cinco arquivos oficiais pt_BR.',
        findings: ['Funcional: as colisões entre nomes em hindi caíram de 8 para 0 quando a normalização foi limitada aos blocos de diacríticos combinantes. As amostras em japonês e tailandês foram preservadas.', 'Funcional: o alinhamento ótimo de strings conservador encontrou as trocas adjacentes testadas. A busca aproximada só roda quando a busca estrita não encontra resultados.'],
        limits: 'Nenhum tempo foi medido. O custo e a construção do índice são estimativas teóricas, e o corpus não garante correção para todos os idiomas.',
      },
    },
  },
  {
    id: 'companion-safeguards',
    evidence: ['performance', 'functional'],
    commits: ['693fe53', '93ace12', 'e1e97e3', '0f7f7cd'],
    records: ['docs/engineering/companion-network-safeguards.md', 'docs/architecture/unified-server-companion.md#9-sc3-validation-fabric-2026-12-03', 'docs/benchmarks/unified-server-paper-sc4-1.md'],
    copy: {
      'en-US': {
        title: 'Companion safeguards under load',
        summary: 'Session and budget checks run before decoding a request.',
        method: 'SC3 and SC3.1 injected frames at 20 TPS in 300-tick phases, one run per phase, on Windows 11 (Ryzen 7 5700X, 32 GB, Temurin 25.0.5.1, 2 GB heap, G1). SC4.1 used offline Paper world proxies.',
        findings: ['Measured under simulated overload (100 × 8 queries per tick): mean / p99 / maximum changed from 496 / 1,016 / 2,527 µs to 91 / 390 / 792 µs after SC3.1. Allocation went from 1,526 B to 60 B per frame.', 'Functional: the shared endpoint produced identical response counts in the tested malformed-frame, repeated HELLO and reconnect scenarios across adapters.'],
        limits: 'Network reads and dispatch are outside the injected benchmark. Paper per-query costs are not comparable to Fabric because the offline adapter uses a proxied world. The real-network flood was never measured.',
      },
      'pt-BR': {
        title: 'Proteções do módulo do servidor sob carga',
        summary: 'A sessão e os limites são verificados antes de decodificar uma solicitação.',
        method: 'SC3 e SC3.1 injetaram quadros a 20 TPS em fases de 300 ticks, uma execução por fase, no Windows 11 (Ryzen 7 5700X, 32 GB, Temurin 25.0.5.1, heap de 2 GB, G1). SC4.1 usou proxies de mundo do Paper em um teste offline.',
        findings: ['Medido sob sobrecarga simulada (100 × 8 consultas por tick): média, p99 e máximo passaram de 496 / 1.016 / 2.527 µs para 91 / 390 / 792 µs após SC3.1. A alocação caiu de 1.526 B para 60 B por quadro.', 'Funcional: o endpoint compartilhado produziu as mesmas contagens de respostas nos cenários testados de quadros inválidos, HELLO repetido e reconexões.'],
        limits: 'Leitura de rede e despacho ficaram fora da medição por injeção. Os custos por consulta no Paper não são comparáveis aos do Fabric, pois o adaptador offline usa um mundo simulado por proxy. A sobrecarga em rede real nunca foi medida.',
      },
    },
  },
  {
    id: 'packaging',
    evidence: ['functional', 'artifact'],
    commits: ['9a127f4', '55bdc8e'],
    records: ['docs/engineering/packaging-and-distribution.md', 'docs/development/packaging-guard.md', 'docs/discovery/universal-jar-feasibility.md'],
    copy: {
      'en-US': {
        title: 'What goes into a Unified JAR',
        summary: 'An executable contract checks the contents of distributed artifacts.',
        method: 'verifyDist checks collected archives, and verifyDistNegative changes one rule at a time and requires rejection. Runtime tests load the production JARs on Fabric.',
        findings: ['Functional: the guard checks expected descriptors and nested libraries, and excludes test classes and client code from server artifacts. Negative scenarios grew from 20 at R1a to 36 at FR1.1.', 'Artifact inspection: the SC8 client and Fabric companion shared byte-identical nested libraries of 9,915 B for server-common and 128,697 B for the protocol.'],
        limits: 'Archive checks establish structure. Game tests check applied Mixins. Universal distribution still depends on R4 validation.',
      },
      'pt-BR': {
        title: 'O que entra em um JAR do Unified',
        summary: 'Um contrato executável verifica o conteúdo dos artefatos distribuídos.',
        method: 'verifyDist verifica os arquivos coletados, e verifyDistNegative altera uma regra por vez e exige rejeição. Os testes de execução carregam os JARs de produção no Fabric.',
        findings: ['Funcional: a verificação confere descritores e bibliotecas aninhadas esperadas e exclui classes de teste e código de cliente dos artefatos de servidor. Os cenários negativos passaram de 20 em R1a para 36 em FR1.1.', 'Inspeção: o cliente e o complemento Fabric de SC8 compartilhavam bibliotecas aninhadas idênticas, de 9.915 B para server-common e 128.697 B para o protocolo.'],
        limits: 'A inspeção verifica a estrutura dos arquivos. Testes de jogo verificam a aplicação de Mixins. A distribuição universal ainda depende da validação de R4.',
      },
    },
  },
  {
    id: 'benchmark-methodology',
    evidence: ['performance', 'expectation'],
    commits: ['a98b3f2', '93ace12', '0f7f7cd'],
    records: ['docs/engineering/benchmark-practice.md', 'docs/benchmarks/methodology.md', 'docs/benchmarks/b0-mobile-reference-baseline.md', 'docs/benchmarks/b1-kotlin-free-comparison.md'],
    copy: {
      'en-US': {
        title: 'Benchmark practice and inconclusive runs',
        summary: 'How the project records conditions, limitations and negative results.',
        method: 'The harness records one value per run for a workload and appends raw CSV measurements. A difference above twice its standard error is a signal. Confirmation requires an independent comparison.',
        findings: ['Historical: the desktop baseline and B1 recorded 48 runs and 7,472 measurements. The mobile B0 baseline recorded CPU temperatures of 88–92 °C at run end.', 'An outage stopped the unlimited-FPS stage after 7 of 25 runs. Per-frame results remained inconclusive (n = 1–2 with inconsistent direction).'],
        limits: 'Benchmark campaigns are suspended. Native speedups remain unverified expectations. Hardware, workload definitions and raw data are in the historical reports.',
      },
      'pt-BR': {
        title: 'Prática de benchmarks e resultados inconclusivos',
        summary: 'Como o projeto registra condições, limitações e resultados negativos.',
        method: 'A ferramenta registra um valor por execução da carga e acrescenta medições brutas ao CSV. Uma diferença acima de duas vezes o erro padrão é um sinal. A confirmação exige comparação independente.',
        findings: ['Histórico: a referência de desktop e B1 registraram 48 execuções e 7.472 medições. A referência móvel B0 registrou temperaturas de CPU de 88–92 °C ao fim das execuções.', 'Uma queda de energia interrompeu a etapa sem limite de FPS após 7 de 25 execuções. Os resultados por quadro ficaram inconclusivos (n = 1–2, com direção inconsistente).'],
        limits: 'As campanhas de benchmark estão suspensas. Ganhos com código nativo continuam como expectativas não verificadas. Hardware, cargas e dados brutos constam nos relatórios históricos.',
      },
    },
  },
];
