/**
 * Where the site is published. astro.config.mjs sets `site` and `base` from
 * these values, and the link checker and README links use them too.
 *
 * GitHub Pages serves a project site from https://<user>.github.io/<repo>/.
 */
export const GITHUB_USER = 'sumedh14699';
export const REPOSITORY = 'java-ai-commerce-path';
export const SITE = `https://${GITHUB_USER}.github.io`;
/** Base path with a leading slash and no trailing slash. */
export const BASE = `/${REPOSITORY}`;
export const REPO_URL = `https://github.com/${GITHUB_USER}/${REPOSITORY}`;
export const SITE_TITLE = 'Java + AI Commerce Path';
