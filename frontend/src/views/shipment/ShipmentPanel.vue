<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import AppDialog from '../../components/AppDialog.vue'
import FormField from '../../components/FormField.vue'
import { shipmentsApi } from '../../api/req004'
import { ApiError } from '../../api/http'
import { account } from '../../stores/session'
import { shanghai } from '../../composables/useParcelAction'
import type { Company } from '../../types/accounts'
import {
  cancelMethods,
  correctionTypes,
  shipmentFieldLabels,
  shipmentStatuses,
  type ShipmentDetail,
} from '../../types/shipments'

type DrawerMode = 'detail' | 'accept' | 'dispatch' | 'cancel' | 'correct'

const props = defineProps<{ applicationNo: string; initialMode?: DrawerMode }>()
const emit = defineEmits<{ close: []; refresh: [message?: string] }>()

const staff = computed(() => account.value?.role === 'staff')
const mode = ref<DrawerMode>(props.initialMode || 'detail')
const detail = ref<ShipmentDetail>()
const companies = ref<Company[]>([])
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const notice = ref('')
const fields = ref<Record<string, string>>({})

const acceptVerified = ref(false)
const dispatchForm = reactive({ companyId: '', trackingNo: '', verified: false })
const cancelReason = ref('')
const editForm = reactive({
  senderName: '',
  senderPhone: '',
  recipientName: '',
  recipientPhone: '',
  recipientAddress: '',
  itemDescription: '',
  correctionReason: '',
  correctionNote: '',
})

const completed = computed(() =>
  detail.value?.shipmentStatus === 'DISPATCHED' || detail.value?.shipmentStatus === 'CANCELLED',
)

const title = computed(() => {
  if (!staff.value) return '寄件详情（只读）'
  return {
    detail: '寄件办理详情',
    accept: '核对与受理',
    dispatch: '寄出登记',
    cancel: '工作人员取消寄件',
    correct: completed.value ? '已完成记录追加说明' : '未完成记录更正',
  }[mode.value]
})

function syncEditForm(d: ShipmentDetail) {
  editForm.senderName = d.senderName
  editForm.senderPhone = d.senderPhone
  editForm.recipientName = d.recipientName
  editForm.recipientPhone = d.recipientPhone
  editForm.recipientAddress = d.recipientAddress || ''
  editForm.itemDescription = d.itemDescription
  editForm.correctionReason = ''
  editForm.correctionNote = ''
}

function switchMode(next: DrawerMode) {
  mode.value = next
  error.value = ''
  fields.value = {}
  notice.value = ''
  acceptVerified.value = false
  dispatchForm.companyId = ''
  dispatchForm.trackingNo = ''
  dispatchForm.verified = false
  cancelReason.value = ''
  if (detail.value) syncEditForm(detail.value)
  if (next === 'dispatch' && staff.value && !companies.value.length) {
    void loadCompanies()
  }
}

async function loadCompanies() {
  try {
    const opts = await shipmentsApi.options()
    companies.value = opts.companies
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载快递公司清单失败'
  }
}

async function loadDetail(keepNotice = false) {
  loading.value = true
  error.value = ''
  fields.value = {}
  if (!keepNotice) notice.value = ''
  try {
    const loaded = await shipmentsApi.detail(props.applicationNo)
    detail.value = loaded
    syncEditForm(loaded)
    if (!staff.value) {
      mode.value = 'detail'
    } else if (
      (mode.value === 'accept' && loaded.shipmentStatus !== 'PENDING_ACCEPTANCE') ||
      ((mode.value === 'dispatch' || mode.value === 'cancel') && loaded.shipmentStatus !== 'ACCEPTED')
    ) {
      mode.value = 'detail'
    }
    if (mode.value === 'dispatch' && !companies.value.length) {
      await loadCompanies()
    }
  } catch (e) {
    error.value = e instanceof Error ? e.message : '读取寄件详情失败'
  } finally {
    loading.value = false
  }
}

async function handleActionError(e: unknown) {
  if (e instanceof ApiError && Object.keys(e.fields).length) {
    fields.value = e.fields
    error.value = e.message
  } else {
    error.value = e instanceof Error ? e.message : '办理失败，请重试'
  }
  if (e instanceof ApiError && e.status === 409) {
    const conflictMessage = e.message
    await loadDetail(false)
    if (mode.value === 'dispatch') {
      await loadCompanies()
    }
    error.value = conflictMessage
    emit('refresh')
  }
}

async function submitAccept() {
  if (!detail.value || saving.value) return
  fields.value = {}
  error.value = ''
  if (!acceptVerified.value) {
    fields.value = { verified: '须先勾选核对申请与实际包裹一致' }
    return
  }
  saving.value = true
  try {
    detail.value = await shipmentsApi.accept(detail.value.applicationNo, true)
    mode.value = 'detail'
    notice.value = '受理完成，当前状态为「已受理」。'
    emit('refresh', notice.value)
  } catch (e) {
    await handleActionError(e)
  } finally {
    saving.value = false
  }
}

async function submitDispatch() {
  if (!detail.value || saving.value) return
  fields.value = {}
  error.value = ''
  const errs: Record<string, string> = {}
  if (!dispatchForm.companyId) errs.companyId = '请选择快递公司'
  const tn = dispatchForm.trackingNo.trim()
  if (!/^[A-Za-z0-9-]{1,30}$/.test(tn)) errs.trackingNo = '请输入1～30位半角字母、数字或短横线运单号'
  if (!dispatchForm.verified) errs.verified = '请确认包裹已实际寄出'
  if (Object.keys(errs).length) {
    fields.value = errs
    return
  }
  saving.value = true
  try {
    detail.value = await shipmentsApi.dispatch(detail.value.applicationNo, {
      companyId: dispatchForm.companyId,
      trackingNo: dispatchForm.trackingNo,
      verified: true,
    })
    mode.value = 'detail'
    notice.value = '寄出登记完成，当前状态为「已寄出」。'
    emit('refresh', notice.value)
  } catch (e) {
    await handleActionError(e)
  } finally {
    saving.value = false
  }
}

async function submitCancel() {
  if (!detail.value || saving.value) return
  fields.value = {}
  error.value = ''
  const trimmed = cancelReason.value.trim()
  if (!trimmed || [...trimmed].length > 200) {
    fields.value = { cancelReason: '请填写1～200字符的有效取消原因' }
    return
  }
  saving.value = true
  try {
    detail.value = await shipmentsApi.cancel(detail.value.applicationNo, cancelReason.value)
    mode.value = 'detail'
    notice.value = '工作人员取消已生效，当前状态为「已取消」。'
    emit('refresh', notice.value)
  } catch (e) {
    await handleActionError(e)
  } finally {
    saving.value = false
  }
}

async function submitCorrection() {
  if (!detail.value || saving.value) return
  fields.value = {}
  error.value = ''
  const errs: Record<string, string> = {}
  const reason = editForm.correctionReason.trim()
  if (!reason || [...reason].length > 200) errs.correctionReason = '请填写1～200字符的更正原因'
  const note = editForm.correctionNote.trim()
  if (completed.value) {
    if (!note || [...note].length > 500) errs.correctionNote = '请填写1～500字符的更正说明'
  } else if (note && [...note].length > 500) {
    errs.correctionNote = '更正说明不能超过500个字符'
  }
  if (Object.keys(errs).length) {
    fields.value = errs
    return
  }
  saving.value = true
  try {
    const payload = completed.value
      ? {
          correctionType: 'APPEND_NOTE' as const,
          correctionReason: editForm.correctionReason,
          correctionNote: editForm.correctionNote,
        }
      : {
          correctionType: 'FIELD_EDIT' as const,
          correctionReason: editForm.correctionReason,
          correctionNote: editForm.correctionNote.trim() ? editForm.correctionNote : null,
          senderName: editForm.senderName,
          senderPhone: editForm.senderPhone,
          recipientName: editForm.recipientName,
          recipientPhone: editForm.recipientPhone,
          recipientAddress: editForm.recipientAddress,
          itemDescription: editForm.itemDescription,
        }
    detail.value = await shipmentsApi.correct(detail.value.applicationNo, payload)
    syncEditForm(detail.value)
    mode.value = 'detail'
    notice.value = completed.value ? '追加更正说明已保存。' : '寄件信息更正已保存并记录留痕。'
    emit('refresh', notice.value)
  } catch (e) {
    await handleActionError(e)
  } finally {
    saving.value = false
  }
}

onMounted(() => void loadDetail())
</script>

<template>
  <AppDialog :title="title" drawer :busy="saving" dismiss-backdrop @close="emit('close')">
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <p v-if="loading" role="status">正在核对寄件记录…</p>
    <p v-else-if="error && !detail" class="error" role="alert">
      {{ error }} <button class="quiet" type="button" @click="loadDetail()">重试</button>
    </p>
    <template v-else-if="detail">
      <div class="panel-heading">
        <strong>{{ detail.applicationNo }}</strong>
        <span class="status-pill" :class="detail.shipmentStatus">{{ shipmentStatuses[detail.shipmentStatus] }}</span>
      </div>
      <p v-if="error" class="error" role="alert">{{ error }}</p>

      <dl class="identity-details" style="margin-top: 12px">
        <div><dt>申请学生</dt><dd>{{ detail.applicantAccountNo }}</dd></div>
        <div><dt>寄件人姓名</dt><dd>{{ detail.senderName }}</dd></div>
        <div><dt>寄件人手机号</dt><dd>{{ detail.senderPhone }}</dd></div>
        <div><dt>收件人姓名</dt><dd>{{ detail.recipientName }}</dd></div>
        <div><dt>收件人手机号</dt><dd>{{ detail.recipientPhone }}</dd></div>
        <div v-if="detail.recipientAddress !== null"><dt>收件详细地址</dt><dd>{{ detail.recipientAddress }}</dd></div>
        <div><dt>物品说明</dt><dd>{{ detail.itemDescription }}</dd></div>
        <div><dt>提交时间</dt><dd>{{ shanghai(detail.submittedAt) }}</dd></div>
        <div v-if="detail.acceptedAt"><dt>受理时间</dt><dd>{{ shanghai(detail.acceptedAt) }} · {{ detail.acceptedBy }}</dd></div>
        <div v-if="detail.companyName"><dt>快递公司</dt><dd>{{ detail.companyName }}</dd></div>
        <div v-if="detail.trackingNo"><dt>运单号</dt><dd>{{ detail.trackingNo }}</dd></div>
        <div v-if="detail.dispatchedAt"><dt>寄出完成</dt><dd>{{ shanghai(detail.dispatchedAt) }} · {{ detail.dispatchedBy }}</dd></div>
        <div v-if="detail.cancelMethod"><dt>取消方式</dt><dd>{{ cancelMethods[detail.cancelMethod] }}</dd></div>
        <div v-if="detail.cancelledAt"><dt>取消时间</dt><dd>{{ shanghai(detail.cancelledAt) }} · {{ detail.cancelledBy }}</dd></div>
        <div v-if="detail.cancelReason"><dt>取消原因</dt><dd>{{ detail.cancelReason }}</dd></div>
      </dl>

      <!-- UI-004-05: 核对与受理 -->
      <form v-if="staff && mode === 'accept'" class="drawer-form" @submit.prevent="submitAccept">
        <p>办理前状态：<strong>{{ shipmentStatuses[detail.shipmentStatus] }}</strong></p>
        <label class="check">
          <input v-model="acceptVerified" type="checkbox" :disabled="saving">
          <span>已核对申请资料与现场实物包裹一致</span>
        </label>
        <span v-if="fields.verified" class="field-error" role="alert">{{ fields.verified }}</span>
        <div class="actions">
          <button class="quiet" type="button" :disabled="saving" @click="switchMode('detail')">取消</button>
          <button class="primary" type="submit" :disabled="saving">{{ saving ? '受理中…' : '确认受理' }}</button>
        </div>
      </form>

      <!-- UI-004-06: 寄出登记 -->
      <form v-else-if="staff && mode === 'dispatch'" class="drawer-form" novalidate @submit.prevent="submitDispatch">
        <p>办理前状态：<strong>{{ shipmentStatuses[detail.shipmentStatus] }}</strong></p>
        <div class="field">
          <label for="disp-company">快递公司</label>
          <select id="disp-company" v-model="dispatchForm.companyId" :disabled="saving" :aria-invalid="Boolean(fields.companyId)">
            <option value="">请选择快递公司</option>
            <option v-for="c in companies" :key="c.companyId" :value="c.companyId">{{ c.companyName }}</option>
          </select>
          <span v-if="fields.companyId" class="field-error" role="alert">{{ fields.companyId }}</span>
        </div>
        <FormField
          v-model="dispatchForm.trackingNo"
          label="运单号"
          :error="fields.trackingNo"
          hint="1～30位半角字母、数字或短横线，自动去空白并转大写"
        />
        <label class="check">
          <input v-model="dispatchForm.verified" type="checkbox" :disabled="saving">
          <span>确认包裹已实际交接寄出</span>
        </label>
        <span v-if="fields.verified" class="field-error" role="alert">{{ fields.verified }}</span>
        <div class="actions">
          <button class="quiet" type="button" :disabled="saving" @click="switchMode('detail')">取消</button>
          <button class="primary" type="submit" :disabled="saving">{{ saving ? '保存中…' : '确认寄出登记' }}</button>
        </div>
      </form>

      <!-- UI-004-08: 工作人员取消 -->
      <form v-else-if="staff && mode === 'cancel'" class="drawer-form" novalidate @submit.prevent="submitCancel">
        <p>办理前状态：<strong>{{ shipmentStatuses[detail.shipmentStatus] }}</strong></p>
        <div class="field">
          <label for="staff-cancel-reason">取消原因（必填）</label>
          <textarea
            id="staff-cancel-reason"
            v-model="cancelReason"
            rows="3"
            :disabled="saving"
            :aria-invalid="Boolean(fields.cancelReason)"
          />
          <span :class="fields.cancelReason ? 'field-error' : 'field-hint'" :role="fields.cancelReason ? 'alert' : undefined">
            {{ fields.cancelReason || '1～200个字符，需含非空白内容' }}
          </span>
        </div>
        <div class="actions">
          <button class="quiet" type="button" :disabled="saving" @click="switchMode('detail')">返回</button>
          <button class="primary" type="submit" :disabled="saving">{{ saving ? '取消中…' : '确认取消寄件' }}</button>
        </div>
      </form>

      <!-- UI-004-10 / UI-004-11: 更正 / 追加说明 -->
      <form v-else-if="staff && mode === 'correct'" class="drawer-form" novalidate @submit.prevent="submitCorrection">
        <template v-if="!completed">
          <p>未完成记录可更正六项寄件资料，仅记录实际变化字段的新旧值。</p>
          <FormField v-model="editForm.senderName" label="寄件人姓名" :error="fields.senderName" />
          <FormField v-model="editForm.senderPhone" label="寄件人手机号" inputmode="tel" :error="fields.senderPhone" />
          <FormField v-model="editForm.recipientName" label="收件人姓名" :error="fields.recipientName" />
          <FormField v-model="editForm.recipientPhone" label="收件人手机号" inputmode="tel" :error="fields.recipientPhone" />
          <div class="field">
            <label for="corr-addr">收件详细地址</label>
            <textarea id="corr-addr" v-model="editForm.recipientAddress" rows="2" :disabled="saving" :aria-invalid="Boolean(fields.recipientAddress)" />
            <span v-if="fields.recipientAddress" class="field-error" role="alert">{{ fields.recipientAddress }}</span>
          </div>
          <div class="field">
            <label for="corr-item">物品说明</label>
            <textarea id="corr-item" v-model="editForm.itemDescription" rows="2" :disabled="saving" :aria-invalid="Boolean(fields.itemDescription)" />
            <span v-if="fields.itemDescription" class="field-error" role="alert">{{ fields.itemDescription }}</span>
          </div>
        </template>
        <p v-else class="notice">
          当前记录已完成（{{ shipmentStatuses[detail.shipmentStatus] }}），仅支持追加更正说明，原办理结果与完成时间保持不变。
        </p>
        <div class="field">
          <label for="corr-reason">更正原因（必填）</label>
          <textarea id="corr-reason" v-model="editForm.correctionReason" rows="2" :disabled="saving" :aria-invalid="Boolean(fields.correctionReason)" />
          <span :class="fields.correctionReason ? 'field-error' : 'field-hint'" :role="fields.correctionReason ? 'alert' : undefined">
            {{ fields.correctionReason || '1～200个字符' }}
          </span>
        </div>
        <div class="field">
          <label for="corr-note">{{ completed ? '更正说明（必填）' : '补充说明（选填）' }}</label>
          <textarea id="corr-note" v-model="editForm.correctionNote" rows="3" :disabled="saving" :aria-invalid="Boolean(fields.correctionNote)" />
          <span :class="fields.correctionNote ? 'field-error' : 'field-hint'" :role="fields.correctionNote ? 'alert' : undefined">
            {{ fields.correctionNote || '最多500个字符' }}
          </span>
        </div>
        <div class="actions">
          <button class="quiet" type="button" :disabled="saving" @click="switchMode('detail')">取消</button>
          <button class="primary" type="submit" :disabled="saving">
            {{ saving ? '保存中…' : completed ? '保存追加说明' : '保存字段更正' }}
          </button>
        </div>
      </form>

      <!-- Staff action buttons when viewing detail -->
      <template v-else-if="staff">
        <p v-if="detail.shipmentStatus === 'DISPATCHED'" class="notice">
          已寄出申请不支持普通取消，如需补充说明请使用“追加说明”。
        </p>
        <div class="actions">
          <button v-if="detail.shipmentStatus === 'PENDING_ACCEPTANCE'" class="primary" type="button" @click="switchMode('accept')">核对与受理</button>
          <button v-if="detail.shipmentStatus === 'ACCEPTED'" class="primary" type="button" @click="switchMode('dispatch')">寄出登记</button>
          <button v-if="detail.shipmentStatus === 'ACCEPTED'" class="quiet" type="button" @click="switchMode('cancel')">取消寄件</button>
          <button class="quiet" type="button" @click="switchMode('correct')">{{ completed ? '追加说明' : '记录更正' }}</button>
        </div>
      </template>

      <section v-if="mode === 'detail' || mode === 'correct'" class="parcel-history">
        <h2>更正留痕</h2>
        <p v-if="!detail.corrections.length">暂无更正记录。</p>
        <article v-for="c in detail.corrections" :key="c.correctionId">
          <strong>{{ correctionTypes[c.correctionType] }}（{{ shipmentStatuses[c.statusAtCorrection] }}）</strong>
          <p>原因：{{ c.correctionReason }}</p>
          <p v-if="c.correctionNote">说明：{{ c.correctionNote }}</p>
          <template v-if="staff && c.items && c.items.length">
            <p v-for="it in c.items" :key="it.fieldCode">
              {{ shipmentFieldLabels[it.fieldCode] }}：{{ it.oldValue }} → {{ it.newValue }}
            </p>
          </template>
          <small>{{ shanghai(c.correctedAt) }} · {{ c.correctedBy }}</small>
        </article>
      </section>
    </template>
  </AppDialog>
</template>

<style scoped>
.drawer-form { margin-top: 16px; }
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
