<script setup>
/**
 * 资讯详情（C21 GET /news/{id}）
 * 每次有效访问后端 viewCount +1，因此 meta 里的阅读数取详情响应，不用列表缓存。
 */
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'

import { getNewsDetail } from '@/api/community'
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
  const published = dateTimeFormat(item.value.publishTime || item.value.createTime)
  return `发布于 ${published} · ${item.value.viewCount ?? 0} 次阅读`
})

/**
 * @returns {Promise<void>}
 */
async function load() {
  loading.value = true
  error.value = ''
  item.value = null
  try {
    item.value = await getNewsDetail(props.id)
  } catch (err) {
    error.value =
      bizCodeOf(err) === 4001 ? '这条资讯不存在、已删除或尚未发布' : '资讯加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

watch(() => props.id, load, { immediate: true })
</script>

<template>
  <ArticleReader
    kind="资讯"
    back-text="全部资讯"
    :title="item?.title"
    :meta="meta"
    :content="item?.content"
    :cover="item?.coverImage || ''"
    :loading="loading"
    :error="error"
    @back="router.push('/news')"
  />
</template>
