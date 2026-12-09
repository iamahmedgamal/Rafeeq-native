// The one place the public site origin is set: canonical, og:url, og:image,
// twitter:image and the app JSON-LD (index.html and the generated pages),
// robots.txt, sitemap.xml, and the app's share links and deep-link hosts.
// A domain change is this default, or SITE_ORIGIN / VITE_SITE_ORIGIN at build
// time, then `npm run seo` to regenerate the static pages.
const DEFAULT_ORIGIN = 'https://rafeeq-eg.pages.dev'

const viteEnv = import.meta.env || {}
const nodeEnv = (globalThis.process && globalThis.process.env) || {}
const fromEnv = viteEnv.VITE_SITE_ORIGIN || nodeEnv.SITE_ORIGIN || nodeEnv.VITE_SITE_ORIGIN || ''

export const SITE_ORIGIN = String(fromEnv || DEFAULT_ORIGIN).replace(/\/+$/, '')

export const SITE_HOST = (() => {
  try { return new URL(SITE_ORIGIN).hostname } catch { return '' }
})()

// Absolute URL for a site path, with exactly one slash between origin and path.
export const siteUrl = (path = '/') => `${SITE_ORIGIN}/${String(path).replace(/^\/+/, '')}`
