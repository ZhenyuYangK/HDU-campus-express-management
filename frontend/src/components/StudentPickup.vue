<script setup lang="ts">
import { ref } from 'vue'
import { student, type Detail } from '../api/req003'
import { ApiError } from '../api/http'
import FormField from './FormField.vue'

const props = defineProps<{ parcel?: Detail }>()
const emit = defineEmits<{ done: [parcel: Detail]; cancel: []; refresh: [message: string] }>()
const code = ref('')
const suffix = ref('')
const busy = ref(false)
const error = ref('')
const fields = ref<Record<string, string>>({})
const submissionId = crypto.randomUUID()

async function submit() {
  if (busy.value) return
  fields.value = {}
  error.value = ''
  if (!/^[a-zA-Z0-9]{6}$/.test(code.value)) fields.value.pickupCode = '请输入6位英文字母或数字'
  if (!/^[0-9]{4}$/.test(suffix.value)) fields.value.phoneSuffix = '请输入收件手机号后四位'
  if (Object.keys(fields.value).length) return
  busy.value = true
  try {
    const result = props.parcel
      ? await student.pickup(props.parcel, code.value, suffix.value)
      : await student.direct(submissionId, code.value, suffix.value)
    emit('done', result)
  } catch (e) {
    suffix.value = ''
    if (!(e instanceof ApiError) || !e.status || e.status >= 500) {
      error.value = '暂时无法确认出库结果，请核对包裹或使用原取件信息重试。'
    } else if (e.status === 400) {
      fields.value = e.fields
      error.value = '核验失败，本次未出库。'
    } else if (props.parcel && [403, 404, 409].includes(e.status)) {
      emit('refresh', e.message)
    } else {
      error.value = e.message
    }
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <form class="panel form-panel" autocomplete="off" @submit.prevent="submit">
    <h2>核验取件信息</h2>
    <p v-if="parcel">{{ parcel.companyName }} · {{ parcel.trackingNo }}</p>
    <p>到站后输入取件信息，核验通过后立即出库。连续输错5次将暂停自助取件10分钟。</p>
    <fieldset :disabled="busy">
      <FormField v-model="code" label="取件码" :error="fields.pickupCode" autocomplete="off"
        hint="在「我的包裹」查看6位取件码，不含层位。" focus />
      <FormField v-model="suffix" label="收件手机号后四位" :error="fields.phoneSuffix"
        type="password" inputmode="numeric" autocomplete="off" />
    </fieldset>
    <p v-if="error" role="alert" class="error">{{ error }}</p>
    <div class="actions">
      <button class="quiet" type="button" :disabled="busy" @click="emit('cancel')">取消</button>
      <button class="primary" :disabled="busy">{{ busy ? '核验中…' : '核验并确认取件' }}</button>
    </div>
  </form>
</template>

<style scoped>
fieldset { display: grid; gap: 16px; border: 0; margin: 18px 0; padding: 0; min-width: 0; }
</style>
