export const locales = ['en-US', 'pt-BR'] as const;
export type Locale = typeof locales[number];
export type Localized<T> = Record<Locale, T>;

export const base = import.meta.env.BASE_URL;
export const repository = 'https://github.com/brener-fregulia/Unified';
export const source = (path: string) => repository + '/blob/main/' + path;
export const commitLink = (hash: string) => repository + '/commit/' + hash;
export const route = (locale: Locale, path = '') => base + locale + '/' + (path ? path + '/' : '');

export type Release = {
  version: string;
  date: string;
  product: 'client' | 'server-fabric' | 'server-paper';
  commit: string;
  notes: Localized<string>;
};

export type FeatureChange = {
  featureId: string;
  release: Pick<Release, 'product' | 'version'>;
  commits: string[];
  description: Localized<string>;
};

export const releases: Release[] = [];
export const featureChanges: FeatureChange[] = [];
