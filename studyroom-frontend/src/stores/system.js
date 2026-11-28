/**
 * 系统字典 store：服务端时间 + 时段 / 分类字典
 *
 * 字典口径（接口文档 C09~C11）：时段与分类均为全量非分页数据，
 * 前端不得硬编码时段起止时间，一律以此处缓存为准。
 */
import { defineStore } from 'pinia'
import { computed, reactive, ref } from 'vue'
import dayjs from 'dayjs'

import { getPostCategories, getRoomCategories, getTimeSlots } from '@/api/portal'
import { registerServerTimeSource } from '@/utils/time'

export const useSystemStore = defineStore('system', () => {
  /* ---------- 服务端时间 ---------- */
  const serverTime = ref('')
  /** 收到 serverTime 时的本机时刻，用于推算「此刻的服务端时间」 */
  const serverTimeAt = ref(0)

  /* ---------- 字典 ---------- */
  const timeSlots = ref([])
  const roomCategories = ref([])
  const postCategories = ref([])

  const loading = reactive({
    timeSlots: false,
    roomCategories: false,
    postCategories: false,
  })

  const loaded = reactive({
    timeSlots: false,
    roomCategories: false,
    postCategories: false,
  })

  /** 时段 code -> TimeSlotVO，座位图 / 预约展示用 */
  const timeSlotMap = computed(() =>
    timeSlots.value.reduce((acc, item) => {
      acc[item.code] = item
      return acc
    }, {}),
  )

  /** 供 utils/time.js 读取（token 化的服务端时钟） */
  registerServerTimeSource(() => ({
    serverTime: serverTime.value,
    serverTimeAt: serverTimeAt.value,
  }))

  /**
   * 写入服务端时间（拦截器在响应带 serverTime 时调用）
   * @param {string} value 服务端日期时间
   */
  function applyServerTime(value) {
    const parsed = dayjs(value)
    if (!parsed.isValid()) return
    serverTime.value = parsed.format('YYYY-MM-DDTHH:mm:ss')
    serverTimeAt.value = Date.now()
  }

  /**
   * 拉取时段字典（C09）
   * @param {boolean} [force=false] 忽略缓存强制刷新
   * @returns {Promise<Array<{code:number,name:string,startTime:string,endTime:string}>>}
   */
  async function fetchTimeSlots(force = false) {
    if (loaded.timeSlots && !force) return timeSlots.value
    if (loading.timeSlots) return timeSlots.value
    loading.timeSlots = true
    try {
      const list = await getTimeSlots()
      timeSlots.value = Array.isArray(list) ? list : []
      loaded.timeSlots = true
    } catch (error) {
      // 字典失败不阻断页面渲染，错误提示已由拦截器统一发出
      console.warn('[system] 时段字典加载失败', error?.message)
    } finally {
      loading.timeSlots = false
    }
    return timeSlots.value
  }

  /**
   * 拉取自习室分类（C10）
   * @param {boolean} [force=false]
   * @returns {Promise<Array<{id:number,name:string}>>}
   */
  async function fetchRoomCategories(force = false) {
    if (loaded.roomCategories && !force) return roomCategories.value
    if (loading.roomCategories) return roomCategories.value
    loading.roomCategories = true
    try {
      const list = await getRoomCategories()
      roomCategories.value = Array.isArray(list) ? list : []
      loaded.roomCategories = true
    } catch (error) {
      console.warn('[system] 自习室分类加载失败', error?.message)
    } finally {
      loading.roomCategories = false
    }
    return roomCategories.value
  }

  /**
   * 拉取帖子分类（C11）
   * @param {boolean} [force=false]
   * @returns {Promise<Array<{id:number,name:string}>>}
   */
  async function fetchPostCategories(force = false) {
    if (loaded.postCategories && !force) return postCategories.value
    if (loading.postCategories) return postCategories.value
    loading.postCategories = true
    try {
      const list = await getPostCategories()
      postCategories.value = Array.isArray(list) ? list : []
      loaded.postCategories = true
    } catch (error) {
      console.warn('[system] 帖子分类加载失败', error?.message)
    } finally {
      loading.postCategories = false
    }
    return postCategories.value
  }

  /**
   * 并行预热三份字典（首页 / 筛选页进入时调用）
   * @param {boolean} [force=false]
   * @returns {Promise<void>}
   */
  async function fetchDictionaries(force = false) {
    await Promise.all([
      fetchTimeSlots(force),
      fetchRoomCategories(force),
      fetchPostCategories(force),
    ])
  }

  return {
    serverTime,
    serverTimeAt,
    timeSlots,
    roomCategories,
    postCategories,
    timeSlotMap,
    loading,
    loaded,
    applyServerTime,
    fetchTimeSlots,
    fetchRoomCategories,
    fetchPostCategories,
    fetchDictionaries,
  }
})
