<script lang="ts">
  import { limitations, platforms, targets } from './compat';
  import { articles, evidenceLabels, type Article } from './engineering';
  import { features, type Feature } from './features';
  import { messages, sections, type Section } from './messages';
  import { base, commitLink, featureChanges, locales, releases, repository, route, source, type Locale } from './model';

  type Props = { locale: Locale; section?: Section; feature?: Feature; article?: Article; missing?: boolean };
  let { locale, section, feature, article, missing }: Props = $props();
  const t = $derived(messages[locale]);
  const path = $derived(feature ? 'features/' + feature.id : article ? 'engineering/' + article.id : section);
  const title = $derived(missing ? t.missing : feature?.copy[locale].name ?? article?.copy[locale].title ?? (section ? t.nav[section] : ''));
  const logo = base + 'brand/unified.svg';
  const highlight = ['target_info', 'unified_search', 'fast_quit'];
  const cellText = $derived({ build: t.cellBuild, beta: t.cellBeta });
  const serverText = $derived({ multiplayer: t.needsServer, details: t.betterWithServer });
</script>

<svelte:head>
  <title>{title ? title + ' · Unified' : 'Unified · Minecraft Java Edition'}</title>
  <meta name="description" content={feature?.copy[locale].summary ?? article?.copy[locale].summary ?? t.pitch}>
  {#if !missing}
    {#each locales as language}
      <link rel="alternate" hreflang={language} href={route(language, path)}>
    {/each}
    <link rel="alternate" hreflang="x-default" href={route('en-US', path)}>
  {/if}
</svelte:head>

<a class="skip" href="#main">{t.skip}</a>
<header class="site-header">
  <div class="shell header-inner">
    <a class="brand" href={route(locale)} aria-label={'Unified · ' + t.home}>
      <img src={logo} width="34" height="34" alt="">
      <span>Unified</span>
    </a>
    <nav aria-label={t.overview}>
      {#each sections.slice(0, 4) as item}
        <a href={route(locale, item)} aria-current={section === item && !feature && !article ? 'page' : undefined}>{t.nav[item]}</a>
      {/each}
    </nav>
    <nav class="languages" aria-label={t.language}>
      {#each locales as language}
        <a href={route(language, missing ? undefined : path)} data-language hreflang={language} lang={language}
          aria-label={language === 'en-US' ? 'EN · English' : 'PT · Português (Brasil)'}
          aria-current={locale === language && !missing ? 'true' : undefined}>{language === 'en-US' ? 'EN' : 'PT'}</a>
      {/each}
    </nav>
  </div>
</header>

<main id="main" tabindex="-1">
  {#if !section && !missing}
    <section class="hero">
      <div class="shell hero-inner">
        <div class="hero-copy">
          <p class="eyebrow"><span class="status-dot"></span>{t.prerelease}</p>
          <h1>{t.tagline}</h1>
          <p class="lede">{t.pitch}</p>
          <div class="actions">
            <a class="button primary" href={route(locale, 'features')}>{t.explore}<span aria-hidden="true">→</span></a>
            <a class="button secondary" href={repository}>{t.source}<span aria-hidden="true">↗</span></a>
          </div>
        </div>
        <div class="hero-art" aria-hidden="true">
          <div class="diagram">
            <i></i><i></i><i></i><i></i>
            <img src={logo} width="192" height="192" alt="">
          </div>
        </div>
      </div>
    </section>
    <section class="shell collection">
      <h2>{t.overview}</h2>
      <div class="cards projects">
        {#each t.products as product, index}
          <a class="card project" href={route(locale, index === 2 ? 'docs' : 'features') + (index === 2 ? '#companion' : index === 1 ? '#optimizations' : '#qol')}>
            <span class="project-icon" aria-hidden="true">{['◇', '↯', '▤'][index]}</span>
            <h3>{product}</h3>
            <span class="tag">{t.productTags[index]}</span>
            <p>{t.productCopy[index]}</p>
            <span class="arrow" aria-hidden="true">→</span>
          </a>
        {/each}
      </div>
      <p class="more"><a href={route(locale, 'docs') + '#choose'}>{t.choose} →</a> <a href={route(locale, 'downloads') + '#compatibility'}>{t.seeCompatibility} →</a></p>
    </section>
    <section class="shell collection highlights">
      <h2>{t.nav.features}</h2>
      <div class="cards">
        {#each features.filter(item => highlight.includes(item.id)) as item}
          <a class="card" href={route(locale, 'features/' + item.id)}>
            <h3>{item.copy[locale].name}</h3>
            <p>{item.copy[locale].summary}</p>
            <span class="arrow" aria-hidden="true">→</span>
          </a>
        {/each}
      </div>
    </section>
  {:else}
    <div class="shell page">
      <nav class="breadcrumbs" aria-label={t.breadcrumb}>
        <a href={route(locale)}>{t.home}</a>
        {#if section && (feature || article)}<span aria-hidden="true">/</span><a href={route(locale, section)}>{t.nav[section]}</a>{/if}
      </nav>
      <h1>{title}</h1>
      {#if missing}
        <p class="lede">{t.missingCopy}</p>
        <a class="button primary" href={route(locale, 'features')}>{t.explore}</a>
      {:else if feature}
        {@const history = featureChanges.filter(change => change.featureId === feature.id)}
        <p class="lede">{feature.copy[locale].summary}</p>
        <div class="feature-meta"><span>{t.products[feature.group === 'qol' ? 0 : 1]}</span><span>{feature.server ? serverText[feature.server] : t.clientOnly}</span>{#if feature.experimental}<span>{t.experimental}</span>{/if}<span>{t.status}</span><code>{feature.id}</code></div>
        <section class="prose">
          <h2>{t.usage}</h2>
          <p>{feature.copy[locale].usage}</p>
          {#if feature.copy[locale].limits}<h2>{t.limits}</h2><p>{feature.copy[locale].limits}</p>{/if}
          <p><a href={route(locale, 'downloads') + '#compatibility'}>{t.seeCompatibility} →</a></p>
          <p><a href={source(feature.source)}>{t.spec} ↗</a></p>
          <h2>{t.history}</h2>
          {#if history.length}
            <ul>
              {#each history as change}
                <li><strong>{change.release.version}</strong> · {change.description[locale]}
                  {#each change.commits as hash}<a href={commitLink(hash)}><code>{hash.slice(0, 7)}</code></a>{/each}
                </li>
              {/each}
            </ul>
          {:else}<p>{t.noHistory}</p>{/if}
        </section>
      {:else if article}
        <p class="lede">{article.copy[locale].summary}</p>
        <ul class="badges" aria-label={t.findings}>
          {#each article.evidence as evidence}<li>{evidenceLabels[evidence][locale]}</li>{/each}
        </ul>
        <section class="prose">
          <h2>{t.method}</h2><p>{article.copy[locale].method}</p>
          <h2>{t.findings}</h2><ul>{#each article.copy[locale].findings as finding}<li>{finding}</li>{/each}</ul>
          <h2>{t.limits}</h2><p>{article.copy[locale].limits}</p>
          <h2>{t.sources}</h2>
          <ul class="records">{#each article.records as record}<li><a href={source(record)}>{record.split('#')[0].split('/').at(-1)} ↗</a></li>{/each}</ul>
          <h3>{t.commits}</h3>
          <p class="commits">{#each article.commits as hash}<a href={commitLink(hash)}><code>{hash}</code></a>{/each}</p>
        </section>
      {:else if section === 'features'}
        <p class="lede">{t.featureIntro}</p>
        <nav class="on-page" aria-label={t.onPage}><a href="#qol">{t.products[0]}</a><a href="#optimizations">{t.products[1]}</a></nav>
        {#each ['qol', 'optimizations'] as group, index}
          <section class="collection" id={group}>
            <h2>{t.products[index]}</h2>
            <div class="cards">
              {#each features.filter(item => item.group === group) as item}
                <a class="card" href={route(locale, 'features/' + item.id)}>
                  <h3>{item.copy[locale].name}</h3>
                  {#if item.experimental}<span class="tag">{t.experimental}</span>{/if}
                  {#if item.server}<span class="tag">{serverText[item.server]}</span>{/if}
                  <p>{item.copy[locale].summary}</p>
                  <span class="arrow" aria-hidden="true">→</span>
                </a>
              {/each}
            </div>
          </section>
        {/each}
      {:else if section === 'docs'}
        <p class="lede">{t.docsIntro}</p>
        <nav class="on-page" aria-label={t.onPage}><a href="#choose">{t.choose}</a><a href="#install">{t.install}</a><a href="#configure">{t.configure}</a><a href="#companion">{t.products[2]}</a></nav>
        <div class="prose">
          <h2 id="choose">{t.choose}</h2>
          {#each t.chooseCopy as [name, copy]}<h3>{name}</h3><p>{copy}</p>{/each}
          <h2 id="install">{t.install}</h2><p>{t.installCopy}</p><p><a href={route(locale, 'downloads') + '#compatibility'}>{t.seeCompatibility} →</a></p>
          <h2 id="configure">{t.configure}</h2><p>{t.configureCopy}</p><p><a href={route(locale, 'features')}>{t.nav.features} →</a></p>
          <h2 id="companion">{t.products[2]}</h2>
          {#each t.companionCopy as paragraph}<p>{paragraph}</p>{/each}
          <p><a href={source('docs/specifications/unified-server-administration-v1.md')}>{t.spec} ↗</a></p>
          <p><a href={source('ROADMAP.md')}>{t.roadmap} ↗</a> · <a href={source('docs/development/release-plan.md')}>{t.releasePlan} ↗</a></p>
        </div>
      {:else if section === 'engineering'}
        <p class="lede">{t.engineeringIntro}</p>
        <div class="cards engineering">
          {#each articles as item}
            <a class="card" href={route(locale, 'engineering/' + item.id)}>
              <span class="evidence">{evidenceLabels[item.evidence[0]][locale]}</span>
              <h2>{item.copy[locale].title}</h2><p>{item.copy[locale].summary}</p>
              <span class="arrow" aria-hidden="true">→</span>
            </a>
          {/each}
        </div>
        <p><a href={source('docs/engineering/README.md')}>{t.sources} ↗</a></p>
      {:else if section === 'downloads'}
        <p class="lede">{t.downloadsIntro}</p>
        <nav class="on-page" aria-label={t.onPage}><a href="#compatibility">{t.compatibility}</a><a href="#files">{t.files}</a><a href="#limitations">{t.knownLimits}</a></nav>
        <div class="prose">
          <h2 id="compatibility">{t.compatibility}</h2><p>{t.compatibilityIntro}</p>
          <table>
            <caption>{t.tableCaption}</caption>
            <thead><tr><th scope="col">{t.gameVersion}</th>{#each platforms as platform}<th scope="col">{platform}</th>{/each}</tr></thead>
            <tbody>
              {#each targets as target}
                <tr><th scope="row">{target.minecraft}</th>{#each target.cells as cell}<td class={cell ?? 'none'}>{cell ? cellText[cell] : t.cellNone}</td>{/each}</tr>
              {/each}
            </tbody>
          </table>
          <p>{t.legend}</p>
          <h2 id="files">{t.files}</h2>
          <h3>Unified Client</h3><p>{t.clientFiles}</p>
          <h3>Unified Server</h3><p>{t.serverFiles}</p>
          <h2 id="limitations">{t.knownLimits}</h2>
          {#each limitations[locale] as limit}<h3>{limit.title}</h3><p>{limit.text}</p>{/each}
          <p><a href={route(locale, 'changelog')}>{t.nav.changelog} →</a></p>
        </div>
      {:else if section === 'changelog'}
        <p class="lede">{t.changelogIntro}</p>
        <div class="prose">
          {#if releases.length}
            {#each releases as release}
              <h2>{release.product} {release.version}</h2>
              <p><time datetime={release.date}>{release.date}</time> · <a href={commitLink(release.commit)}><code>{release.commit.slice(0, 7)}</code></a></p>
              <p>{release.notes[locale]}</p>
            {/each}
          {:else}<p>{t.noHistory}</p>{/if}
          <h2>{t.devHistory}</h2>
          <ul>
            <li><a href={source('client/CHANGELOG.md')}>Unified Client ↗</a></li>
            <li><a href={source('mods/server/CHANGELOG.md')}>Unified Server Fabric ↗</a></li>
            <li><a href={source('plugins/paper/CHANGELOG.md')}>Unified Server Paper ↗</a></li>
          </ul>
        </div>
      {:else if section === 'credits'}
        <p class="lede">{t.creditsIntro}</p>
        <div class="prose"><p>{t.creditsCopy}</p><p>{t.identity}</p>
          <p><a href={repository + '/commits/main/'}>{t.commits} ↗</a></p>
        </div>
      {/if}
    </div>
  {/if}
</main>

<footer class="site-footer">
  <div class="shell footer-inner">
    <div><strong>Unified</strong><p>{t.footer}</p></div>
    <nav aria-label={t.footerNav}>
      <a href={route(locale, 'changelog')}>{t.nav.changelog}</a>
      <a href={route(locale, 'credits')}>{t.nav.credits}</a>
      <a href={repository}>{t.source} ↗</a>
    </nav>
    <div class="theme"><label for="theme">{t.theme}</label>
      <select id="theme"><option value="system">{t.system}</option><option value="light">{t.light}</option><option value="dark">{t.dark}</option></select>
    </div>
  </div>
</footer>
