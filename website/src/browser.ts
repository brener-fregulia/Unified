import './site.css';

const root = document.documentElement;
const localeKey = 'unified.locale';
const themeKey = 'unified.theme';

try {
  if (document.body.dataset.entry === 'true') {
    const locale = localStorage.getItem(localeKey);
    if (locale === 'pt-BR' || locale === 'en-US') {
      location.replace(import.meta.env.BASE_URL + locale + '/' + location.search + location.hash);
    }
  }
} catch {
  // Static links remain available when storage is restricted.
}

for (const link of document.querySelectorAll<HTMLAnchorElement>('a[data-language]')) {
  link.addEventListener('click', () => {
    try {
      localStorage.setItem(localeKey, link.hreflang);
    } catch {}
  });
}

const theme = document.querySelector<HTMLSelectElement>('#theme');
if (theme) {
  theme.value = root.dataset.theme ?? 'system';
  theme.addEventListener('change', () => {
    if (theme.value === 'system') delete root.dataset.theme;
    else root.dataset.theme = theme.value;
    try {
      if (theme.value === 'system') localStorage.removeItem(themeKey);
      else localStorage.setItem(themeKey, theme.value);
    } catch {}
  });
}
