<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { parcels } from '../../api/req002'
import { useAction } from '../../composables/useAction'
import { shanghai, useParcelAction } from '../../composables/useParcelAction'
import { statuses, type Lookup, type Parcel, type Receipt, type Registration, type Target } from '../../types/inbounds'
import AppDialog from '../../components/AppDialog.vue'
import FormField from '../../components/FormField.vue'
import ChoiceField from './ChoiceField.vue'
import ParcelList from './ParcelList.vue'
import ParcelPanel from './ParcelPanel.vue'
import '../../styles/inbound.css'

const form = reactive<Registration>({ companyId: '', trackingNo: '', receiverName: '', receiverPhone: '', locationCode: '' })
const lookup = ref<Lookup>()
const options = useAction()
const { busy, error, fields, notice, clear, run, retry, submit } = useParcelAction()
const match = ref<Parcel>()
const closed = ref(false)
const previous = ref<{ no: string; same: boolean }>()
const receipt = ref<Receipt>()
const revision = ref(0)
const recent = {}
const selected = ref<Target>()
const entry = ref<HTMLFormElement>()
const company = computed(() => lookup.value?.companies.find(c => c.companyId === form.companyId)?.companyName)
const message = computed(() => error.value || fields.value.previousInboundNo || fields.value.sameParcel || fields.value.submissionId)

function load() {
  void options.run(async () => {
    lookup.value = await parcels.options()
    if (!company.value) form.companyId = ''
  })
}
onMounted(load)
watch(() => [form.companyId, form.trackingNo], () => { previous.value = undefined; clear() })

async function check(save: boolean) {
  if (busy.value || retry.value || options.busy.value) return
  clear()
  const tracking = form.trackingNo.trim()
  if (!form.companyId) fields.value.companyId = '请选择快递公司'
  if (!/^[A-Za-z0-9-]{1,30}$/.test(tracking)) fields.value.trackingNo = '请输入1～30位半角字母、数字或短横线'
  if (save) {
    if (!form.receiverName.trim() || [...form.receiverName.trim()].length > 50) fields.value.receiverName = '请输入1～50个字符'
    if (!/^1[0-9]{10}$/.test(form.receiverPhone)) fields.value.receiverPhone = '请输入以1开头的11位手机号'
    if (!form.locationCode) fields.value.locationCode = '请选择存放位置'
  }
  if (Object.keys(fields.value).length) return
  const trigger = document.activeElement
  let hit: Parcel | undefined
  let ready = false
  await run(async () => {
    const result = await parcels.check(form.companyId, tracking)
    if (result.open) {
      closed.value = false
      hit = result.open
    } else if (result.lastClosed && (!save || previous.value?.no !== result.lastClosed.inboundNo)) {
      closed.value = true
      hit = result.lastClosed
    } else if (save) {
      ready = true
    } else notice.value = '未找到同公司同运单号的记录。'
  })
  if (hit) {
    // A disabled button loses focus. Restore it before showModal records the return target.
    await nextTick()
    if (trigger instanceof HTMLElement) trigger.focus()
    match.value = hit
    return
  }
  if (!ready) return
  const body = { ...form }
  if (previous.value?.same) {
    body.previousInboundNo = previous.value.no
    body.sameParcel = true
  }
  submit(id => parcels.register(id, body), result => {
    receipt.value = result
    revision.value++
  })
}

function decide(same: boolean) {
  const hit = match.value!
  if (closed.value) {
    previous.value = { no: hit.inboundNo, same }
    match.value = undefined
    notice.value = same ? '已选同一包裹再次到站，请核对后保存。' : '已选不同包裹，本次不关联历史记录。'
    return
  }
  submit(id => parcels.confirm(id, hit, same), () => {
    match.value = undefined
    notice.value = same ? '已确认重复，未新增入库记录。' : '已记录为不同包裹，请先核对或更正运单号。'
  })
}
function nextParcel() {
  receipt.value = undefined
  previous.value = undefined
  Object.assign(form, { trackingNo: '', receiverPhone: '', receiverName: '' })
  clear()
  nextTick(() => entry.value?.querySelector('input')?.focus())
}
function printLabel() { window.print() }
</script>

<template>
  <div class="inbound">
    <header class="page-heading"><h1>收件入库登记</h1></header>
    <section v-if="receipt" class="panel parcel-success">
      <div>
        <h2 role="status">入库成功 · {{ receipt.linkStatus }}</h2>
        <p>{{ company }}　{{ form.trackingNo.trim().toUpperCase() }}</p>
        <p>到站时间　{{ shanghai(receipt.eventTime) }}</p>
        <div class="actions">
          <button class="quiet" @click="printLabel">打印标签</button>
          <button class="primary" @click="nextParcel">继续入库</button>
        </div>
      </div>
      <section class="pickup-label" aria-label="取件码标签预览">
        <div>取件码</div><strong>{{ receipt.pickupCode }}</strong>
        <b>存放位置　{{ receipt.locationCode }}</b>
        <div>{{ receipt.inboundNo }}</div>
      </section>
    </section>
    <form v-else ref="entry" class="panel" novalidate @submit.prevent="check(true)">
      <p v-if="options.busy.value" role="status">正在读取快递公司和存放位置…</p>
      <p v-else-if="options.error.value || !lookup?.companies.length || !lookup.locations.length" class="error" role="alert">
        {{ options.error.value || '暂无可用公司或位置，请联系管理员。' }}
        <button class="quiet" type="button" @click="load">重新读取</button>
      </p>
      <fieldset class="parcel-fields" :disabled="!lookup || busy || options.busy.value || !!retry">
        <div class="parcel-grid">
          <ChoiceField v-model="form.companyId" label="快递公司" :error="fields.companyId">
            <option v-for="c in lookup?.companies" :key="c.companyId" :value="c.companyId">{{ c.companyName }}</option>
          </ChoiceField>
          <FormField v-model="form.trackingNo" label="运单号" :error="fields.trackingNo" autocomplete="off" />
          <FormField v-model="form.receiverName" label="收件人姓名" :error="fields.receiverName" autocomplete="off" />
          <FormField v-model="form.receiverPhone" label="收件手机号" :error="fields.receiverPhone" inputmode="tel" autocomplete="off" />
          <ChoiceField v-model="form.locationCode" label="存放位置" :locations="lookup?.locations" :error="fields.locationCode" />
          <div class="intake-guide">按公司和运单号查重。保存后自动匹配学生账号并生成取件码。</div>
        </div>
        <p v-if="previous">上次入库　{{ previous.no }} · {{ previous.same ? '同一包裹再次到站' : '不同包裹' }}</p>
        <p v-if="notice" class="notice" role="status">{{ notice }}</p>
        <p v-if="message && !match" class="error" role="alert">{{ message }}</p>
        <div v-if="!retry" class="actions parcel-submit">
          <button type="button" class="text-action" @click="load">刷新选项</button>
          <button type="button" class="quiet" @click="check(false)">查重</button>
          <button class="primary">{{ busy ? '正在办理…' : '保存入库' }}</button>
        </div>
      </fieldset>
      <div v-if="retry && !match" class="actions">
        <button class="quiet" type="button" :disabled="busy" @click="retry = null; clear()">返回核对</button>
        <button class="primary" type="button" :disabled="busy" @click="retry()">重试原提交</button>
      </div>
    </form>
    <ParcelList title="最近入库记录" mode="detail" :filters="recent" :revision="revision" recent @open="selected = $event" />
    <AppDialog v-if="match" :title="closed ? '发现已办结的同号包裹' : '发现未办结的同号包裹'"
      :busy="busy" dismiss-backdrop @close="match = undefined; if (!retry) clear()">
      <dl class="identity-details">
        <div><dt>入库编号</dt><dd>{{ match.inboundNo }}</dd></div>
        <div><dt>{{ match.companyName }}</dt><dd>{{ match.trackingNo }}</dd></div>
        <div><dt>收件人</dt><dd>{{ match.receiverName }}　{{ match.receiverPhone }}</dd></div>
        <div><dt>存放位置</dt><dd>{{ match.locationCode }}</dd></div>
        <div><dt>{{ statuses[match.packageStatus] }}</dt><dd>{{ shanghai(match.arrivedAt) }}</dd></div>
      </dl>
      <p>{{ closed ? '请核实是否为同一包裹再次到站。' : '两种核对结论均不新增入库。若信息有误，请先更正。' }}</p>
      <p v-if="message || fields.trackingNo" class="error" role="alert">{{ message || fields.trackingNo }}</p>
      <div class="actions">
        <button class="quiet" type="button" autofocus :disabled="busy" @click="match = undefined; if (!retry) clear()">返回入库</button>
        <button v-if="retry" class="primary" :disabled="busy" @click="retry()">重试原提交</button>
        <template v-else>
          <button v-if="!closed" class="quiet" :disabled="busy" @click="selected = { no: match.inboundNo, mode: 'correct', version: match.version }; match = undefined">更正记录</button>
          <button class="quiet" :disabled="busy" @click="decide(false)">不同包裹</button>
          <button class="primary" :disabled="busy" @click="decide(true)">{{ closed ? '同一包裹再次到站' : '确认重复' }}</button>
        </template>
      </div>
    </AppDialog>
    <ParcelPanel v-if="selected" :target="selected" @close="selected = undefined" @refresh="revision++" />
  </div>
</template>
