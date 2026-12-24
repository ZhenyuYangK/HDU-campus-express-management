<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { parcels } from '../../api/req002'
import { shanghai } from '../../composables/useParcelAction'
import { statuses, type Detail, type Receipt } from '../../types/inbounds'

const props = defineProps<{ receipt: Receipt }>()
defineEmits<{ next: [] }>()
const current = ref<Detail>()
const checking = ref(false)
const printing = ref(false)
const message = ref('')
const failed = ref(false)
const printable = computed(() => current.value?.record.packageStatus === 'PENDING_PICKUP' && !!current.value.pickupCode)
let active = true

// A successful replay describes the original write. Only a fresh detail can authorize a label.
async function verify(forPrint = false) {
  if (checking.value) return
  const before = current.value
  checking.value = true
  failed.value = false
  message.value = ''
  try {
    const latest = await parcels.detail(props.receipt.inboundNo)
    if (!active) return
    current.value = latest
    if (!printable.value) {
      message.value = latest.record.packageStatus === 'PENDING_PICKUP'
        ? '未能取得有效取件码，请重新核对。'
        : '当前包裹已暂停取件或已办结，不能打印标签。'
      return
    }
    const previous = before?.record ?? props.receipt
    if (latest.record.version !== previous.version || latest.record.locationCode !== previous.locationCode
        || latest.pickupCode !== (before?.pickupCode ?? props.receipt.pickupCode)) {
      message.value = '包裹信息已变化，已更新标签。请核对后再点击打印标签。'
      return
    }
    if (forPrint && before) {
      printing.value = true
      await nextTick()
      if (active) window.print()
    }
  } catch {
    current.value = undefined
    failed.value = true
    message.value = '入库已成功，暂时无法核对标签。请重新核对，无需重复入库。'
  } finally {
    printing.value = false
    checking.value = false
  }
}
onMounted(() => verify())
onBeforeUnmount(() => { active = false })
</script>

<template>
  <section class="panel parcel-success">
    <div>
      <h2 role="status">入库成功<span v-if="current"> · {{ current.record.linkStatus }}</span></h2>
      <p>入库编号　{{ receipt.inboundNo }}</p>
      <template v-if="current">
        <p>{{ current.record.companyName }}　{{ current.record.trackingNo }}</p>
        <p>当前状态　{{ statuses[current.record.packageStatus] }}</p>
      </template>
      <p>到站时间　{{ shanghai(receipt.eventTime) }}</p>
      <p v-if="checking" role="status">正在核对当前包裹信息…</p>
      <p v-else-if="message" :class="failed ? 'error' : 'notice'" :role="failed ? 'alert' : 'status'">{{ message }}</p>
      <div class="actions">
        <button v-if="printable" class="quiet" :disabled="checking" @click="verify(true)">打印标签</button>
        <button v-else class="quiet" :disabled="checking" @click="verify()">重新核对</button>
        <button class="primary" @click="$emit('next')">继续入库</button>
      </div>
    </div>
    <section v-if="current && printable && (!checking || printing)" class="pickup-label"
      :class="{ 'print-verified': printing }" aria-label="取件码标签预览">
      <div>取件码</div><strong>{{ current.pickupCode }}</strong>
      <b>存放位置　{{ current.record.locationCode }}</b>
      <div>{{ current.record.inboundNo }}</div>
    </section>
  </section>
</template>
