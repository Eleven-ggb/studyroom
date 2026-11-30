<script setup>
/**
 * 图片上传（C31 POST /files/upload）
 *
 * 用法：
 *   单图：<FileUpload v-model="form.coverImage" />
 *   多图：<FileUpload v-model="form.images" :limit="9" />
 *
 * 说明：
 *   1. 只接受 jpg/png，单张 ≤5MB，前端先拦一轮，后端仍会做扩展名 + magic number 校验；
 *   2. 上传成功返回 { url, thumbnailUrl }，表单只需要 url，因此对外只吐 url；
 *   3. v-model 单图是 string、多图是 string[]，由 limit 自动判定；
 *   4. 预览交给 el-image 的 preview-src-list，支持缩放 / 旋转 / 切换。
 */
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Delete, Loading, Plus } from '@element-plus/icons-vue'

import { uploadFile } from '@/api/file'

const props = defineProps({
  /** 单图为 string，多图为 string[] */
  modelValue: { type: [String, Array], default: '' },
  /** 最大张数；>1 即多图模式 */
  limit: { type: Number, default: 1 },
  /** 单张大小上限（MB） */
  maxSize: { type: Number, default: 5 },
  /** 只读 */
  disabled: { type: Boolean, default: false },
  /** 自定义提示文案 */
  tip: { type: String, default: '' },
})

const emit = defineEmits(['update:modelValue', 'change', 'uploaded', 'removed'])

/** 与 v-model 保持同步的本地列表（上传中并发追加也以它为准） */
const urls = ref([])
/** 正在上传的数量，用于占位与总数判断 */
const uploading = ref(0)
/** 上传进度（0–100），单图/顺序上传时足够表达 */
const percent = ref(0)

const multiple = computed(() => props.limit > 1)
const reachedLimit = computed(() => urls.value.length + uploading.value >= props.limit)
const accept = '.jpg,.jpeg,.png'
const tipText = computed(
  () => props.tip || `支持 JPG/PNG，单张不超过 ${props.maxSize}MB，最多 ${props.limit} 张`,
)

/** 外部值 -> 本地列表（只做字符串归一，忽略空值） */
function normalize(value) {
  const list = Array.isArray(value) ? value : value ? [value] : []
  return list.filter((item) => typeof item === 'string' && item.trim()).map((item) => item.trim())
}

/** 把当前列表回写给父组件 */
function emitValue() {
  emit('update:modelValue', multiple.value ? [...urls.value] : urls.value[0] || '')
  emit('change', multiple.value ? [...urls.value] : urls.value[0] || '')
}

watch(
  () => props.modelValue,
  (value) => {
    const next = normalize(value)
    // 内容一致就不重建，避免上传成功回写时打断 el-image 的预览状态
    if (next.join('|') === urls.value.join('|')) return
    urls.value = next
  },
  { immediate: true },
)

/**
 * 上传前校验：类型 + 大小 + 数量
 * @param {File} file
 * @returns {boolean}
 */
function beforeUpload(file) {
  const isImage = ['image/jpeg', 'image/png'].includes(file.type)
  const hasValidExt = /\.(jpe?g|png)$/i.test(file.name || '')
  if (!isImage || !hasValidExt) {
    ElMessage.warning('仅支持 JPG / PNG 格式的图片')
    return false
  }
  if (file.size > props.maxSize * 1024 * 1024) {
    ElMessage.warning(`图片不能超过 ${props.maxSize}MB`)
    return false
  }
  if (urls.value.length + uploading.value >= props.limit) {
    ElMessage.warning(`最多上传 ${props.limit} 张图片`)
    return false
  }
  return true
}

/**
 * 自定义上传：交给统一封装的 axios 实例，自动携带当前端的 token
 * @param {{ file: File, onSuccess: Function, onError: Function, onProgress: Function }} options
 */
async function customUpload(options) {
  uploading.value += 1
  percent.value = 0
  try {
    const data = await uploadFile(options.file)
    const url = data?.url
    if (!url) throw new Error('上传返回缺少 url')

    urls.value = [...urls.value, url]
    emitValue()
    emit('uploaded', {
      url,
      thumbnailUrl: data?.thumbnailUrl || url,
      name: options.file?.name || '',
    })
    options.onSuccess?.(data)
  } catch (error) {
    // 401 / 400 等已由拦截器提示，这里只补一条兜底，避免用户不知道失败
    if (!error?.code && !error?.response) ElMessage.error('图片上传失败，请重试')
    options.onError?.(error)
  } finally {
    uploading.value = Math.max(0, uploading.value - 1)
    if (uploading.value === 0) percent.value = 0
  }
}

/**
 * 删除某张图
 * @param {number} index
 */
function removeAt(index) {
  if (props.disabled) return
  const [removed] = urls.value.splice(index, 1)
  urls.value = [...urls.value]
  emitValue()
  emit('removed', removed)
}
</script>

<template>
  <div class="fu" :class="{ 'fu--single': !multiple, 'is-disabled': disabled }">
    <div class="fu__grid">
      <!-- 已上传图片：点击进入预览 -->
      <div v-for="(url, index) in urls" :key="`${url}-${index}`" class="fu__item">
        <el-image
          class="fu__img"
          :src="url"
          :preview-src-list="urls"
          :initial-index="index"
          preview-teleported
          hide-on-click-modal
          fit="cover"
          :alt="`已上传图片 ${index + 1}`"
        />
        <button
          v-if="!disabled"
          class="fu__del"
          type="button"
          aria-label="删除这张图片"
          @click.stop="removeAt(index)"
        >
          <el-icon><Delete /></el-icon>
        </button>
        <span class="fu__index">{{ index + 1 }}</span>
      </div>

      <!-- 上传中的占位 -->
      <div v-for="n in uploading" :key="`up-${n}`" class="fu__item fu__item--loading">
        <el-icon class="fu__spin"><Loading /></el-icon>
        <span class="fu__percent">{{ percent }}%</span>
      </div>

      <!-- 触发器 -->
      <el-upload
        v-if="!reachedLimit"
        class="fu__trigger"
        :class="{ 'is-disabled': disabled }"
        :accept="accept"
        :multiple="multiple"
        :show-file-list="false"
        :disabled="disabled"
        :before-upload="beforeUpload"
        :http-request="customUpload"
        :on-progress="(event) => (percent = Math.round(event?.percent || 0))"
      >
        <div class="fu__add" role="button" :aria-label="multiple ? '上传图片' : '上传封面图'">
          <el-icon class="fu__plus"><Plus /></el-icon>
          <span>{{ multiple ? '添加图片' : '上传图片' }}</span>
        </div>
      </el-upload>
    </div>

    <p class="fu__tip">{{ tipText }}</p>
  </div>
</template>

<style scoped>
.fu {
  width: 100%;
}

.fu__grid {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.fu__item,
.fu__add {
  width: 96px;
  height: 96px;
  border-radius: var(--radius);
}

.fu__item {
  position: relative;
  overflow: hidden;
  background-color: #f1f5f9;
  border: 1px solid var(--border-color);
}

.fu__img {
  width: 100%;
  height: 100%;
  cursor: zoom-in;
}

.fu__item--loading {
  display: flex;
  flex-direction: column;
  gap: 4px;
  align-items: center;
  justify-content: center;
  color: var(--text-muted);
  background-color: #f8fafc;
  border-style: dashed;
}

.fu__spin {
  font-size: 21px;
  animation: fu-spin 1s linear infinite;
}

@keyframes fu-spin {
  to {
    transform: rotate(360deg);
  }
}

.fu__percent {
  font-family: var(--font-mono);
  font-size: 12px;
}

/* 删除按钮：平时半隐，hover / 键盘聚焦时完全显现 */
.fu__del {
  position: absolute;
  top: 4px;
  right: 4px;
  display: grid;
  width: 20px;
  height: 20px;
  padding: 0;
  font-size: 12px;
  color: #fff;
  cursor: pointer;
  background-color: rgba(15, 23, 42, 0.62);
  border: none;
  border-radius: 50%;
  opacity: 0;
  transition: opacity var(--duration-fast) ease, background-color var(--duration-fast) ease;
  place-items: center;
}

.fu__item:hover .fu__del,
.fu__del:focus-visible {
  opacity: 1;
}

.fu__del:hover {
  background-color: var(--color-danger);
}

.fu__index {
  position: absolute;
  bottom: 4px;
  left: 4px;
  padding: 0 5px;
  font-family: var(--font-mono);
  font-size: 12px;
  line-height: 16px;
  color: #fff;
  background-color: rgba(15, 23, 42, 0.5);
  border-radius: 3px;
}

.fu__trigger :deep(.el-upload) {
  display: block;
}

.fu__add {
  display: flex;
  flex-direction: column;
  gap: 4px;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: var(--text-muted);
  cursor: pointer;
  background-color: #fafbfc;
  border: 1px dashed var(--color-border-strong);
  transition: color var(--duration-fast) ease, border-color var(--duration-fast) ease,
    background-color var(--duration-fast) ease;
}

.fu__add:hover {
  color: var(--color-primary);
  background-color: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.fu__plus {
  font-size: 21px;
}

.fu__tip {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-muted);
}

.is-disabled .fu__add {
  color: #c0c6d0;
  cursor: not-allowed;
  background-color: #f7f8fa;
}

.is-disabled .fu__add:hover {
  color: #c0c6d0;
  background-color: #f7f8fa;
  border-color: var(--color-border-strong);
}
</style>
