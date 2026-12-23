// @ts-check
import { defineConfig } from 'astro/config';
import starlight from '@astrojs/starlight';
import preact from '@astrojs/preact';
import { BASE, REPO_URL, SITE, SITE_TITLE } from './src/data/site.ts';
import { buildSidebar } from './src/data/sidebar.ts';

// GitHub Pages serves this project at SITE + BASE. Every internal link and
// asset must include the base: use withBase() from src/lib/paths.ts or the
// <LessonLink> component, never a bare "/path".
export default defineConfig({
  site: SITE,
  base: BASE,
  trailingSlash: 'always',
  integrations: [
    starlight({
      title: SITE_TITLE,
      description:
        'A free study path from modern Java to AI-ready commerce systems, with DSA practice alongside.',
      logo: { src: './src/assets/logo.svg', alt: '' },
      favicon: '/favicon.svg',
      social: [{ icon: 'github', label: 'Source on GitHub', href: REPO_URL }],
      editLink: { baseUrl: `${REPO_URL}/edit/main/` },
      lastUpdated: false,
      credits: false,
      tableOfContents: { minHeadingLevel: 2, maxHeadingLevel: 3 },
      customCss: ['./src/styles/theme.css', './src/styles/components.css', './src/styles/visualizer.css'],
      components: {
        PageTitle: './src/components/overrides/PageTitle.astro',
        Footer: './src/components/overrides/Footer.astro',
      },
      sidebar: buildSidebar(),
    }),
    preact(),
  ],
});
