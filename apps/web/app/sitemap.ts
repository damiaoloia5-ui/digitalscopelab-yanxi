import type { MetadataRoute } from 'next'

const SITE_URL = (process.env.NEXT_PUBLIC_SITE_URL ?? 'https://yanxi.digitalscopelab.com').replace(/\/$/, '')

/**
 * sitemap.xml：仅收录公开页面（首页与法务页）。
 * 练习/统计/错题本等均为登录后页面，无独立索引价值，不入表。
 */
export default function sitemap(): MetadataRoute.Sitemap {
  return [
    { url: `${SITE_URL}/`, changeFrequency: 'weekly', priority: 1 },
    { url: `${SITE_URL}/legal`, changeFrequency: 'yearly', priority: 0.3 },
  ]
}
