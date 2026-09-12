<template>
  <el-card>
    <template #header>
      <div class="header">
        <span>公共标签管理</span>
        <div class="filters">
          <el-input v-model="newName" placeholder="新标签名" style="width: 200px" @keyup.enter="create" />
          <el-button type="success" @click="create">新建公共标签</el-button>
        </div>
      </div>
    </template>

    <el-table :data="rows" v-loading="loading" stripe border>
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="name" label="标签名" min-width="160" />
      <el-table-column label="类型" width="120">
        <template #default="{ row }">
          <el-tag size="small" :type="row.tagScope === 'PUBLIC' ? 'success' : 'info'">
            {{ row.tagScope === 'PUBLIC' ? '公共' : '私人' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="系统" width="90">
        <template #default="{ row }">{{ row.isSystem ? '是' : '否' }}</template>
      </el-table-column>
      <el-table-column prop="createdAt" label="创建时间" min-width="160" />
      <el-table-column label="操作" width="160">
        <template #default="{ row }">
          <template v-if="row.tagScope === 'PUBLIC'">
            <el-button type="primary" size="small" @click="rename(row)">重命名</el-button>
            <el-button type="danger" size="small" @click="remove(row)">删除</el-button>
          </template>
          <span v-else class="muted">私人标签不可管理</span>
        </template>
      </el-table-column>
    </el-table>
  </el-card>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { tagApi } from '@/api/social'

const rows = ref([])
const loading = ref(false)
const newName = ref('')

async function load() {
  loading.value = true
  try {
    rows.value = await tagApi.list()
  } finally {
    loading.value = false
  }
}

async function create() {
  if (!newName.value.trim()) return ElMessage.warning('请输入标签名')
  try {
    await tagApi.createPublic(newName.value.trim())
    ElMessage.success('已创建')
    newName.value = ''
    load()
  } catch (e) { /* ignore */ }
}

async function rename(row) {
  try {
    const { value } = await ElMessageBox.prompt('新名称', '重命名标签', { inputValue: row.name })
    if (value?.trim()) {
      await tagApi.rename(row.id, value.trim())
      ElMessage.success('已重命名')
      load()
    }
  } catch (e) { /* cancel */ }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(`确认删除标签「${row.name}」？`, '提示', { type: 'warning' })
    await tagApi.remove(row.id)
    ElMessage.success('已删除')
    load()
  } catch (e) { /* cancel */ }
}

onMounted(load)
</script>

<style scoped>
.header { display: flex; justify-content: space-between; align-items: center; }
.filters { display: flex; gap: 8px; }
.muted { color: #c0c4cc; font-size: 12px; }
</style>
