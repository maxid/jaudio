import { defineConfig } from 'vitepress'

const REPO = 'https://github.com/maxid/jaudio'
// GitHub Pages for this account inherits the custom domain of maxid/maxid.github.io.
const SITE = 'https://bit.uscan.cn/jaudio/'

const zhSidebar = [
  {
    text: '使用指南',
    items: [
      { text: '快速开始', link: '/guide/getting-started' },
      { text: '编码指南', link: '/guide/encoding' },
      { text: '编解码使用场景', link: '/guide/workflows' },
      { text: '格式与许可证', link: '/guide/formats' },
      { text: '构建与发布', link: '/guide/build' },
      { text: '架构原理', link: '/architecture' }
    ]
  },
  {
    text: '性能实测',
    items: [
      { text: '测试概览', link: '/performance/' },
      { text: '压力测试', link: '/performance/stress' },
      { text: '并发测试', link: '/performance/concurrency' },
      { text: '系统负载', link: '/performance/system-load' }
    ]
  }
]

const enSidebar = [
  {
    text: 'Guide',
    items: [
      { text: 'Getting Started', link: '/en/guide/getting-started' },
      { text: 'Encoding Guide', link: '/en/guide/encoding' },
      { text: 'Encode/Decode Workflows', link: '/en/guide/workflows' },
      { text: 'Formats & Licenses', link: '/en/guide/formats' },
      { text: 'Build & Release', link: '/en/guide/build' },
      { text: 'Architecture', link: '/en/architecture' }
    ]
  },
  {
    text: 'Measured Performance',
    items: [
      { text: 'Overview', link: '/en/performance/' },
      { text: 'Stress Test', link: '/en/performance/stress' },
      { text: 'Concurrency Test', link: '/en/performance/concurrency' },
      { text: 'System Load', link: '/en/performance/system-load' }
    ]
  }
]

const zhSearch = {
  provider: 'local',
  options: {
    detailedView: true,
    translations: {
      button: { buttonText: '搜索文档', buttonAriaLabel: '搜索文档' },
      modal: {
        displayDetails: '显示详细列表',
        resetButtonTitle: '清除查询条件',
        noResultsText: '没有找到相关结果',
        footer: {
          selectText: '选择',
          navigateText: '切换',
          closeText: '关闭'
        }
      }
    }
  }
}

const enSearch = {
  provider: 'local',
  options: {
    detailedView: true,
    translations: {
      button: { buttonText: 'Search docs', buttonAriaLabel: 'Search docs' },
      modal: {
        displayDetails: 'Display detailed list',
        resetButtonTitle: 'Reset search',
        noResultsText: 'No results found',
        footer: {
          selectText: 'Select',
          navigateText: 'Navigate',
          closeText: 'Close'
        }
      }
    }
  }
}

export default defineConfig({
  base: '/jaudio/',
  title: 'jaudio',
  description: 'Decode and encode audio in Java with @audio/decode and @audio/encode through an embedded V8 runtime. Bilingual docs and measured benchmarks.',
  lang: 'zh-CN',
  lastUpdated: true,
  srcExclude: ['**/README.md'],
  head: [
    ['link', { rel: 'icon', type: 'image/svg+xml', href: '/jaudio/logo.svg' }],
    ['meta', { name: 'theme-color', content: '#0d9488' }],
    ['meta', { property: 'og:type', content: 'website' }],
    ['meta', { property: 'og:site_name', content: 'jaudio' }],
    ['meta', { property: 'og:title', content: 'jaudio — @audio/decode + @audio/encode for Java' }],
    ['meta', { property: 'og:description', content: 'Cross-platform Java audio decoding and encoding via embedded V8, with bilingual docs and real stress, concurrency and system-load benchmarks.' }],
    ['meta', { property: 'og:url', content: SITE }],
    ['meta', { name: 'twitter:card', content: 'summary' }]
  ],
  themeConfig: {
    logo: '/logo.svg',
    siteTitle: 'jaudio',
    i18nRouting: true,
    socialLinks: [
      { icon: 'github', link: REPO, ariaLabel: 'jaudio on GitHub' }
    ],
    search: zhSearch,
    docFooter: { prev: '上一页', next: '下一页' },
    outline: { level: [2, 3], label: '页面导航' },
    returnToTopLabel: '回到顶部',
    sidebarMenuLabel: '菜单',
    darkModeSwitchLabel: '外观',
    lightModeSwitchTitle: '切换到浅色模式',
    darkModeSwitchTitle: '切换到深色模式',
    langMenuLabel: '切换语言',
    notFound: {
      title: '页面不存在',
      quote: '这个音频流似乎丢失了，回到首页再试一次。',
      linkLabel: '返回首页',
      linkText: '返回首页'
    }
  },
  locales: {
    root: {
      label: '简体中文',
      lang: 'zh-CN',
      title: 'jaudio',
      description: '通过内嵌 V8 在 Java 中复用 @audio/decode 与 @audio/encode，包含中英文文档、使用场景与真实压力、并发、系统负载实测。',
      themeConfig: {
        nav: [
          { text: '指南', link: '/guide/getting-started', activeMatch: '/guide/' },
          { text: '性能实测', link: '/performance/', activeMatch: '/performance/' },
          { text: '架构', link: '/architecture', activeMatch: '/architecture' },
          { text: 'v4.5.0', link: `${REPO}/releases/tag/v4.5.0` }
        ],
        sidebar: zhSidebar,
        search: zhSearch,
        editLink: {
          pattern: `${REPO}/edit/main/site/:path`,
          text: '在 GitHub 上编辑此页'
        },
        footer: {
          message: '基于 Apache-2.0 发布 · 内嵌上游 @audio/decode 4.4.0、@audio/encode 1.13.0 与 Javet 6.0.5 · 第三方许可证见仓库声明',
          copyright: 'Copyright © 2026 maxid · jaudio'
        }
      }
    },
    en: {
      label: 'English',
      lang: 'en-US',
      link: '/en/',
      title: 'jaudio',
      description: 'Decode and encode audio in Java with @audio/decode and @audio/encode through an embedded V8 runtime. Includes real stress, concurrency and system-load benchmarks.',
      themeConfig: {
        nav: [
          { text: 'Guide', link: '/en/guide/getting-started', activeMatch: '/en/guide/' },
          { text: 'Performance', link: '/en/performance/', activeMatch: '/en/performance/' },
          { text: 'Architecture', link: '/en/architecture', activeMatch: '/en/architecture' },
          { text: 'v4.5.0', link: `${REPO}/releases/tag/v4.5.0` }
        ],
        sidebar: enSidebar,
        search: enSearch,
        editLink: {
          pattern: `${REPO}/edit/main/site/:path`,
          text: 'Edit this page on GitHub'
        },
        docFooter: { prev: 'Previous page', next: 'Next page' },
        outline: { level: [2, 3], label: 'On this page' },
        returnToTopLabel: 'Return to top',
        sidebarMenuLabel: 'Menu',
        darkModeSwitchLabel: 'Appearance',
        lightModeSwitchTitle: 'Switch to light theme',
        darkModeSwitchTitle: 'Switch to dark theme',
        langMenuLabel: 'Change language',
        footer: {
          message: 'Apache-2.0 licensed · bundles upstream @audio/decode 4.4.0, @audio/encode 1.13.0 and Javet 6.0.5 · third-party notices are in the repository',
          copyright: 'Copyright © 2026 maxid · jaudio'
        }
      }
    }
  }
})
