<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import FormField from '../../components/FormField.vue'
import ChoiceField from './ChoiceField.vue'
import { parcels } from '../../api/req002'
import { ApiError } from '../../api/http'
import { shanghai, useParcelAction } from '../../composables/useParcelAction'
import { destinations, fieldLabels, reasons, type Candidate, type Correction, type Detail, type EditField, type Mode, type Receipt } from '../../types/inbounds'

const props = defineProps<{ mode: Exclude<Mode, 'detail'>; detail: Detail; done: boolean; returnTarget: boolean }>()
const emit = defineEmits<{ changed: [message: string]; busy: [value: boolean]; reload: []; stale: [message: string]; change: [mode: Mode] }>()
const { busy, fields, error, clear, run, submit, retry, conflict } = useParcelAction()
const row = props.detail.record
const ret = row.returnInfo
const no = row.inboundNo
const version = row.version
const refused = row.packageStatus === 'REFUSED_PENDING_RETURN'
const active = props.detail.refusals?.filter(item => item.status === 'PENDING_RETURN')
const request = active?.length === 1 ? active[0] : undefined
const blocked = (props.mode === 'start' && refused && (!props.detail.studentHistoryAvailable || !request?.requestNo))
  || (props.mode === 'finish' && (!ret || (!!ret.refusalRequestNo && !props.detail.studentHistoryAvailable)))
const studentNo = ref('')
const preview = ref<Candidate>()
const handed = ref(false)
const reason = ref('')
const other = ref('')
const destination = ref('')
const cause = ref('')
const note = ref('')
const object = ref(props.returnTarget && ret ? '退件记录' : '入库记录')
const forReturn = computed(() => object.value === '退件记录')
const field = ref<EditField>(forReturn.value ? 'returnReason' : 'receiverName')
const value = ref('')
const locations = ref<string[]>([])
const inboundFields: EditField[] = ['receiverName', 'receiverPhone', 'trackingNo', 'locationCode']
const returnFields: EditField[] = ['returnReason', 'reasonDetail', 'returnDestination']
const allowed = computed(() => forReturn.value ? returnFields :
  inboundFields.filter(k => k !== 'receiverPhone' || row.packageStatus !== 'RETURNING'))
const before = computed(() => {
  const key = field.value
  return key === 'returnReason' || key === 'reasonDetail' || key === 'returnDestination' ? ret?.[key] : row[key]
})
const phone = computed(() => !props.done && field.value === 'receiverPhone')
const samePhone = computed(() => phone.value && value.value === row.receiverPhone)
const canLink = computed(() => row.packageStatus === 'PENDING_PICKUP' && row.linkStatus === '待关联')
const returnReasons = (manual: boolean) => manual ? reasons : ['学生拒收', ...reasons]
const editChoices = computed(() => field.value === 'returnReason' ? returnReasons(ret?.returnSource === '人工异常')
  : field.value === 'returnDestination' ? destinations : undefined)
const otherError = computed(() => {
  const inline = props.mode === 'correct' ? ['note', 'reason', 'value'] :
    ['studentNo', 'returnDestination', 'returnReason', 'reasonDetail', 'handedOver']
  return Object.entries(fields.value).find(([key]) => !inline.includes(key))?.[1]
})
const label = computed(() => {
  if (props.mode === 'link') return preview.value ? '确认补关联' : '核对账号'
  if (props.mode === 'start') return '确认开始退件'
  if (props.mode === 'finish') return '确认完成登记'
  return props.done ? '保存说明' : phone.value && !preview.value ? '预览归属' : '保存更正'
})

watch(busy, flag => emit('busy', flag), { flush: 'sync' })
watch(conflict, message => { if (message) emit('stale', message) })
watch(object, () => { field.value = allowed.value[0]; clear() })
watch(field, () => {
  value.value = ''
  preview.value = undefined
  clear()
  if (field.value === 'locationCode') loadLocations()
})
watch([studentNo, value], () => { preview.value = undefined; clear() })
onMounted(() => { if (refused) reason.value = '学生拒收' })

function loadLocations() {
  void run(async () => { locations.value = (await parcels.options()).locations })
}
function checkCandidate(link: boolean) {
  void run(async () => {
    let candidate: Candidate
    try {
      candidate = await parcels.preview(no, link ? { studentNo: studentNo.value } : { receiverPhone: value.value })
    } catch (err) {
      if (!(err instanceof ApiError) || err.status !== 409) throw err
      // A phone mismatch is also a 409. Keep the form editable if the parcel is unchanged.
      const latest = await parcels.detail(no)
      if (latest.record.version === version) throw err
      conflict.value = err.message
      return
    }
    if (candidate.version !== version) {
      conflict.value = '记录已变化，请重新核对。'
    } else if (candidate.matched && !candidate.accountId) {
      error.value = '无法核实匹配账号，请重新核对。'
    } else if (link && !candidate.matched) {
      fields.value.studentNo = '未匹配到学生账号'
    } else preview.value = candidate
  })
}
function correct() {
  const target = forReturn.value ? ret!.returnNo : no
  if (!cause.value.trim() || [...cause.value.trim()].length > 200) fields.value.reason = '请填写1～200字原因'
  if (props.done) {
    if (!note.value.trim() || [...note.value.trim()].length > 500) fields.value.note = '请填写1～500字说明'
  } else {
    if (!value.value.trim() && field.value !== 'reasonDetail') fields.value.value = '请填写更正后的内容'
    if (phone.value && !/^1[0-9]{10}$/.test(value.value)) fields.value.value = '请输入以1开头的11位手机号'
    if (field.value === 'trackingNo' && !/^[A-Za-z0-9-]{1,30}$/.test(value.value.trim()))
      fields.value.value = '请输入1～30位半角字母、数字或短横线'
    if (field.value === 'receiverName' && [...value.value.trim()].length > 50)
      fields.value.value = '姓名最多50个字符'
    if (field.value === 'returnReason' && value.value === '其他' && !ret?.reasonDetail)
      fields.value.value = '请先更正原因说明，再将退件原因改为其他'
    if (field.value === 'reasonDetail' && !value.value.trim() && ret?.returnReason === '其他')
      fields.value.value = '其他原因必须保留说明'
    if (phone.value && !preview.value && !fields.value.value) return checkCandidate(false)
  }
  if (Object.keys(fields.value).length) return
  const isReturn = forReturn.value
  const base = { version, reason: cause.value.trim() }
  const body: Correction = props.done ? { ...base, note: note.value.trim() } : {
    ...base, field: field.value, value: value.value,
    expectedAccountId: phone.value ? preview.value?.accountId || 'NONE' : undefined,
  }
  submit(id => parcels.correct(id, target, isReturn, body), (receipt: Receipt) =>
    emit('changed', !receipt.changed ? '内容未变化，未新增留痕。' : props.done ? '说明已追加。' : '更正已保存。'))
}
function save() {
  if (busy.value || blocked || retry.value || conflict.value || samePhone.value) return
  clear()
  if (props.mode === 'link') {
    const number = studentNo.value
    if (!/^[0-9]{8}$/.test(number)) fields.value.studentNo = '请输入8位学号'
    else if (!preview.value) checkCandidate(true)
    else submit(id => parcels.link(id, row, number), () => emit('changed', '补关联成功。'))
  } else if (props.mode === 'start') {
    if (!destination.value) fields.value.returnDestination = '请选择退件去向'
    if (!reason.value) fields.value.returnReason = '请选择退件原因'
    if (reason.value === '其他' && !other.value.trim()) fields.value.reasonDetail = '请补充原因说明'
    if (Object.keys(fields.value).length) return
    const body = { version, returnReason: reason.value, reasonDetail: other.value.trim() || undefined, returnDestination: destination.value }
    submit(id => parcels.start(id, no, body, refused ? request!.requestNo : undefined),
      receipt => emit('changed', '已开始退件，编号 ' + receipt.returnNo))
  } else if (props.mode === 'finish' && ret) {
    if (!handed.value) fields.value.handedOver = '请先确认实际交接'
    else submit(id => parcels.finish(id, ret.returnNo, version), () => emit('changed', '退件已完成。'))
  } else if (props.mode === 'correct') correct()
}
</script>

<template>
  <form novalidate @submit.prevent="save">
    <p v-if="blocked" class="error" role="alert">暂时无法核实当前拒收申请，请刷新后再办理。</p>
    <fieldset class="parcel-fields" :disabled="busy || !!retry || !!conflict">
      <template v-if="mode === 'link'">
        <FormField v-model="studentNo" label="学生学号" inputmode="numeric" :error="fields.studentNo" />
        <p v-if="preview" class="notice" role="status">
          绑定手机号一致。学生姓名 {{ preview.maskedName }}，学号 {{ studentNo }}，绑定手机号 {{ preview.maskedBoundPhone }}。
        </p>
      </template>
      <template v-else-if="mode === 'start' && !blocked">
        <p class="notice">
          请核对实物、收件信息和退件原因。信息不一致时，请先更正记录。
          <button type="button" class="text-action" @click="emit('change', 'correct')">更正记录</button>
        </p>
        <div v-if="refused && request" class="notice">
          <strong>拒收申请 {{ request.requestNo }}</strong>
          <div>{{ shanghai(request.requestedAt) }} {{ request.reason }}</div>
        </div>
        <ChoiceField v-model="reason" label="退件原因" :choices="returnReasons(!refused)" :error="fields.returnReason" />
        <FormField v-model="other" label="原因说明" :error="fields.reasonDetail" :hint="reason === '其他' ? '必填，最多200字' : '选填，最多200字'" />
        <ChoiceField v-model="destination" label="退件去向" :choices="destinations" :error="fields.returnDestination" />
      </template>
      <template v-else-if="mode === 'finish' && !blocked">
        <label class="check"><input v-model="handed" type="checkbox">已完成实际交接，确认登记退件完成</label>
        <p v-if="fields.handedOver" class="field-error" role="alert">{{ fields.handedOver }}</p>
      </template>
      <template v-else-if="mode === 'correct'">
        <ChoiceField v-if="ret" v-model="object" label="更正对象" :choices="['入库记录', '退件记录']" required-choice />
        <template v-if="done">
          <p>记录已办结，仅可追加说明。</p>
          <FormField v-model="note" label="追加说明" :error="fields.note" />
        </template>
        <template v-else>
          <ChoiceField v-model="field" label="更正字段" required-choice>
            <option v-for="key in allowed" :key="key" :value="key">{{ fieldLabels[key] }}</option>
          </ChoiceField>
          <p>原内容　{{ before || '未填写' }}</p>
          <ChoiceField v-if="field === 'locationCode' || editChoices" v-model="value" label="更正后的内容"
            :choices="editChoices" :locations="field === 'locationCode' ? locations : undefined" :error="fields.value" />
          <FormField v-else v-model="value" label="更正后的内容" :error="fields.value" :inputmode="phone ? 'tel' : 'text'" />
          <p v-if="samePhone" class="notice" role="status">
            号码未变化，保留当前归属。
            <button v-if="canLink" class="text-action" type="button" @click="emit('change', 'link')">前往补关联</button>
          </p>
          <p v-else-if="phone && preview" class="notice" role="status">
            {{ preview.matched ? '匹配到 ' + preview.maskedName + '（账号ID ' + preview.accountId + '）' : '未匹配到账号，保存后将待关联。' }}
            <span v-if="refused">如归属改变，将终止原拒收并恢复待取件。</span>
          </p>
        </template>
        <FormField v-model="cause" label="更正原因" :error="fields.reason" />
      </template>
    </fieldset>
    <p v-if="error || otherError" class="error" role="alert">{{ error || otherError }}</p>
    <div class="actions">
      <button v-if="mode === 'link' && !retry" class="quiet" type="button" :disabled="busy" @click="emit('change', 'correct')">更正记录</button>
      <button type="button" class="quiet" :disabled="busy" @click="emit('reload')">重新核对</button>
      <button v-if="retry" type="button" class="primary" :disabled="busy" @click="retry()">重试原提交</button>
      <button v-else-if="!blocked && !conflict && !samePhone" class="primary" :disabled="busy">{{ busy ? '正在办理…' : label }}</button>
    </div>
  </form>
</template>
