import { svelte } from '@sveltejs/vite-plugin-svelte';
import { defineConfig } from 'vite';

const base = process.env.SITE_BASE ?? '/Unified/';
if (!/^\/(?:[\w.-]+\/)*$/.test(base) || base.split('/').some(part => part === '.' || part === '..')) {
  throw new Error('SITE_BASE must be an absolute site path ending in a slash');
}

export default defineConfig({
  base,
  appType: 'mpa',
  plugins: [svelte()],
  // Pages have one script, so Vite's preload polyfill is useless; without it the output holds no third-party code.
  build: { modulePreload: { polyfill: false } },
});
