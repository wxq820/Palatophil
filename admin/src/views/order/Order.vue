<template>
  <el-card>
    <template #header>采购单管理</template>
    <el-table :data="rows" v-loading="loading" stripe border>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="title" label="标题" min-width="180" show-overflow-tooltip />
      <el-table-column prop="ownerNickname" label="创建者" width="110" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="STATUS[row.status]?.type" size="small">{{ STATUS[row.status]?.label || row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="食材数" width="90">
        <template #default="{ row }">{{ row.itemCount || 0 }}</template>
      </el-table-column>
      <el-table-column label="已录价合计" width="120">
        <template #default="{ row }">¥{{ row.actualCost }}</template>
      </el-table-column>
      <el-table-column prop="createdAt" label="创建时间" min-width="160" />
      <el-table-column label="操作" width="90">
        <template #default="{ row }">
          <el-button type="primary" size="small" @click="view(row)">查看</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-model:current-page="page"
      v-model:page-size="size"
      :total="total"
      :page-sizes="[10, 20, 50]"
      layout="total, sizes, prev, pager, next"
      style="margin-top: 16px; justify-content: flex-end"
      @current-change="(p) => load(p)"
      @size-change="(s) => { size = s; load(1) }"
    />
  </el-card>

  <el-dialog v-model="detailVisible" :title="current?.title || '采购单详情'" width="680px" top="6vh">
    <div v-if="current">
      <p>
        <strong>状态：</strong>{{ STATUS[current.status]?.label || current.status }}
        | <strong>创建者：</strong>{{ current.ownerNickname }}
        | <strong>创建时间：</strong>{{ current.createdAt }}
      </p>
      <el-table :data="current.items" size="small" border>
        <el-table-column prop="ingredientName" label="食材" min-width="120" />
        <el-table-column label="用量" width="100">
          <template #default="{ row }">{{ row.amountG }} g</template>
        </el-table-column>
        <el-table-column label="单价(元/500g)" width="130">
          <template #default="{ row }">{{ row.unitPrice > 0 ? row.unitPrice : '—' }}</template>
        </el-table-column>
        <el-table-column label="小计" width="100">
          <template #default="{ row }">{{ row.subtotal > 0 ? '¥' + row.subtotal : '—' }}</template>
        </el-table-column>
        <el-table-column label="已购" width="70">
          <template #default="{ row }">{{ row.purchased ? '✓' : '' }}</template>
        </el-table-column>
      </el-table>
      <p style="text-align: right; margin-top: 12px">
        <strong>已录价合计：</strong><span style="color: #e6732e; font-weight: 600">¥{{ current.actualCost }}</span>
      </p>
      <p class="muted">后台为只读视图；单价录入与勾选请在小程序端操作</p>
    </div>
  </el-dialog>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { orderApi } from '@/api/stats'

const STATUS = {
  OPEN: { label: '待确认', type: 'warning' },
  CONFIRMED: { label: '已确认', type: 'primary' },
  ARCHIVED: { label: '已归档', type: 'info' }
}

const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const loading = ref(false)
const detailVisible = ref(false)
const current = ref(null)

async function load(p) {
  if (p) page.value = p
  loading.value = true
  try {
    const data = await orderApi.all({ page: page.value, size: size.value })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

async function view(row) {
  try {
    current.value = await orderApi.detail(row.id)
    detailVisible.value = true
  } catch (e) { /* ignore */ }
}

onMounted(() => load(1))
</script>

<style scoped>
.muted { color: #c0c4cc; font-size: 12px; }
</style>
