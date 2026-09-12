<template>
  <el-card>
    <template #header>
      <div class="header">
        <span>举报处理</span>
        <el-radio-group v-model="status" @change="load">
          <el-radio-button value="">全部</el-radio-button>
          <el-radio-button value="PENDING">待处理</el-radio-button>
          <el-radio-button value="RESOLVED">已处理</el-radio-button>
          <el-radio-button value="REJECTED">已驳回</el-radio-button>
        </el-radio-group>
      </div>
    </template>

    <el-table :data="rows" v-loading="loading" stripe border>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column label="对象" width="140">
        <template #default="{ row }">
          <el-tag size="small" :type="row.targetType === 'RECIPE' ? 'success' : 'warning'">
            {{ row.targetType === 'RECIPE' ? '食谱' : '用户' }} #{{ row.targetId }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="reason" label="理由" min-width="200" show-overflow-tooltip />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag size="small" :type="STATUS[row.status]?.type">{{ STATUS[row.status]?.label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createdAt" label="举报时间" min-width="160" />
      <el-table-column label="操作" width="180">
        <template #default="{ row }">
          <template v-if="row.status === 'PENDING'">
            <el-button type="success" size="small" @click="handle(row, 'RESOLVED')">处理</el-button>
            <el-button type="info" size="small" @click="handle(row, 'REJECTED')">驳回</el-button>
          </template>
          <span v-else class="muted">已处理</span>
        </template>
      </el-table-column>
    </el-table>
  </el-card>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { reportApi } from '@/api/social'

const STATUS = {
  PENDING: { label: '待处理', type: 'warning' },
  RESOLVED: { label: '已处理', type: 'success' },
  REJECTED: { label: '已驳回', type: 'info' }
}

const rows = ref([])
const status = ref('PENDING')
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    rows.value = await reportApi.list(status.value || undefined)
  } finally {
    loading.value = false
  }
}

async function handle(row, action) {
  try {
    await ElMessageBox.confirm(
      `确认${action === 'RESOLVED' ? '处理' : '驳回'}举报 #${row.id}（${row.targetType === 'RECIPE' ? '食谱' : '用户'} #${row.targetId}）？`,
      '提示'
    )
    await reportApi.handle(row.id, action)
    ElMessage.success('已完成')
    load()
  } catch (e) { /* cancel */ }
}

onMounted(load)
</script>

<style scoped>
.header { display: flex; justify-content: space-between; align-items: center; }
.muted { color: #c0c4cc; font-size: 12px; }
</style>
