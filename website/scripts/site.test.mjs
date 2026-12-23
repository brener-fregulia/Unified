import assert from 'node:assert/strict';
import { existsSync, readFileSync, readdirSync } from 'node:fs';
import { join } from 'node:path';
import { test } from 'node:test';
import { pages } from '../.render/render.js';

const base = process.env.SITE_BASE ?? '/Unified/';
const locales = ['en-US', 'pt-BR'];
const output = new Map(Array.from(pages(), page => [page.file, readFileSync(join('dist', page.file), 'utf8')]));

test('build emits direct HTML for equivalent localized routes and a missing-page document', () => {
  const routes = [...output.keys()].filter(path => path.startsWith('en-US/'));
  const catalog = readFileSync('../docs/development/release-plan.md', 'utf8').split('## 3.')[0];
  const featureIds = [...catalog.matchAll(/^\| (?:QoL|Optimizations) \| .*?\| `([a-z_]+)`/gm)].map(match => match[1]);
  assert.ok(featureIds.length >= 16);
  assert.deepEqual(routes.filter(path => /\/features\/[^/]+\/index\.html$/.test(path))
    .map(path => path.split('/')[2]).sort(), featureIds.sort());
  for (const path of routes) {
    const paired = path.replace(/^en-US\//, 'pt-BR/');
    assert.match(output.get(path), /<html lang="en-US">/);
    assert.match(output.get(paired), /<html lang="pt-BR">/);
    assert.ok(output.get(path).includes(`href="${base}${paired.replace(/index\.html$/, '')}"`));
    assert.ok(output.get(paired).includes(`href="${base}${path.replace(/index\.html$/, '')}"`));
  }
  for (const [file, html] of output) {
    assert.match(html, /Not an official Minecraft product|Este não é um produto oficial do Minecraft/, `${file}: disclaimer`);
  }
  assert.match(output.get('index.html'), /data-entry="true"/);
  assert.match(output.get('404.html'), /Page not found/);
  assert.ok(existsSync('dist/.nojekyll'));
});

test('every internal link and asset resolves at the configured base', () => {
  for (const [file, html] of output) {
    assert.equal((html.match(/<h1[ >]/g) ?? []).length, 1, file);
    for (const [, attribute, value] of html.matchAll(/\b(href|src)="([^"]+)"/g)) {
      const repoSource = 'https://github.com/brener-fregulia/Unified/blob/main/';
      if (value.startsWith(repoSource)) {
        assert.ok(existsSync(join('..', value.slice(repoSource.length).split('#')[0])),
          `${file}: missing repository source ${value}`);
      }
      if (value.startsWith('https://')) continue;
      assert.ok(value.startsWith(base) || value.startsWith('#'), `${file}: ${attribute}=${value}`);
      const [path, hash] = (value.startsWith('#') ? value : value.slice(base.length)).split('#');
      const target = path ? path.endsWith('/') ? path + 'index.html' : path : value.startsWith('#') ? file : 'index.html';
      assert.ok(existsSync(join('dist', target)), `${file}: broken link ${value}`);
      if (hash) assert.ok(output.get(target)?.includes(`id="${hash}"`), `${file}: missing anchor ${value}`);
    }
  }
});

test('Portuguese feature names match the names shown in the game', () => {
  const lang = '../client/fabric/src/main/resources/assets/';
  const game = Object.assign({}, ...['qol_unified', 'unified_optimizations']
    .map(namespace => JSON.parse(readFileSync(`${lang}${namespace}/lang/pt_br.json`, 'utf8'))));
  for (const [file, html] of output) {
    const id = /^pt-BR\/features\/([^/]+)\/index\.html$/.exec(file)?.[1];
    if (!id) continue;
    const name = game[`qol_unified.feature.${id}.name`] ?? game[`unified_optimizations.feature.${id}.name`];
    assert.ok(name, `${id}: no name in the game`);
    assert.equal(/<h1[^>]*>([^<]*)</.exec(html)?.[1], name, id);
  }
});

test('download and changelog pages represent the pre-release state', () => {
  const phrases = ['no official downloads', 'não há downloads oficiais'];
  for (const [index, locale] of locales.entries()) {
    const downloads = output.get(locale + '/downloads/index.html');
    assert.ok(downloads.includes(phrases[index]));
    assert.doesNotMatch(downloads, /href="[^"]*(\.jar|\/releases\/download\/)/i);
    assert.match(output.get(locale + '/changelog/index.html'), /No official releases|não há lançamentos oficiais/);
  }
  assert.ok(![...output.keys()].some(path => path.includes('inventory_sort')));
  assert.ok(!readdirSync('dist').some(name => name.endsWith('.jar')));
});
