<script setup>
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { sampleFields } from '../samples/sampleData'

// 可复用表单样板（S02-3）：必填校验 + 提交中状态 + 失败后保留已填内容并恢复按钮。
// 提交动作是本地模拟（setTimeout），不向任何接口发送请求；成功与失败都不写数据库。
const props = defineProps({
  title: { type: String, default: '表单样板' },
  fields: { type: Array, default: () => sampleFields },
  submitDelay: { type: Number, default: 600 },
})

const formRef = ref(null)
const submitting = ref(false)
const mockFail = ref(true)
const lastOutcome = ref('')
const model = ref({})

function buildModel() {
  const next = {}
  props.fields.forEach((field) => {
    next[field.key] = field.kind === 'number' ? null : ''
  })
  model.value = next
}
buildModel()

function validatePositiveInt(rule, value, callback) {
  if (value === null || value === undefined || value === '') return callback()
  if (!Number.isInteger(value) || value <= 0) return callback(new Error('数量须为正整数'))
  return callback()
}

const rules = computed(() => {
  const out = {}
  props.fields.forEach((field) => {
    if (!field.required) return
    const base = { required: true, message: '请填写' + field.label, trigger: 'blur' }
    if (field.pattern) {
      out[field.key] = [base, { pattern: new RegExp(field.pattern), message: field.patternMessage || '格式不正确', trigger: 'blur' }]
    } else if (field.kind === 'number') {
      out[field.key] = [base, { validator: validatePositiveInt, trigger: 'blur' }]
    } else {
      out[field.key] = [base]
    }
  })
  return out
})

// 模拟提交：按开关决定成功或失败；两者都不发请求。
function mockSubmit() {
  return new Promise((resolve, reject) => {
    setTimeout(() => {
      if (mockFail.value) {
        reject(Object.assign(new Error('提交失败（模拟）'), { code: 'MOCK_FAIL' }))
      } else {
        resolve({ ok: true })
      }
    }, props.submitDelay)
  })
}

async function onSubmit() {
  if (submitting.value) return
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch (invalid) {
    lastOutcome.value = '校验未通过：必填项或格式有误'
    ElMessage({ type: 'error', message: '请先修正标红的字段', grouping: true })
    return
  }
  submitting.value = true
  lastOutcome.value = ''
  try {
    await mockSubmit()
    lastOutcome.value = '提交成功（模拟，未发送请求、未写库）'
    ElMessage({ type: 'success', message: '提交成功（模拟）', grouping: true })
  } catch (error) {
    // 失败时不清空 model：已填写内容原样保留，便于直接重试。
    lastOutcome.value = '提交失败（模拟）：已填内容保留，可再次提交'
    ElMessage({ type: 'error', message: '提交失败（模拟）：' + (error && error.code ? error.code : 'MOCK_FAIL'), grouping: true })
  } finally {
    submitting.value = false
  }
}

function onReset() {
  if (formRef.value) formRef.value.clearValidate()
  buildModel()
  lastOutcome.value = ''
}
</script>

<template>
  <section class="sample-block">
    <header class="sample-block__head">
      <h2 class="sample-block__title">{{ title }}</h2>
      <el-tag type="warning" size="small" effect="plain" data-test="mock-tag">提交为本地模拟 · 不发请求</el-tag>
    </header>

    <el-form ref="formRef" :model="model" :rules="rules" label-width="96px" size="default" data-test="form">
      <el-form-item
        v-for="field in fields"
        :key="field.key"
        :label="field.label"
        :prop="field.key"
        :data-test="'item-' + field.key"
      >
        <el-input-number
          v-if="field.kind === 'number'"
          v-model="model[field.key]"
          :min="1"
          :controls="false"
          :placeholder="field.placeholder"
          :data-test="'input-' + field.key"
        />
        <el-input
          v-else
          v-model="model[field.key]"
          :placeholder="field.placeholder"
          :data-test="'input-' + field.key"
        />
      </el-form-item>

      <el-form-item label="模拟失败">
        <el-switch v-model="mockFail" data-test="mock-fail" active-text="开（默认）" inactive-text="关" />
      </el-form-item>

      <el-form-item>
        <el-button type="primary" :loading="submitting" data-test="submit" @click="onSubmit">提交</el-button>
        <el-button data-test="reset-form" @click="onReset">重置表单</el-button>
        <span class="outcome" data-test="outcome">{{ lastOutcome }}</span>
      </el-form-item>
    </el-form>
  </section>
</template>

<style scoped>
.sample-block {
  border: 1px solid var(--line);
  border-radius: var(--radius);
  padding: 14px 16px 16px;
}

.sample-block__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.sample-block__title {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--accent);
}

.outcome {
  margin-left: 8px;
  font-size: 12px;
  color: var(--muted);
}
</style>