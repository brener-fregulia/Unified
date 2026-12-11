import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { dirname, join } from 'node:path';
import { pages } from '../.render/render.js';

const template = await readFile('dist/index.html', 'utf8');

for (const page of pages()) {
  const file = join('dist', page.file);
  await mkdir(dirname(file), { recursive: true });
  const html = template
    .replace('lang="en-US"', () => `lang="${page.locale}"`)
    .replace('<!-- page-head -->', () => page.head)
    .replace('<!-- page-body -->', () => page.body)
    .replace('<body>', page.entry ? '<body data-entry="true">' : '<body>');
  await writeFile(file, html);
}

await writeFile('dist/.nojekyll', '');
