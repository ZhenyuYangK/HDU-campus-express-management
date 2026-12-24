<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import StudentPickup from '../components/StudentPickup.vue'
import { shanghai as date } from '../composables/useParcelAction'
import { student, type Detail, type Parcel } from '../api/req003'
import { ApiError } from '../api/http'
import { statuses, refusalStatuses } from '../types/inbounds'
import AppDialog from '../components/AppDialog.vue'
import FormField from '../components/FormField.vue'
import '../styles/inbound.css'

const props = defineProps<{ pickup?: boolean }>()
const router = useRouter()
const status = ref('')
const total = ref(0)
const collecting = ref(!!props.pickup)
const completed = ref<Detail>()
const direct = ref(!!props.pickup)
const rows = ref<Parcel[]>([])
const page = ref(1)
const pages = ref(1)
const detail = ref<Detail>()
const busy = ref(false)
const error = ref('')
const notice = ref('')
const mode = ref<'' | 'refuse' | 'withdraw'>('')
const reason = ref('')
const titles = { refuse: '申请拒收', withdraw: '撤回拒收' }

function reset() {
  mode.value = ''
  reason.value = error.value = notice.value = ''
}

function beginPickup(fromList: boolean) {
  reset()
  direct.value = fromList
  collecting.value = true
  completed.value = undefined
}

function back() {
  if (props.pickup) return router.push('/student/parcels')
  collecting.value = false
  completed.value = undefined
  return load(page.value)
}

async function refreshAfterConflict(message: string) {
  const current = detail.value
  if (!current) return
  busy.value = true
  try {
    detail.value = await student.detail(current.inboundNo)
    error.value = message
    if (detail.value.version !== current.version) {
      mode.value = ''
      collecting.value = false
    }
  } catch {
    mode.value = ''
    collecting.value = false
    detail.value = undefined
    rows.value = []
    error.value = message + '。无法读取最新进度，请刷新重试。'
  } finally {
    busy.value = false
  }
}

async function load(target = 1) {
  reset()
  busy.value = true
  detail.value = undefined
  rows.value = []
  page.value = target
  try {
    const result = await student.list(target, status.value)
    total.value = result.total
    pages.value = Math.max(1, Math.ceil(result.total / result.size))
    if (target > pages.value) return await load(pages.value)
    rows.value = result.items
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    busy.value = false
  }
}
onMounted(() => { if (!props.pickup) void load() })

async function open(row: Parcel) {
  reset()
  busy.value = true
  try {
    detail.value = await student.detail(row.inboundNo)
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    busy.value = false
  }
}

async function submit() {
  const p = detail.value
  const action = mode.value
  if (!p || !action || busy.value) return
  error.value = ''
  busy.value = true
  try {
    if (action === 'refuse') {
      if ([...reason.value.trim()].length > 100) throw new Error('拒收原因最多100个字符')
      detail.value = await student.refuse(p, reason.value)
    } else {
      detail.value = await student.withdraw(p)
    }
    reset()
    notice.value = action === 'withdraw' && detail.value.status === 'PENDING_PICKUP'
      ? '撤回成功，已恢复待取件。' : '办理结果已更新，当前状态为' + statuses[detail.value.status]
  } catch (e) {
    error.value = (e as Error).message
    if (e instanceof ApiError && [403, 404, 409].includes(e.status)) {
      await refreshAfterConflict((action === 'withdraw' ? '撤回失败。' : '') + e.message)
    }
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section class="student-parcels">
    <header class="panel-heading">
      <h1>{{ collecting || completed ? '自助取件' : detail ? '包裹详情' : '我的包裹' }}</h1>
      <button v-if="detail && !collecting && !completed" class="quiet" :disabled="busy" @click="load(page)">返回列表</button>
      <div v-if="!detail && !collecting && !completed" class="filters">
        <button class="quiet" :disabled="busy" @click="load(page)">刷新</button>
        <button class="primary" :disabled="busy" @click="beginPickup(true)">自助取件</button>
      </div>
    </header>
    <p v-if="!mode && error" role="alert" class="error">{{ error }}</p>
    <p v-if="notice" role="status" class="notice">{{ notice }}</p>
    <article v-if="completed" class="panel form-panel">
      <h2>取件完成</h2>
      <p role="status">核验通过，包裹已出库。</p>
      <dl>
        <dt>快递公司</dt><dd>{{ completed.companyName }}</dd>
        <dt>运单号</dt><dd>{{ completed.trackingNo }}</dd>
        <dt>取件时间</dt><dd>{{ date(completed.pickedUpAt) }}</dd>
      </dl>
      <div class="actions">
        <button class="quiet" @click="beginPickup(true)">继续自助取件</button>
        <button class="primary" @click="back">返回我的包裹</button>
      </div>
    </article>
    <StudentPickup v-else-if="collecting" :parcel="direct ? undefined : detail"
      @cancel="direct ? back() : collecting = false" @refresh="refreshAfterConflict"
      @done="completed = $event; collecting = false; detail = undefined" />
    <template v-else-if="!detail">
      <div class="filters" aria-label="按状态筛选">
        <span v-if="!busy && !error" role="status">共{{ total }}件包裹</span>
        <button v-for="(label, key) in { '': '全部', ...statuses }" :key="key"
          :class="key === status ? 'primary' : 'quiet'" :aria-pressed="key === status" :disabled="busy"
          @click="status = key; load()">{{ label }}</button>
      </div>
      <p v-if="busy" role="status">正在读取包裹…</p>
      <p v-else-if="!rows.length && !error" class="panel">当前没有符合条件的包裹。</p>
      <article v-for="row in rows" :key="row.inboundNo" class="panel summary">
        <div><strong>{{ row.companyName }}</strong><p>{{ row.trackingNo }}</p></div>
        <div>到站时间<p>{{ date(row.arrivedAt) }}</p></div>
        <span class="status-pill" :class="row.status">{{ statuses[row.status] }}</span>
        <button class="quiet" :disabled="busy" @click="open(row)">查看详情</button>
      </article>
      <nav v-if="pages > 1" class="actions" aria-label="分页">
        <button class="quiet" :disabled="busy || page === 1" @click="load(page - 1)">上一页</button>
        第{{ page }}页，共{{ pages }}页
        <button class="quiet" :disabled="busy || page >= pages" @click="load(page + 1)">下一页</button>
      </nav>
    </template>
    <article v-else class="panel">
      <header class="panel-heading">
        <h2>{{ detail.companyName }} · {{ detail.trackingNo }}</h2>
        <span class="status-pill" :class="detail.status">{{ statuses[detail.status] }}</span>
      </header>
      <dl>
        <dt>入库编号</dt><dd>{{ detail.inboundNo }}</dd>
        <dt>收件人</dt><dd>{{ detail.maskedName }}</dd>
        <dt>到站时间</dt><dd>{{ date(detail.arrivedAt) }}</dd>
        <template v-if="detail.status === 'PENDING_PICKUP' && !mode">
          <dt>存放位置</dt><dd>{{ detail.locationCode }}</dd>
          <dt>取件码</dt><dd>{{ detail.pickupCode }}</dd>
        </template>
        <template v-if="detail.pickedUpAt"><dt>取件时间</dt><dd>{{ date(detail.pickedUpAt) }}</dd></template>
        <template v-if="detail.refusalStatus">
          <dt>拒收申请</dt><dd>{{ refusalStatuses[detail.refusalStatus] }} · {{ detail.requestNo }}</dd>
        </template>
        <template v-if="detail.reason"><dt>拒收原因</dt><dd>{{ detail.reason }}</dd></template>
        <template v-if="detail.requestedAt"><dt>申请时间</dt><dd>{{ date(detail.requestedAt) }}</dd></template>
        <template v-if="detail.withdrawnAt"><dt>撤回结果</dt><dd>成功</dd><dt>撤回时间</dt><dd>{{ date(detail.withdrawnAt) }}</dd></template>
        <template v-if="detail.returnNo"><dt>退件记录编号</dt><dd>{{ detail.returnNo }}</dd></template>
        <template v-if="detail.startedAt"><dt>开始退件</dt><dd>{{ date(detail.startedAt) }}</dd></template>
        <template v-if="detail.completedAt"><dt>退件完成</dt><dd>{{ date(detail.completedAt) }}</dd></template>
      </dl>
      <template v-if="detail.status === 'PENDING_PICKUP'">
        <div v-if="!mode" class="pickup-label">包裹定位<strong>{{ detail.locationCode }}-{{ detail.pickupCode }}</strong></div>
        <div class="actions">
          <button class="primary" @click="beginPickup(false)">自助取件</button>
          <button class="quiet" @click="reset(); mode = 'refuse'">申请拒收</button>
        </div>
      </template>
      <template v-else-if="detail.status === 'REFUSED_PENDING_RETURN' && detail.refusalStatus === 'PENDING_RETURN'">
        <p>取件已暂停。工作人员开始退件前，你可以撤回申请。</p>
        <button class="quiet" @click="reset(); mode = 'withdraw'">撤回拒收</button>
      </template>
      <p v-else-if="detail.status === 'RETURNING'">工作人员已开始退件，当前无法取件或撤回。</p>
      <p v-else-if="detail.status === 'RETURNED'">退件已完成，无法恢复取件。</p>
      <section v-for="item in detail.previousRequests" :key="item.requestNo" class="parcel-history">
        <h3>历史拒收申请</h3>
        <dl>
          <dt>申请编号</dt><dd>{{ item.requestNo }}</dd>
          <dt>申请时间</dt><dd>{{ date(item.requestedAt) }}</dd>
          <dt>申请状态</dt><dd>{{ refusalStatuses[item.status] }}</dd>
          <template v-if="item.reason"><dt>拒收原因</dt><dd>{{ item.reason }}</dd></template>
          <template v-if="item.withdrawnAt"><dt>撤回时间</dt><dd>{{ date(item.withdrawnAt) }}</dd></template>
        </dl>
      </section>
      <AppDialog v-if="mode" :title="titles[mode]" :busy="busy" dismiss-backdrop @close="reset">
        <form @submit.prevent="submit">
          <p>{{ detail.companyName }} · {{ detail.trackingNo }}</p>
          <template v-if="mode === 'refuse'">
            <p>提交后暂停取件，工作人员开始退件后无法撤回。</p>
            <fieldset :disabled="busy">
              <FormField v-model="reason" label="拒收原因（选填）" hint="最多100个字符" focus />
            </fieldset>
          </template>
          <template v-else>
            <p>拒收申请编号 · {{ detail.requestNo }}</p>
            <p>申请时间 · {{ date(detail.requestedAt) }}</p>
            <p>确认撤回本次拒收申请并恢复待取件状态？</p>
          </template>
          <p v-if="error" role="alert" class="error">{{ error }}</p>
          <div class="actions">
            <button class="quiet" type="button" :disabled="busy" @click="reset">取消</button>
            <button class="primary" :disabled="busy">{{ busy ? '办理中…' : mode === 'refuse' ? '提交拒收' : '确认撤回' }}</button>
          </div>
        </form>
      </AppDialog>
    </article>
  </section>
</template>

<style scoped>
.student-parcels { display: grid; gap: 16px; overflow-wrap: anywhere; }
.summary { display: grid; grid-template-columns: 1.3fr 1fr auto auto; align-items: center; gap: 16px; }
.summary p { margin: 4px 0 0; }
.filters, .actions { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.actions { margin-top: 18px; }
dl { display: grid; grid-template-columns: 6em 1fr; gap: 12px; margin: 22px 0; }
dd { margin: 0; }
form { display: grid; gap: 12px; }
fieldset { min-width: 0; margin: 0; padding: 0; border: 0; }
@media (max-width: 760px) {
  .summary { grid-template-columns: minmax(0, 1fr) auto; justify-items: start; }
  .pickup-label strong { font-size: 22px; }
}
</style>
