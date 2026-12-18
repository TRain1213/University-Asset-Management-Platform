<template>
  <label class="field">
    <span>实验室</span>
    <OptionSelect v-model="pick.labId" data-test="pick-lab" @change="searchDevices(1)" :options="labOptions" label="实验室" placeholder="全部启用实验室" />
  </label>
  <label class="field">
    <span>筛可借设备</span>
    <input v-model.trim="pick.q" data-test="pick-q" placeholder="资产编号或名称" @keyup.enter.prevent="searchDevices(1)" />
  </label>

  <button type="button" class="secondary" @click="searchDevices(1)">查询可借设备</button>
  <p v-if="pickError" class="banner banner--error" data-test="pick-error">{{ pickError }}</p>

  <div class="table-scroll" tabindex="0">
  <table class="table table--compact" data-test="pick-table">
    <thead>
      <tr>
        <th class="table__check"></th>
        <th>资产编号</th>
        <th>名称</th>
        <th>实验室</th>
        <th>类别 / 型号</th>
      </tr>
    </thead>
    <tbody>
      <tr v-if="pickLoading">
        <td colspan="5" class="table__empty">加载中…</td>
      </tr>
      <tr v-else-if="!pickItems.length">
        <td colspan="5" class="table__empty" data-test="pick-empty">没有可借设备（只列当前可借的）</td>
      </tr>
      <tr v-for="device in pickItems" :key="device.id" :data-test="'pick-row-' + device.assetNo">
        <td class="table__check">
          <input
            type="checkbox"
            :disabled="restoring || (picked.length && picked[0].labId !== device.labId) || (picked.length >= 100 && !picked.some(d => d.id === device.id))"
            :checked="picked.some((d) => String(d.id) === String(device.id))"
            :data-test="'pick-' + device.assetNo"
            @change="togglePick(device)"
          />
        </td>
        <td class="mono">{{ device.assetNo }}</td>
        <td>{{ device.name }}</td>
        <td>{{ device.labName }}</td>
        <td>{{ device.categoryName }} / {{ device.modelName }}</td>
      </tr>
    </tbody>
  </table>
  </div>

  <AppPagination v-if="pickTotal > 20" :page="pickPage" :total="pickTotal" test-prefix="pick" @change="searchDevices" />
  <p class="dialog__hint" data-test="picked-summary">{{ restoring ? '正在核对设备…' : '已选 ' + picked.length + ' 件' }} · 限同一实验室，最多 100 件</p>
  <button v-for="device in picked" :key="device.id" type="button" class="secondary"
    :aria-label="'移除 ' + device.assetNo" @click="togglePick(device)">{{ device.assetNo }} ×</button>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { listDevices } from '../api/devices'
import { describeError } from '../api/errors'

defineProps({ labOptions: Array, restoring: Boolean })
const picked = defineModel({ type: Array, required: true })
const pick = reactive({ labId: '', q: '' })
const pickItems = ref([])
const pickPage = ref(1)
const pickTotal = ref(0)
let searchSequence = 0
const pickLoading = ref(false)
const pickError = ref('')

onMounted(() => searchDevices(1))

async function searchDevices(target) {
  const sequence = ++searchSequence
  pickLoading.value = true
  pickError.value = ''
  try {
    const { data } = await listDevices({
      q: pick.q,
      labId: pick.labId,
      canBorrow: 'true',
      page: target,
      size: 20,
    })
    if (sequence !== searchSequence) return
    pickPage.value = target
    pickTotal.value = data.total
    pickItems.value = data.items
  } catch (error) {
    if (sequence !== searchSequence) return
    pickTotal.value = 0
    pickItems.value = []
    const info = describeError(error)
    pickError.value = info.message
  } finally {
    if (sequence === searchSequence) pickLoading.value = false
  }
}

function togglePick(device) {
  const at = picked.value.findIndex((d) => String(d.id) === String(device.id))
  if (at >= 0) picked.value = picked.value.filter(item => item.id !== device.id)
  else if (picked.value.length && picked.value[0].labId !== device.labId) {
    pickError.value = '请选择同一实验室的设备，或先移除已选设备。'
    return
  } else picked.value = [...picked.value, device]
  pickError.value = ''
}
</script>
