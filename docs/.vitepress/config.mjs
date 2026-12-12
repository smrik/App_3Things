import { copyFile } from 'node:fs/promises'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { defineConfig } from 'vitepress'
import { renderMermaidSVG } from 'beautiful-mermaid'

const repository = 'https://github.com/smrik/App_3Things'

// Keep Markdown links usable both from GitHub and from the VitePress site.
// The roadmap and the Android instructions are included from the repo root.
function projectLinks(md) {
  const render = md.renderer.rules.link_open
  md.renderer.rules.link_open = (tokens, index, options, env, self) => {
    const link = tokens[index]
    const href = link.attrGet('href')
    if (href && !/^(?:\w+:|\/)/.test(href)) {
      const url = href
        .replace(/^(?:\.\.\/)*PLAN\.md/, '/roadmap.md')
        .replace(/^(?:\.\.\/)*README\.md/, '/android.md')
        .replace(/^(?:\.\.\/)*design\/DESIGN\.md/, '/design.md')
        .replace(/^(?:\.\.\/)*docs\//, '/')
        .replace(/^(?:\.\.\/)*(app\/|gradle\/|\.github\/)/,
          repository + (href.endsWith('/') ? '/tree/main/$1' : '/blob/main/$1'))
      link.attrSet('href', url)
    }
    return render(tokens, index, options, env, self)
  }
}

// Render diagrams at build time. Keep embedded SVG images self-contained.
function diagrams(md) {
  const fence = md.renderer.rules.fence
  md.renderer.rules.fence = (tokens, index, ...args) => {
    const { info, content } = tokens[index]
    if (info.trim() !== 'mermaid') return fence(tokens, index, ...args)
    const svg = renderMermaidSVG(content, {
      font: 'Arial', padding: 14, layerSpacing: 28, transparent: true,
      fg: '#09090b', border: '#71717a', muted: '#3f3f46',
    }).replace(/@import url\([^)]+\);/g, '')
    return '<DocsDiagram src="data:image/svg+xml;base64,' + Buffer.from(svg).toString('base64') + '" />'
  }
}

export default defineConfig({
  title: '3 Things',
  description: 'Guides, product decisions and developer documentation for the offline Android planner.',
  appearance: { initialValue: 'light' },
  head: [['link', { rel: 'icon', href: '/mark.svg', type: 'image/svg+xml' }]],
  vite: {
    server: { fs: { allow: [fileURLToPath(new URL('../../app/src/main/res/font/', import.meta.url))] } },
  },
  async buildEnd({ outDir }) {
    await copyFile(new URL('../../app/src/main/res/raw/plex_license.txt', import.meta.url),
      join(outDir, 'plex_license.txt'))
  },
  srcExclude: ['node_modules/**'],
  markdown: {
    config(md) {
      projectLinks(md)
      diagrams(md)
    },
    anchor: { slugify: title => title.toLowerCase().replace(/[^\p{L}\p{N}\s_-]/gu, '').replace(/\s/g, '-') },
  },
  themeConfig: {
    siteTitle: '3 Things',
    logo: { src: '/mark.svg', alt: '' },
    nav: [
      { text: 'Guide', link: '/using-3-things' },
      { text: 'Roadmap', link: '/roadmap' },
    ],
    socialLinks: [{ icon: 'github', link: repository }],
    search: { provider: 'local', options: {
      translations: { button: { buttonText: 'Search docs', buttonAriaLabel: 'Search docs' } },
    } },
    sidebar: [
      {
        text: 'Getting started',
        items: [
          { text: 'Using 3 Things', link: '/using-3-things' },
          { text: 'Android releases', link: '/android' },
          { text: 'Project overview', link: '/overview' },
          { text: 'MCP connector', link: '/connector' },
          { text: 'Phone suggestions', link: '/project/phone-assistant' },
        ],
      },
      {
        text: 'Product & design',
        items: [
          { text: 'Product specification', link: '/project/product' },
          { text: 'Private pilot', link: '/project/private-pilot' },
          { text: 'Design system', link: '/design' },
          { text: 'Decision log', link: '/decisions/' },
          { text: 'Roadmap', link: '/roadmap' },
        ],
      },
      {
        text: 'Development',
        items: [
          { text: 'Install and run', link: '/getting-started' },
          { text: 'Architecture', link: '/project/architecture' },
          { text: 'Offline models', link: '/project/offline-models' },
          { text: 'Project workflow', link: '/project/workflow' },
          { text: 'Writing docs', link: '/writing' },
        ],
      },
    ],
  },
})
