<template>
  <div>
    <el-card>
      <template #header>
        <span>{{ isEdit ? '编辑食谱' : '新建食谱' }}</span>
      </template>

      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-row :gutter="20">
          <el-col :span="14">
            <el-form-item label="食谱名" prop="name">
              <el-input v-model="form.name" placeholder="如：西红柿炒蛋" />
            </el-form-item>
          </el-col>
          <el-col :span="4">
            <el-form-item label="份数" prop="servings">
              <el-input-number v-model="form.servings" :min="1" :max="99" />
            </el-form-item>
          </el-col>
          <el-col :span="6">
            <el-form-item label="可见性" prop="visibility">
              <el-radio-group v-model="form.visibility">
                <el-radio value="PRIVATE">私有</el-radio>
                <el-radio value="PUBLIC">公开</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item label="描述" prop="description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="2"
            placeholder="可选，介绍这道菜的特点"
          />
        </el-form-item>

        <el-form-item label="标签" prop="tagIds">
          <el-select v-model="form.tagIds" multiple placeholder="选择标签" style="width: 100%">
            <el-option v-for="t in tags" :key="t.id" :label="t.name" :value="t.id" />
          </el-select>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card style="margin-top: 16px">
      <template #header>
        <div class="header">
          <span>食材块</span>
          <el-button type="primary" size="small" @click="onAddBlock">添加食材块</el-button>
        </div>
      </template>

      <div v-if="!form.blocks.length" class="empty-tip">请添加至少 1 个食材块</div>

      <div v-for="(b, idx) in form.blocks" :key="b.tmpId" class="block">
        <el-row :gutter="12" align="middle">
          <el-col :span="6">
            <el-input v-model="b.name" placeholder="块名称，如：主料 / 酱料" />
          </el-col>
          <el-col :span="5">
            <el-select v-model="b.blockType" style="width: 100%">
              <el-option label="单食材" value="SINGLE" />
              <el-option label="多食材" value="MULTI" />
            </el-select>
          </el-col>
          <el-col :span="5">
            <el-input-number v-model="b.sortOrder" :min="0" placeholder="排序" />
          </el-col>
          <el-col :span="8" style="text-align: right">
            <el-button type="primary" size="small" @click="onAddIngredient(idx)">添加食材</el-button>
            <el-button type="danger" size="small" @click="onRemoveBlock(idx)">删除块</el-button>
          </el-col>
        </el-row>

        <el-table :data="b.ingredients" border size="small" style="margin-top: 12px">
          <el-table-column label="食材" min-width="200">
            <template #default="{ row: ing }">
              <el-select
                v-model="ing.ingredientId"
                filterable
                placeholder="搜索食材名"
                style="width: 100%"
                @change="(v) => onPickIngredient(b, ing, v)"
              >
                <el-option
                  v-for="i in ingredientOptions"
                  :key="i.id"
                  :label="i.name"
                  :value="i.id"
                >
                  <span style="float: left">{{ i.name }}</span>
                  <span style="float: right; color: #999; font-size: 12px">
                    {{ categoryLabel(i.category) }}
                  </span>
                </el-option>
              </el-select>
            </template>
          </el-table-column>

          <el-table-column label="克数 (g)" width="120">
            <template #default="{ row: ing }">
              <el-input-number v-model="ing.amountG" :min="0.1" :max="100000" :precision="1" :step="1" />
            </template>
          </el-table-column>

          <el-table-column label="锚点" width="80" align="center">
            <template #default="{ row: ing }">
              <el-radio v-model="b.anchorId" :value="ing.tmpId" @change="onSetAnchor(b, ing)">
                ★
              </el-radio>
            </template>
          </el-table-column>

          <el-table-column label="备注" min-width="160">
            <template #default="{ row: ing }">
              <el-input v-model="ing.note" size="small" placeholder="可选" />
            </template>
          </el-table-column>

          <el-table-column label="操作" width="80" fixed="right">
            <template #default="{ row: ing }">
              <el-button type="danger" size="small" link @click="onRemoveIngredient(b, ing)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="actions">
        <el-button type="primary" :loading="saving" @click="onSave">保存</el-button>
        <el-button @click="onCancel">取消</el-button>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/utils/request'
import { recipeApi } from '@/api/recipe'
import { ingredientApi, CATEGORIES } from '@/api/ingredient'

const router = useRouter()
const route = useRoute()
const formRef = ref()
const saving = ref(false)
const ingredientOptions = ref([])
const tags = ref([])
const current = ref(null)

const isEdit = computed(() => !!route.query.id)
const editId = computed(() => route.query.id ? Number(route.query.id) : null)

let tmpCounter = 1
function nextTmp() {
  return `t${tmpCounter++}`
}

const form = reactive({
  name: '',
  description: '',
  servings: 2,
  visibility: 'PRIVATE',
  tagIds: [],
  blocks: [
    { tmpId: nextTmp(), name: '主料', blockType: 'SINGLE', sortOrder: 1, anchorId: null, ingredients: [] }
  ]
})

const rules = {
  name: [{ required: true, message: '请输入食谱名', trigger: 'blur' }],
  servings: [{ required: true, message: '请输入份数', trigger: 'blur' }],
  visibility: [{ required: true, message: '请选择可见性', trigger: 'change' }]
}

function categoryLabel(code) {
  return CATEGORIES.find(c => c.value === code)?.label || code
}

async function loadIngredients() {
  try {
    const data = await ingredientApi.page({ page: 1, size: 500, auditStatus: 4 })
    ingredientOptions.value = data.records || []
  } catch (e) { /* ignore */ }
}

async function loadTags() {
  try {
    const data = await request.get('/recipe-tags')
    tags.value = Array.isArray(data) ? data : (data || [])
  } catch (e) {
    tags.value = []
  }
}

async function loadDetail() {
  if (!editId.value) return
  try {
    const detail = await recipeApi.detail(editId.value)
    current.value = detail
    form.name = detail.name || ''
    form.description = detail.description || ''
    form.servings = detail.servings || 2
    form.visibility = detail.visibility || 'PRIVATE'
    form.tagIds = (detail.tags || []).map(t => t.id)

    form.blocks = (detail.blocks || []).map(b => {
      const ingredients = (b.ingredients || []).map(i => ({
        tmpId: nextTmp(),
        ingredientId: i.ingredientId,
        amountG: i.amountG,
        isAnchor: i.isAnchor || 0,
        note: i.note || ''
      }))
      const anchor = ingredients.find(i => i.isAnchor === 1)
      return {
        tmpId: nextTmp(),
        id: b.id,
        name: b.name,
        blockType: b.blockType || 'SINGLE',
        sortOrder: b.sortOrder || 0,
        anchorId: anchor ? anchor.tmpId : null,
        ingredients
      }
    })
    if (!form.blocks.length) {
      form.blocks = [{ tmpId: nextTmp(), name: '主料', blockType: 'SINGLE', sortOrder: 1, anchorId: null, ingredients: [] }]
    }
  } catch (e) {
    ElMessage.error('加载食谱失败')
    router.push('/recipe')
  }
}

function onAddBlock() {
  form.blocks.push({
    tmpId: nextTmp(),
    name: `辅料${form.blocks.length + 1}`,
    blockType: 'SINGLE',
    sortOrder: form.blocks.length + 1,
    anchorId: null,
    ingredients: []
  })
}

function onRemoveBlock(idx) {
  ElMessageBox.confirm('确认删除该食材块？', '提示', { type: 'warning' })
    .then(() => {
      form.blocks.splice(idx, 1)
      if (!form.blocks.length) {
        form.blocks.push({ tmpId: nextTmp(), name: '主料', blockType: 'SINGLE', sortOrder: 1, anchorId: null, ingredients: [] })
      }
    })
    .catch(() => {})
}

function onAddIngredient(blockIdx) {
  form.blocks[blockIdx].ingredients.push({
    tmpId: nextTmp(),
    ingredientId: null,
    amountG: 0,
    isAnchor: 0,
    note: ''
  })
}

function onRemoveIngredient(block, ing) {
  block.ingredients = block.ingredients.filter(i => i.tmpId !== ing.tmpId)
  if (block.anchorId === ing.tmpId) block.anchorId = null
}

function onPickIngredient(block, ing, val) {
  ing.ingredientId = val
}

function onSetAnchor(block, ing) {
  block.ingredients.forEach(i => {
    i.isAnchor = i.tmpId === ing.tmpId ? 1 : 0
  })
  block.anchorId = ing.tmpId
}

function buildPayload() {
  return {
    name: form.name.trim(),
    description: form.description || '',
    visibility: form.visibility,
    servings: Number(form.servings) || 1,
    blocks: form.blocks.map((b, idx) => ({
      name: (b.name || '主料').trim(),
      blockType: b.blockType || 'SINGLE',
      sortOrder: b.sortOrder == null ? idx : Number(b.sortOrder),
      ingredients: b.ingredients
        .filter(i => i.ingredientId && i.amountG)
        .map(i => ({
          ingredientId: i.ingredientId,
          amountG: Number(i.amountG),
          isAnchor: i.isAnchor || 0,
          note: i.note || ''
        }))
    })),
    tagIds: form.tagIds || []
  }
}

function validate() {
  if (!form.name.trim()) {
    ElMessage.warning('请输入食谱名')
    return false
  }
  const totalIng = form.blocks.reduce((sum, b) => sum + b.ingredients.filter(i => i.ingredientId && i.amountG).length, 0)
  if (totalIng === 0) {
    ElMessage.warning('请至少添加 1 个食材')
    return false
  }
  for (const b of form.blocks) {
    const anchs = b.ingredients.filter(i => i.isAnchor === 1)
    if (anchs.length > 1) {
      ElMessage.warning(`块「${b.name}」只能有 1 个锚点食材`)
      return false
    }
  }
  return true
}

async function onSave() {
  await formRef.value.validate()
  if (!validate()) return
  saving.value = true
  try {
    const payload = buildPayload()
    if (isEdit.value) {
      await recipeApi.update(editId.value, payload)
      ElMessage.success('已更新')
    } else {
      await recipeApi.create(payload)
      ElMessage.success('已创建')
    }
    router.push('/recipe')
  } finally {
    saving.value = false
  }
}

function onCancel() {
  router.push('/recipe')
}

onMounted(async () => {
  await Promise.all([loadIngredients(), loadTags(), loadDetail()])
})
</script>

<style scoped>
.header { display: flex; justify-content: space-between; align-items: center; }
.empty-tip { color: #999; padding: 24px 0; text-align: center; }
.block { padding: 16px; border: 1px solid #ebeef5; border-radius: 6px; margin-bottom: 16px; background: #fafafa; }
.actions { margin-top: 24px; text-align: center; }
</style>
