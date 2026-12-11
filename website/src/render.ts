import { render } from 'svelte/server';
import Page from './Page.svelte';
import { articles } from './engineering';
import { features } from './features';
import { sections } from './messages';
import { locales } from './model';
import type { ComponentProps } from 'svelte';

function page(file: string, props: ComponentProps<typeof Page>, entry = false) {
  const { head, body } = render(Page, { props });
  return { file, locale: props.locale, entry, head, body };
}

export function* pages() {
  yield page('index.html', { locale: 'en-US' }, true);
  yield page('404.html', { locale: 'en-US', missing: true });

  for (const locale of locales) {
    yield page(locale + '/index.html', { locale });
    for (const section of sections) {
      yield page(locale + '/' + section + '/index.html', { locale, section });
    }
    for (const feature of features) {
      yield page(locale + '/features/' + feature.id + '/index.html', { locale, section: 'features', feature });
    }
    for (const article of articles) {
      yield page(locale + '/engineering/' + article.id + '/index.html', { locale, section: 'engineering', article });
    }
  }
}
