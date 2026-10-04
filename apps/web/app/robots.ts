import type { MetadataRoute } from 'next'

const SITE_URL = (process.env.NEXT_PUBLIC_SITE_URL ?? 'https://yanxi.digitalscopelab.com').replace(/\/$/, '')

/**
 * robots.txt：站内页面可抓取；/api 同域反代后端（nginx 层），不入索引。
 * 域名事实源：DEPLOYMENT_TOPOLOGY §8（yanxi.digitalscopelab.com）。
 */
export default function robots(): MetadataRoute.Robots {
  return {
    rules: { userAgent: '*', allow: '/', disallow: ['/api/'] },
    sitemap: `${SITE_URL}/sitemap.xml`,
  }
}
