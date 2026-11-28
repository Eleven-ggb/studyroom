<script setup>
/**
 * 发布帖子（C23 POST /posts）
 *
 * - 分类来自 C11 字典，不在前端写死；
 * - 配图最多 9 张，走 FileUpload（C31），对外只提交 url 数组；
 * - 提交成功后回到列表页，列表重新挂载即刷新。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft } from '@element-plus/icons-vue'

import { createPost } from '@/api/community'
import FileUpload from '@/components/FileUpload.vue'
import { useSystemStore } from '@/stores/system'

const router = useRouter()
const systemStore = useSystemStore()

const formRef = ref(null)
const submitting = ref(false)

const form = reactive({
  title: '',
  categoryId: '',
  content: '',
  images: [],
})

const categories = computed(() => systemStore.postCategories || [])

const rules = {
  title: [
    { required: true, message: '请输入标题', trigger: 'blur' },
    { max: 100, message: '标题不超过 100 个字符', trigger: 'blur' },
  ],
  categoryId: [{ required: true, message: '请选择分类', trigger: 'change' }],
  content: [{ required: true, message: '请输入正文内容', trigger: 'blur' }],
}

const canSubmit = computed(
  () => form.title.trim() && form.categoryId && form.content.trim() && !submitting.value,
)

/**
 * 提交：request 期间按钮 loading + disabled，避免重复发帖
 * @returns {Promise<void>}
 */
async function submit() {
  if (submitting.value) return
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    await createPost({
      title: form.title.trim(),
      content: form.content.trim(),
      categoryId: Number(form.categoryId),
      images: form.images.filter(Boolean),
    })
    ElMessage.success('发布成功')
    await router.replace('/community')
  } catch {
    // 400 / 401 已由拦截器提示，保留表单内容让用户修改
  } finally {
    submitting.value = false
  }
}

function cancel() {
  router.push('/community')
}

onMounted(() => {
  systemStore.fetchPostCategories()
})
</script>

<template>
  <section class="compose">
    <button class="compose__back" type="button" @click="cancel">
      <el-icon><ArrowLeft /></el-icon>
      返回论坛
    </button>

    <div class="compose__body">
      <div class="editor">
        <header class="editor__head">
          <p class="editor__eyebrow">NEW POST</p>
          <h1 class="editor__title">发布帖子</h1>
          <p class="editor__desc">把问题或经验写具体一些，更容易被看见和回复。</p>
        </header>

        <el-form
          ref="formRef"
          :model="form"
          :rules="rules"
          label-position="top"
          class="editor__form"
          @submit.prevent="submit"
        >
          <el-form-item label="标题" prop="title">
            <el-input
              v-model="form.title"
              placeholder="一句话说清你想聊什么"
              maxlength="100"
              show-word-limit
              size="large"
            />
          </el-form-item>

          <el-form-item label="分类" prop="categoryId">
            <el-select v-model="form.categoryId" placeholder="选择最合适的版块" class="editor__select">
              <el-option v-for="item in categories" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
          </el-form-item>

          <el-form-item label="正文" prop="content">
            <el-input
              v-model="form.content"
              type="textarea"
              :rows="10"
              maxlength="5000"
              show-word-limit
              placeholder="描述你的场景、已经尝试过的方法，或者想分享的心得……"
              resize="vertical"
            />
          </el-form-item>

          <el-form-item label="配图（选填）">
            <FileUpload v-model="form.images" :limit="9" />
          </el-form-item>

          <div class="editor__actions">
            <el-button size="large" @click="cancel">取消</el-button>
            <el-button
              type="primary"
              size="large"
              :loading="submitting"
              :disabled="!canSubmit"
              @click="submit"
            >
              {{ submitting ? '发布中…' : '发布帖子' }}
            </el-button>
          </div>
        </el-form>
      </div>

      <aside class="guide">
        <h2 class="guide__title">发布须知</h2>
        <ol class="guide__list">
          <li>
            <b>标题具体</b>
            <span>「求推荐适合背书的静音自习室」比「求助」更容易得到回答。</span>
          </li>
          <li>
            <b>分类准确</b>
            <span>学习方法放「经验分享」，设备与环境问题放「求助问答」。</span>
          </li>
          <li>
            <b>图片清晰</b>
            <span>最多 9 张，支持 JPG / PNG，单张不超过 5MB。</span>
          </li>
          <li>
            <b>友善交流</b>
            <span>不发布广告与人身攻击内容，违规内容会被管理员删除。</span>
          </li>
        </ol>
      </aside>
    </div>
  </section>
</template>

<style scoped>
.compose {
  padding: 24px 0 56px;
}

.compose__back {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  margin-bottom: 14px;
  padding: 4px 0;
  font-size: 12.5px;
  color: var(--text-muted);
  cursor: pointer;
  background: none;
  border: none;
  transition: color var(--duration-fast) ease;
}

.compose__back:hover {
  color: var(--color-primary);
}

.compose__body {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 268px;
  gap: 20px;
  align-items: start;
  max-width: 1040px;
}

/* ---------------- 编辑区 ---------------- */
.editor {
  padding: 24px 26px 26px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.editor__eyebrow {
  font-family: var(--font-mono);
  font-size: 10px;
  letter-spacing: 0.16em;
  color: var(--color-primary);
}

.editor__title {
  margin-top: 4px;
  font-size: 22px;
  font-weight: 700;
  letter-spacing: -0.01em;
  color: var(--text-main);
}

.editor__desc {
  margin-top: 4px;
  font-size: 12.5px;
  color: var(--text-muted);
}

.editor__form {
  margin-top: 20px;
}

.editor__form :deep(.el-form-item) {
  margin-bottom: 20px;
}

.editor__form :deep(.el-form-item__label) {
  padding-bottom: 6px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-main);
}

.editor__select {
  width: 240px;
}

.editor__actions {
  display: flex;
  gap: 10px;
  justify-content: flex-end;
  padding-top: 6px;
  border-top: 1px solid #f1f3f6;
  margin-top: 4px;
}

/* ---------------- 右侧须知 ---------------- */
.guide {
  position: sticky;
  top: 88px;
  padding: 18px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.guide__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-main);
}

.guide__list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin-top: 12px;
  counter-reset: guide;
}

.guide__list li {
  position: relative;
  padding-left: 22px;
  font-size: 12px;
  line-height: 1.65;
  color: var(--text-muted);
  counter-increment: guide;
}

.guide__list li::before {
  position: absolute;
  top: 1px;
  left: 0;
  display: grid;
  width: 16px;
  height: 16px;
  font-family: var(--font-mono);
  font-size: 9px;
  color: var(--color-primary);
  background-color: var(--color-primary-soft);
  border-radius: 50%;
  content: counter(guide);
  place-items: center;
}

.guide__list b {
  display: block;
  margin-bottom: 2px;
  font-size: 12px;
  font-weight: 600;
  color: var(--color-text-secondary);
}

@media (max-width: 960px) {
  .compose__body {
    grid-template-columns: minmax(0, 1fr);
  }

  .guide {
    position: static;
    order: -1;
  }

  .guide__list {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 12px;
  }
}

@media (max-width: 768px) {
  .compose {
    padding: 16px 0 40px;
  }

  .editor {
    padding: 18px 16px 20px;
  }

  .editor__title {
    font-size: 19px;
  }

  .editor__select {
    width: 100%;
  }

  .guide__list {
    grid-template-columns: minmax(0, 1fr);
  }

  .editor__actions {
    flex-direction: column-reverse;
  }

  .editor__actions .el-button {
    width: 100%;
    margin-left: 0;
  }
}
</style>
