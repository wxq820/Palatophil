<template>
  <div class="page">
    <el-row :gutter="16">
      <el-col :span="6"><el-card>用户总数<strong> {{ stats.userCount }}</strong></el-card></el-col>
      <el-col :span="6"><el-card>食谱总数<strong> {{ stats.recipeCount }}</strong></el-card></el-col>
      <el-col :span="6"><el-card>会话总数<strong> {{ stats.sessionCount }}</strong></el-card></el-col>
      <el-col :span="6"><el-card>采购单<strong> {{ stats.orderCount }}</strong></el-card></el-col>
    </el-row>
    <el-card style="margin-top: 16px;">
      <p>欢迎使用无定珍后台。当前进度：M3 协同会话已完成，K 系数换算页已上线。</p>
      <p>当前进度：M6 收尾功能已上线（历史版本/注销/单位换算/导出/社交）。</p>
    </el-card>
  </div>
</template>

<script setup>
import { reactive, onMounted } from 'vue'
import { statsApi } from '@/api/stats'

const stats = reactive({ userCount: '-', recipeCount: '-', sessionCount: '-', orderCount: '-' })

onMounted(async () => {
  try {
    const d = await statsApi.overview()
    stats.userCount = d.userCount ?? 0
    stats.recipeCount = d.recipeCount ?? 0
    stats.sessionCount = d.sessionCount ?? 0
    stats.orderCount = d.orderCount ?? 0
  } catch (e) { /* ignore */ }
})
</script>

<style scoped>
.page { padding: 0; }
</style>
