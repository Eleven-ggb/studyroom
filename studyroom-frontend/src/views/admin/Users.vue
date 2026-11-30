<script setup>
/**
 * 用户管理（B03 / B04）
 *
 * 封禁由后端同事务批量取消该用户全部「待使用」预约，解封不会恢复，
 * 因此封禁前必须把影响写在确认弹窗里。
 */
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Lock, Search, Unlock } from '@element-plus/icons-vue'

import { getUsers, updateUserStatus } from '@/api/admin/users'
import { usePagedList } from '@/composables/usePagedList'
import { bizCodeOf } from '@/utils/biz'
import { accountTagClass } from '@/utils/tag'
import { dateTimeFormat } from '@/utils/time'

const filters = reactive({ name: '', accountStatus: '' })

const { rows, total, loading, page, pageSize, load, search, onPageChange, onSizeChange } =
  usePagedList({
    fetcher: getUsers,
    params: () => {
      const params = {}
      const name = filters.name.trim()
      if (name) params.name = name
      if (filters.accountStatus !== '') params.accountStatus = filters.accountStatus
      return params
    },
  })

function reset() {
  filters.name = ''
  filters.accountStatus = ''
  search()
}

/* ==========================================================================
   封禁 / 解封
   ========================================================================== */

const togglingId = ref(null)

/**
 * @param {object} row
 * @returns {Promise<void>}
 */
async function toggleBan(row) {
  const banning = row.accountStatus !== 0
  const label = row.name || row.username || `用户 ${row.id}`

  try {
    if (banning) {
      await ElMessageBox.confirm(
        `封禁「${label}」后：\n\n· 该用户将立即无法登录与预约\n· 其所有「待使用」预约会被系统自动取消，且解封后不会恢复\n\n确定封禁？`,
        '封禁用户',
        {
          type: 'warning',
          confirmButtonText: '确认封禁',
          cancelButtonText: '取消',
          confirmButtonClass: 'el-button--danger',
          closeOnClickModal: false,
        },
      )
    } else {
      await ElMessageBox.confirm(`确定解除「${label}」的封禁？解封后被取消的预约不会恢复。`, '解封用户', {
        type: 'info',
        confirmButtonText: '确认解封',
        cancelButtonText: '取消',
      })
    }
  } catch {
    return
  }

  togglingId.value = row.id
  try {
    await updateUserStatus(row.id, banning ? 0 : 1, { silent: true })
    ElMessage.success(banning ? '用户已封禁，相关待使用预约已取消' : '用户已解封')
    await load()
  } catch (error) {
    const code = bizCodeOf(error)
    if (code === 1003) ElMessage.warning('该账号已被封禁')
    else ElMessage.error(error?.bizMessage || '操作失败，请稍后重试')
  } finally {
    togglingId.value = null
  }
}

onMounted(load)
</script>

<template>
  <section class="ap">
    <header class="ap__head">
      <div>
        <h1 class="ap__title">用户管理</h1>
      </div>
    </header>

    <div class="ap-filter">
      <el-input
        v-model="filters.name"
        class="ap-filter__input"
        placeholder="搜索用户昵称"
        clearable
        :prefix-icon="Search"
        @keyup.enter="search"
        @clear="search"
      />
      <el-select
        v-model="filters.accountStatus"
        class="ap-filter__select"
        placeholder="全部状态"
        clearable
        @change="search"
      >
        <el-option label="正常" :value="1" />
        <el-option label="封禁" :value="0" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>

    <div class="ap-table">
      <el-table v-loading="loading" :data="rows" row-key="id">
        <template #empty>
          <el-empty description="暂无用户" :image-size="80" />
        </template>

        <el-table-column prop="id" label="ID" width="80" />

        <el-table-column label="用户" min-width="240">
          <template #default="{ row }">
            <div class="ap-cell">
              <span
                class="ap-thumb useravatar"
                :style="row.avatar ? { backgroundImage: `url(${row.avatar})` } : null"
              >
                {{ row.avatar ? '' : (row.name || row.username || '?').slice(0, 1) }}
              </span>
              <div class="ap-cell__text">
                <p class="username">{{ row.name || '未设置昵称' }}</p>
                <!-- <p class="ap-cell__sub">@{{ row.username }}</p> -->
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="手机号" width="150">
          <template #default="{ row }">
            <span class="ap-mono">{{ row.phone || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag size="small" :class="accountTagClass(row.accountStatus)">
              {{ row.accountStatus === 1 ? '正常' : '封禁' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="注册时间" width="170">
          <template #default="{ row }">
            <span class="ap-mono">{{ dateTimeFormat(row.createTime) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="120" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              :type="row.accountStatus === 1 ? 'danger' : 'success'"
              link
              size="small"
              :icon="row.accountStatus === 1 ? Lock : Unlock"
              :loading="togglingId === row.id"
              @click="toggleBan(row)"
            >
              {{ row.accountStatus === 1 ? '封禁' : '解封' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <footer class="ap-table__foot">
        <span class="ap-table__total">共 {{ total }} 位用户</span>
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="sizes, prev, pager, next, jumper"
          background
          @current-change="onPageChange"
          @size-change="onSizeChange"
        />
      </footer>
    </div>
  </section>
</template>

<style scoped>
.useravatar {
  background-position: center;
  background-size: cover;
}

.username {
  overflow: hidden;
  font-size: 14px;
  font-weight: 500;
  line-height: 1.3;
  line-height: 1.3;
  color: var(--text-main);
  white-space: nowrap;
  text-overflow: ellipsis;
}
</style>
