<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { parcels } from '../../api/req002'
import { account } from '../../stores/session'
import AppDialog from '../../components/AppDialog.vue'
import { useAction } from '../../composables/useAction'
import { shanghai } from '../../composables/useParcelAction'
import { fieldLabels, refusalStatuses, statuses, type Detail, type Mode, type Target } from '../../types/inbounds'
import ParcelForm from './ParcelForm.vue'

const props = defineProps<{ target: Target }>()
const emit = defineEmits<{ close: []; refresh: [message?: string] }>()
const mode = ref<Mode>(props.target.mode)
const staff = computed(() => account.value?.role === 'staff')
const title = computed(() => ({
  detail: staff.value ? '记录详情' : '记录详情（只读）', link: '补关联核对', correct: done.value ? '追加说明' : '记录更正',
  start: '开始退件办理', finish: '退件完成登记',
})[mode.value])
const detail = ref<Detail>()
const row = computed(() => detail.value?.record)
const ret = computed(() => row.value?.returnInfo)
const status = computed(() => row.value?.packageStatus)
const done = computed(() => status.value === 'RETURNED' || status.value === 'PICKED_UP')
const pending = computed(() => status.value === 'PENDING_PICKUP')
const linkable = computed(() => pending.value && row.value?.linkStatus === '待关联')
const canStart = computed(() => pending.value || status.value === 'REFUSED_PENDING_RETURN')
const saving = ref(false)
const notice = ref('')
const { busy, error, run } = useAction()
function change(to: Mode) {
  mode.value = to
  notice.value = ''
}
// Track the version last shown, including when opening a detail without a list row.
let seenVersion = props.target.version
function load() {
  detail.value = undefined
  void run(async () => {
    detail.value = await parcels.detail(props.target.no)
    if (seenVersion != null && seenVersion !== detail.value.record.version) {
      emit('refresh')
      notice.value = '记录已变化，请核对最新信息后重新选择操作。'
      mode.value = 'detail'
    }
    seenVersion = detail.value.record.version
    if (!staff.value || (mode.value === 'link' && !linkable.value) ||
        (mode.value === 'finish' && status.value !== 'RETURNING') || (mode.value === 'start' && !canStart.value)) {
      mode.value = 'detail'
    }
  })
}
function reloadDetail(message: string, saved: boolean) {
  saving.value = false
  mode.value = 'detail'
  notice.value = saved ? message : '本次操作未保存。' + message
  seenVersion = undefined
  emit('refresh', saved ? message : undefined)
  load()
}
onMounted(load)
</script>

<template>
  <AppDialog :title="title" drawer :busy="saving" @close="emit('close')">
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <p v-if="busy" role="status">正在核对记录…</p>
    <p v-else-if="error" class="error" role="alert">{{ error }} <button class="quiet" @click="load">重试</button></p>
    <template v-else-if="detail && row">
      <div class="panel-heading"><strong>{{ row.inboundNo }}</strong><span class="status-pill" :class="status">{{ statuses[row.packageStatus] }}</span></div>
      <dl class="identity-details">
        <div><dt>快递公司</dt><dd>{{ row.companyName }}</dd></div>
        <div><dt>运单号</dt><dd>{{ row.trackingNo }}</dd></div>
        <div><dt>收件人姓名</dt><dd>{{ row.receiverName }}</dd></div>
        <div><dt>收件手机号</dt><dd>{{ row.receiverPhone }}</dd></div>
        <div><dt>存放位置</dt><dd>{{ row.locationCode }}</dd></div>
        <div v-if="staff && pending && detail.pickupCode"><dt>取件码</dt><dd>{{ detail.pickupCode }}</dd></div>
        <div><dt>归属</dt><dd>{{ row.linkStatus }} {{ staff ? detail.studentNo : '' }}</dd></div>
        <div v-if="detail.linkMethod"><dt>{{ detail.linkMethod }}</dt><dd>{{ shanghai(detail.linkedAt) }} {{ detail.linkedBy }}</dd></div>
        <div><dt>到站时间</dt><dd>{{ shanghai(row.arrivedAt) }}</dd></div>
        <div><dt>入库操作人</dt><dd>{{ detail.operator }}</dd></div>
        <div v-if="detail.previousInboundNo"><dt>上次入库</dt><dd>{{ detail.previousInboundNo }}</dd></div>
        <div v-if="detail.pickedUpAt"><dt>取件时间</dt><dd>{{ shanghai(detail.pickedUpAt) }}</dd></div>
      </dl>
      <template v-if="ret">
        <h2>退件信息</h2>
        <dl class="identity-details">
          <div><dt>退件编号</dt><dd>{{ ret.returnNo }}</dd></div>
          <div v-if="ret.refusalRequestNo"><dt>拒收申请编号</dt><dd>{{ ret.refusalRequestNo }}</dd></div>
          <div><dt>退件来源</dt><dd>{{ ret.returnSource }}</dd></div>
          <div><dt>退件原因</dt><dd>{{ ret.returnReason }} {{ ret.reasonDetail }}</dd></div>
          <div><dt>退件去向</dt><dd>{{ ret.returnDestination }}</dd></div>
          <div><dt>开始办理</dt><dd>{{ shanghai(ret.startedAt) }} {{ ret.startedBy }}</dd></div>
          <div v-if="ret.completedAt"><dt>完成交接</dt><dd>{{ shanghai(ret.completedAt) }} {{ ret.completedBy }}</dd></div>
        </dl>
      </template>
      <ParcelForm v-if="staff && mode !== 'detail'" :key="mode" :mode="mode" :detail="detail" :done="done"
        :return-target="target.no.startsWith('TJ')"
        @busy="saving = $event" @changed="reloadDetail($event, true)" @stale="reloadDetail($event, false)"
        @reload="change('detail'); load()" @change="change" />
      <div v-else-if="staff" class="actions">
        <button v-if="linkable" class="quiet" @click="change('link')">补关联</button>
        <button class="quiet" @click="change('correct')">{{ done ? '追加说明' : '记录更正' }}</button>
        <button v-if="canStart" class="primary" @click="change('start')">{{ pending ? '人工退件' : '开始退件' }}</button>
        <button v-if="status === 'RETURNING'" class="primary" @click="change('finish')">完成登记</button>
      </div>
      <section v-if="staff && mode === 'detail'" class="parcel-history" aria-label="关联历史">
        <h2>关联历史</h2>
        <p v-if="!detail.linkHistory?.length">暂无入库匹配或补关联回执。</p>
        <article v-for="(event, i) in detail.linkHistory" :key="i">
          <strong>{{ event.method }} · {{ event.linkStatus }}</strong>
          <p>{{ shanghai(event.eventTime) }} · {{ event.operator }}</p>
        </article>
        <p v-if="detail.corrections.some(item => item.field === 'receiverPhone')">手机号更正及归属变化见更正留痕。</p>
      </section>
      <section v-if="mode === 'detail'" class="parcel-history">
        <h2>取件与拒收</h2>
        <p v-if="!detail.studentHistoryAvailable">暂时无法读取学生取件与拒收记录。</p>
        <p v-else-if="!detail.refusals?.length">暂无拒收申请。</p>
        <article v-for="item in detail.refusals" :key="item.requestNo">
          <strong>{{ item.requestNo }} · {{ refusalStatuses[item.status] }}</strong>
          <p>申请于{{ shanghai(item.requestedAt) }} {{ item.reason }}</p>
          <p v-if="item.withdrawnAt">撤回于{{ shanghai(item.withdrawnAt) }}</p>
        </article>
      </section>
      <section v-if="mode === 'detail' || mode === 'correct'" class="parcel-history">
        <h2>更正留痕</h2>
        <p v-if="!detail.corrections.length">暂无更正记录。</p>
        <article v-for="(item, i) in detail.corrections" :key="i">
          <strong>{{ item.field ? fieldLabels[item.field] : '追加说明' }} · {{ item.targetNo }}</strong>
          <template v-if="staff">
            <p v-if="item.field">{{ item.beforeValue || '未填写' }} → {{ item.afterValue || '已清空' }}</p>
            <p v-if="item.previousAccountId || item.newAccountId">归属ID {{ item.previousAccountId || '待关联' }} → {{ item.newAccountId || '待关联' }}</p>
            <p v-if="item.note">{{ item.note }}</p>
            <p>原因　{{ item.reason }}</p>
          </template>
          <small>{{ shanghai(item.correctedAt) }} · {{ item.operator }}</small>
        </article>
      </section>
    </template>
  </AppDialog>
</template>
