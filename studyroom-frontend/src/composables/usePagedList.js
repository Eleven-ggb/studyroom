/**
 * 分页列表通用逻辑
 *
 * 管理端 10 个列表页的分页、loading、空数据回退、删除后页码回退都在这里，
 * 页面只负责「查询参数怎么拼」和「每行长什么样」。
 */
import { ref } from 'vue'

/**
 * @param {Object} options
 * @param {(params: object) => Promise<{ total?: number, rows?: any[] } | any[]>} options.fetcher 列表接口
 * @param {() => object} [options.params] 额外查询条件（名称 / 状态 / 分类等）
 * @param {number} [options.pageSize=10]
 * @param {string} [options.sort='createTime']
 * @param {'asc'|'desc'} [options.order='desc']
 * @returns {{
 *   rows: import('vue').Ref<any[]>,
 *   total: import('vue').Ref<number>,
 *   loading: import('vue').Ref<boolean>,
 *   page: import('vue').Ref<number>,
 *   pageSize: import('vue').Ref<number>,
 *   load: () => Promise<void>,
 *   search: () => Promise<void>,
 *   onPageChange: () => Promise<void>,
 *   onSizeChange: () => Promise<void>,
 *   afterDelete: (removed?: number) => Promise<void>,
 *   resetPage: () => void
 * }}
 */
export function usePagedList({ fetcher, params = () => ({}), pageSize = 10, sort = 'createTime', order = 'desc' }) {
  const rows = ref([])
  const total = ref(0)
  const loading = ref(false)
  const page = ref(1)
  const size = ref(pageSize)

  /** 拉当前页 */
  async function load() {
    loading.value = true
    try {
      const data = await fetcher({
        page: page.value,
        pageSize: size.value,
        sort,
        order,
        ...params(),
      })
      // 兼容分页对象与全量数组两种返回
      if (Array.isArray(data)) {
        rows.value = data
        total.value = data.length
      } else {
        rows.value = Array.isArray(data?.rows) ? data.rows : []
        total.value = Number(data?.total || 0)
      }
    } catch {
      // 错误提示已由拦截器统一发出，这里只清空避免展示旧数据
      rows.value = []
      total.value = 0
    } finally {
      loading.value = false
    }
  }

  /** 条件变化必须回到第一页，否则会停在一个不存在的页码上 */
  function search() {
    page.value = 1
    return load()
  }

  function onPageChange() {
    return load()
  }

  function onSizeChange() {
    page.value = 1
    return load()
  }

  /**
   * 删除成功后刷新：删掉本页最后一条时回退一页，避免停在空页
   * @param {number} [removed=1]
   */
  function afterDelete(removed = 1) {
    const maxPage = Math.max(1, Math.ceil((total.value - removed) / size.value))
    if (page.value > maxPage) page.value = maxPage
    return load()
  }

  function resetPage() {
    page.value = 1
  }

  return {
    rows,
    total,
    loading,
    page,
    pageSize: size,
    load,
    search,
    onPageChange,
    onSizeChange,
    afterDelete,
    resetPage,
  }
}
