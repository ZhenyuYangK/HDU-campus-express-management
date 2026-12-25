<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import FormField from '../../components/FormField.vue'
import { shipmentsApi } from '../../api/req004'
import { ApiError } from '../../api/http'
import { shanghai } from '../../composables/useParcelAction'
import { shipmentStatuses, type ShipmentDetail } from '../../types/shipments'
import '../../styles/inbound.css'

const router = useRouter()
const submitToken = ref(crypto.randomUUID())
const form = reactive({
  senderName: '',
  senderPhone: '',
  recipientName: '',
  recipientPhone: '',
  recipientAddress: '',
  itemDescription: '',
})
const busy = ref(false)
const error = ref('')
const fields = ref<Record<string, string>>({})
const created = ref<ShipmentDetail>()

function validateLocal(): Record<string, string> {
  const errs: Record<string, string> = {}
  const checkText = (key: keyof typeof form, max: number, label: string) => {
    const trimmed = form[key].trim()
    if (!trimmed) errs[key] = `请填写${label}`
    else if ([...trimmed].length > max) errs[key] = `去掉首尾空白后不能超过${max}个字符`
  }
  const checkPhone = (key: 'senderPhone' | 'recipientPhone') => {
    const raw = form[key]
    if (raw !== raw.trim()) errs[key] = '请去掉首尾空白'
    else if (!/^1[0-9]{10}$/.test(raw)) errs[key] = '请输入以1开头的11位半角数字'
  }
  checkText('senderName', 50, '寄件人姓名')
  checkPhone('senderPhone')
  checkText('recipientName', 50, '收件人姓名')
  checkPhone('recipientPhone')
  checkText('recipientAddress', 200, '收件详细地址')
  checkText('itemDescription', 200, '物品说明')
  return errs
}

async function submit() {
  if (busy.value) return
  error.value = ''
  const localErrors = validateLocal()
  fields.value = localErrors
  if (Object.keys(localErrors).length) return

  busy.value = true
  try {
    created.value = await shipmentsApi.submit({
      submitToken: submitToken.value,
      senderName: form.senderName,
      senderPhone: form.senderPhone,
      recipientName: form.recipientName,
      recipientPhone: form.recipientPhone,
      recipientAddress: form.recipientAddress,
      itemDescription: form.itemDescription,
    })
  } catch (failure) {
    if (failure instanceof ApiError && Object.keys(failure.fields).length) {
      fields.value = failure.fields
    } else {
      error.value = failure instanceof ApiError ? failure.message : '提交失败，请重试'
    }
  } finally {
    busy.value = false
  }
}

function startNew() {
  created.value = undefined
  error.value = ''
  fields.value = {}
  submitToken.value = crypto.randomUUID()
  form.senderName = ''
  form.senderPhone = ''
  form.recipientName = ''
  form.recipientPhone = ''
  form.recipientAddress = ''
  form.itemDescription = ''
}
</script>

<template>
  <section class="inbound">
    <header class="page-heading panel-heading">
      <div>
        <h1>寄件申请</h1>
      </div>
      <button class="quiet" type="button" @click="router.push('/student/shipments')">我的寄件</button>
    </header>

    <article v-if="created" class="panel">
      <header class="panel-heading">
        <h2>寄件申请已提交</h2>
        <span class="status-pill" :class="created.shipmentStatus">{{ shipmentStatuses[created.shipmentStatus] }}</span>
      </header>
      <p class="notice" role="status">请携带包裹前往驿站由工作人员核对受理。受理前可于“我的寄件”自主取消。</p>
      <dl class="identity-details">
        <div><dt>申请编号</dt><dd>{{ created.applicationNo }}</dd></div>
        <div><dt>提交时间</dt><dd>{{ shanghai(created.submittedAt) }}</dd></div>
        <div><dt>寄件人姓名</dt><dd>{{ created.senderName }}</dd></div>
        <div><dt>寄件人手机号</dt><dd>{{ created.senderPhone }}</dd></div>
        <div><dt>收件人姓名</dt><dd>{{ created.recipientName }}</dd></div>
        <div><dt>收件人手机号</dt><dd>{{ created.recipientPhone }}</dd></div>
        <div><dt>收件详细地址</dt><dd>{{ created.recipientAddress }}</dd></div>
        <div><dt>物品说明</dt><dd>{{ created.itemDescription }}</dd></div>
      </dl>
      <div class="actions">
        <button class="quiet" type="button" @click="startNew">继续新建寄件</button>
        <button class="primary" type="button" @click="router.push({ path: '/student/shipments', query: { open: created.applicationNo } })">查看我的寄件</button>
      </div>
    </article>

    <form v-else class="panel" novalidate @submit.prevent="submit">
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <fieldset class="parcel-fields" :disabled="busy">
        <div class="parcel-grid">
          <FormField v-model="form.senderName" label="寄件人姓名" :error="fields.senderName" hint="1～50个字符" focus />
          <FormField v-model="form.senderPhone" label="寄件人手机号" inputmode="tel" :error="fields.senderPhone" hint="11位中国大陆手机号" />
          <FormField v-model="form.recipientName" label="收件人姓名" :error="fields.recipientName" hint="1～50个字符" />
          <FormField v-model="form.recipientPhone" label="收件人手机号" inputmode="tel" :error="fields.recipientPhone" hint="11位中国大陆手机号" />
        </div>
        <div class="field">
          <label for="ship-address">收件详细地址</label>
          <textarea
            id="ship-address"
            v-model="form.recipientAddress"
            rows="2"
            :aria-invalid="Boolean(fields.recipientAddress)"
          />
          <span :class="fields.recipientAddress ? 'field-error' : 'field-hint'" :role="fields.recipientAddress ? 'alert' : undefined">
            {{ fields.recipientAddress || '1～200个字符，按次申请填写' }}
          </span>
        </div>
        <div class="field">
          <label for="ship-item">物品说明</label>
          <textarea
            id="ship-item"
            v-model="form.itemDescription"
            rows="2"
            :aria-invalid="Boolean(fields.itemDescription)"
          />
          <span :class="fields.itemDescription ? 'field-error' : 'field-hint'" :role="fields.itemDescription ? 'alert' : undefined">
            {{ fields.itemDescription || '1～200个字符，请如实描述寄件物品' }}
          </span>
        </div>
      </fieldset>
      <div class="actions parcel-submit">
        <button class="primary" type="submit" :disabled="busy">{{ busy ? '提交中…' : '提交寄件申请' }}</button>
      </div>
    </form>
  </section>
</template>

<style scoped>
textarea {
  width: 100%;
  min-width: 0;
  padding: 9px 12px;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: var(--surface);
  color: var(--ink);
  font: inherit;
  resize: vertical;
}
textarea[aria-invalid="true"] { border: 2px solid #913b43; }
</style>
