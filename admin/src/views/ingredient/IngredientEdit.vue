<template>
  <el-card>
    <template #header>
      <span>{{ isEdit ? '编辑食材' : '新建食材' }}</span>
    </template>

    <el-form ref="formRef" :model="form" :rules="rules" label-width="100px" style="max-width: 600px">
      <el-form-item label="食材名称" prop="name">
        <el-input v-model="form.name" placeholder="如：西红柿" />
      </el-form-item>

      <el-form-item label="分类" prop="category">
        <el-select v-model="form.category" placeholder="请选择分类" style="width: 100%">
          <el-option v-for="c in CATEGORIES" :key="c.value" :label="c.label" :value="c.value" />
        </el-select>
      </el-form-item>

      <el-form-item label="别名" prop="aliases">
        <el-input
          v-model="aliasesInput"
          type="textarea"
          :rows="2"
          placeholder="多个别名用逗号分隔，如：番茄, 洋柿子"
        />
      </el-form-item>

      <el-form-item label="密度 kg/L" prop="unitDensity">
        <el-input-number v-model="form.unitDensity" :min="0.001" :max="10" :precision="3" style="width: 100%" />
        <div class="form-tip">液态食材使用，如牛奶=1.03，蜂蜜=1.41。默认为 1.000</div>
      </el-form-item>

      <el-form-item v-if="isEdit && current">
        <el-tag :type="current.isSystem === 1 ? 'success' : 'info'" size="small">
          {{ current.isSystem === 1 ? '系统食材' : '用户食材' }}
        </el-tag>
        <el-tag :type="AUDIT_STATUS[current.auditStatus]?.type" size="small" style="margin-left: 8px">
          {{ AUDIT_STATUS[current.auditStatus]?.label }}
        </el-tag>
      </el-form-item>

      <el-form-item>
        <el-button type="primary" :loading="saving" @click="onSave">保存</el-button>
        <el-button @click="onCancel">取消</el-button>
      </el-form-item>
    </el-form>
  </el-card>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ingredientApi, CATEGORIES, AUDIT_STATUS } from '@/api/ingredient'

const router = useRouter()
const route = useRoute()
const formRef = ref()
const saving = ref(false)
const current = ref(null)

const isEdit = computed(() => !!route.query.id)
const editId = computed(() => route.query.id ? Number(route.query.id) : null)

const form = reactive({
  name: '',
  category: '',
  unitDensity: 1.0
})

const aliasesInput = ref('')

const rules = {
  name: [
    { required: true, message: '请输入食材名称', trigger: 'blur' },
    { min: 1, max: 64, message: '名称不超过 64 字符', trigger: 'blur' }
  ],
  category: [{ required: true, message: '请选择分类', trigger: 'change' }]
}

function parseAliases(raw) {
  if (!raw || !Array.isArray(raw)) return ''
  return raw.join('、')
}

function buildAliases(str) {
  if (!str || !str.trim()) return []
  return str.split(/[,，、]/).map(s => s.trim()).filter(Boolean)
}

async function loadDetail() {
  if (!editId.value) return
  try {
    current.value = await ingredientApi.detail(editId.value)
    form.name = current.value.name || ''
    form.category = current.value.category || ''
    form.unitDensity = current.value.unitDensity || 1.0
    aliasesInput.value = parseAliases(current.value.aliases)
  } catch (e) {
    ElMessage.error('加载失败')
    router.push('/ingredient')
  }
}

async function onSave() {
  await formRef.value.validate()
  saving.value = true
  try {
    const payload = {
      name: form.name.trim(),
      category: form.category,
      unitDensity: form.unitDensity,
      aliases: buildAliases(aliasesInput.value)
    }
    if (isEdit.value) {
      await ingredientApi.update(editId.value, payload)
      ElMessage.success('已更新')
    } else {
      await ingredientApi.create(payload)
      ElMessage.success('已创建')
    }
    router.push('/ingredient')
  } finally {
    saving.value = false
  }
}

function onCancel() {
  router.push('/ingredient')
}

onMounted(() => loadDetail())
</script>

<style scoped>
.form-tip { font-size: 12px; color: #888; margin-top: 4px; }
</style>
