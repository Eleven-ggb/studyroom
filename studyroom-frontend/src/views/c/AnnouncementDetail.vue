<script setup>
/**
 * 公告详情（C19 GET /announcements/{id}）
 * 业务失败 4001：内容不存在 / 已删除 / 未发布，统一走空态。
 */
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'

import { getAnnouncementDetail } from '@/api/community'
import ArticleReader from '@/components/ArticleReader.vue'
import { bizCodeOf } from '@/utils/biz'
import { dateTimeFormat } from '@/utils/time'

const props = defineProps({
  id: { type: [String, Number], required: true },
})

const router = useRouter()

const item = ref(null)
const loading = ref(true)
const error = ref('')

const meta = computed(() => {
  if (!item.value) return ''
  return `发布于 ${dateTimeFormat(item.value.publishTime || item.value.createTime)}`
})

/**
 * @returns {Promise<void>}
 */
async function load() {
  loading.value = true
  error.value = ''
  item.value = null
  try {
    item.value = await getAnnouncementDetail(props.id)
  } catch (err) {
    error.value =
      bizCodeOf(err) === 4001 ? '这条公告不存在、已删除或尚未发布' : '公告加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

watch(() => props.id, load, { immediate: true })
</script>

<template>
  <ArticleReader
    kind="公告"
    back-text="全部公告"
    :title="item?.title"
    :meta="meta"
    :content="item?.content"
    :loading="loading"
    :error="error"
    @back="router.push('/announcements')"
  />
</template>
