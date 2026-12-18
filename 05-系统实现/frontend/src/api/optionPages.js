import { request } from './http'

// 基础字典也用于把记录中的 ID 还原成名称。只在首屏未取全时继续翻页。
export async function loadOptionPages(path) {
  const first = await request(path + '?page=1&size=100')
  const { items = [], totalPages = 1 } = first.data
  const options = new Map(items.map(item => [item.id, item]))
  for (let page = 2; page <= totalPages; page++) {
    const { data } = await request(path + '?page=' + page + '&size=100')
    for (const item of data.items) options.set(item.id, item)
  }
  return { ...first, data: { items: [...options.values()], total: options.size } }
}
