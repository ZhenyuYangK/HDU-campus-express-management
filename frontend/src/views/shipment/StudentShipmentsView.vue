<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppDialog from '../../components/AppDialog.vue'
import { shipmentsApi } from '../../api/req004'
import { ApiError } from '../../api/http'
import { shanghai } from '../../composables/useParcelAction'
import {
  cancelMethods,
  correctionTypes,
  shipmentStatuses,
  type ShipmentDetail,
  type ShipmentSummary,
} from '../../types/shipments'
import '../../styles/inbound.css'

const route = useRoute()
const router = useRouter()

const filters = reactive({
  shipmentStatus: '',
  submittedFrom: '',
  submittedTo: '',
  keyword: '',
})
const rows = ref<ShipmentSummary[]>([])
const page = ref(1)
const pages = ref(1)
const total = ref(0)
const detail = ref<ShipmentDetail>()
const busy = ref(false)
const error = ref('')
const notice = ref('')
const confirmingCancel = ref(false)

async function load(target = 1) {
  error.value = ''
  notice.value = ''
  if ((filters.submittedFrom && !filters.submittedTo) || (!filters.submittedFrom && filters.submittedTo)) {
    error.value = '提交日期起止须成对填写'
    return
  }
  if (filters.submittedFrom && filters.submittedTo && filters.submittedFrom > filters.submittedTo) {
    error.value = '结束日期不能早于开始日期'
    return
  }
  if ([...filters.keyword.trim()].length > 50) {
    error.value = '关键词不能超过50个字符'
    return
  }
  busy.value = true
  detail.value = undefined
  page.value = target
  try {
    const result = await shipmentsApi.list(target, {
      shipmentStatus: filters.shipmentStatus || undefined,
      submittedFrom: filters.submittedFrom || undefined,
      submittedTo: filters.submittedTo || undefined,
      keyword: filters.keyword.trim() || undefined,
    })
    total.value = result.total
    pages.value = Math.max(1, Math.ceil(result.total / result.size))
    if (target > pages.value) return await load(pages.value)
    rows.value = result.items
  } catch (e) {
    error.value = e instanceof Error ? e.message : '查询失败，请重试'
    rows.value = []
  } finally {
    busy.value = false
  }
}

async function openDetail(applicationNo: string) {
  error.value = ''
  notice.value = ''
  busy.value = true
  try {
    detail.value = await shipmentsApi.detail(applicationNo)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '读取详情失败'
  } finally {
    busy.value = false
  }
}

async function confirmCancel() {
  if (!detail.value || busy.value) return
  const no = detail.value.applicationNo
  busy.value = true
  error.value = ''
  try {
    detail.value = await shipmentsApi.cancel(no)
    confirmingCancel.value = false
    notice.value = '寄件申请已取消。'
  } catch (e) {
    confirmingCancel.value = false
    error.value = e instanceof Error ? e.message : '取消失败，请重试'
    if (e instanceof ApiError && e.status === 409) {
      try {
        detail.value = await shipmentsApi.detail(no)
      } catch {
        // Keep conflict error message visible.
      }
    }
  } finally {
    busy.value = false
  }
}

function resetFilters() {
  filters.shipmentStatus = ''
  filters.submittedFrom = ''
  filters.submittedTo = ''
  filters.keyword = ''
  void load(1)
}

function backToList() {
  detail.value = undefined
  confirmingCancel.value = false
  void load(page.value)
}

onMounted(async () => {
  const openNo = typeof route.query.open === 'string' ? route.query.open : ''
  await load(1)
  if (openNo) {
    await openDetail(openNo)
  }
})
</script>

<template>
  <section class="inbound">
    <header class="page-heading panel-heading">
      <h1>{{ detail ? '寄件详情' : '我的寄件' }}</h1>
      <div class="actions" style="margin-top: 0">
        <button v-if="detail" class="quiet" type="button" :disabled="busy" @click="backToList">返回列表</button>
        <template v-else>
          <button class="quiet" type="button" :disabled="busy" @click="load(page)">刷新</button>
          <button class="primary" type="button" @click="router.push('/student/shipments/new')">新建寄件申请</button>
        </template>
      </div>
    </header>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>

    <template v-if="!detail">
      <form class="panel parcel-filters" @submit.prevent="load(1)">
        <div class="parcel-grid">
          <div class="field">
            <label for="stu-ship-status">寄件状态</label>
            <select id="stu-ship-status" v-model="filters.shipmentStatus">
              <option value="">全部状态</option>
              <option v-for="(label, code) in shipmentStatuses" :key="code" :value="code">{{ label }}</option>
            </select>
          </div>
          <div class="field">
            <label for="stu-ship-from">提交开始日期</label>
            <input id="stu-ship-from" v-model="filters.submittedFrom" type="date">
          </div>
          <div class="field">
            <label for="stu-ship-to">提交结束日期</label>
            <input id="stu-ship-to" v-model="filters.submittedTo" type="date">
          </div>
          <div class="field">
            <label for="stu-ship-kw">关键词</label>
            <input id="stu-ship-kw" v-model="filters.keyword" type="text" placeholder="申请编号或运单号" maxlength="50">
          </div>
          <div class="actions">
            <button class="quiet" type="button" :disabled="busy" @click="resetFilters">重置</button>
            <button class="primary" type="submit" :disabled="busy">查询</button>
          </div>
        </div>
      </form>

      <section class="panel parcel-list">
        <header class="panel-heading">
          <h2>申请列表</h2>
          <span v-if="!busy && !error" role="status">共{{ total }}条记录</span>
        </header>
        <p v-if="busy" role="status">正在加载寄件记录…</p>
        <p v-else-if="!rows.length && !error" class="empty">暂无符合条件的寄件申请。</p>
        <div v-else class="table-scroll">
          <table>
            <thead>
              <tr>
                <th>申请编号</th>
                <th>收件人</th>
                <th>物品说明</th>
                <th>寄出信息</th>
                <th>状态</th>
                <th>提交时间</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in rows" :key="row.applicationNo">
                <td><strong>{{ row.applicationNo }}</strong></td>
                <td>{{ row.recipientName }}<small>{{ row.recipientPhone }}</small></td>
                <td>{{ row.itemDescription }}</td>
                <td>
                  <template v-if="row.companyName || row.trackingNo">
                    {{ row.companyName || '—' }}<small>{{ row.trackingNo || '—' }}</small>
                  </template>
                  <template v-else>—</template>
                </td>
                <td><span class="status-pill" :class="row.shipmentStatus">{{ shipmentStatuses[row.shipmentStatus] }}</span></td>
                <td>{{ shanghai(row.submittedAt) }}</td>
                <td class="row-actions">
                  <button class="quiet" type="button" :disabled="busy" @click="openDetail(row.applicationNo)">查看详情</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <nav v-if="pages > 1" class="actions pagination" aria-label="分页">
          <span>第{{ page }}页，共{{ pages }}页</span>
          <button class="quiet" type="button" :disabled="busy || page <= 1" @click="load(page - 1)">上一页</button>
          <button class="quiet" type="button" :disabled="busy || page >= pages" @click="load(page + 1)">下一页</button>
        </nav>
      </section>
    </template>

    <article v-else class="panel">
      <header class="panel-heading">
        <h2>{{ detail.applicationNo }}</h2>
        <span class="status-pill" :class="detail.shipmentStatus">{{ shipmentStatuses[detail.shipmentStatus] }}</span>
      </header>

      <dl class="identity-details" style="margin-top: 16px">
        <div><dt>寄件人姓名</dt><dd>{{ detail.senderName }}</dd></div>
        <div><dt>寄件人手机号</dt><dd>{{ detail.senderPhone }}</dd></div>
        <div><dt>收件人姓名</dt><dd>{{ detail.recipientName }}</dd></div>
        <div><dt>收件人手机号</dt><dd>{{ detail.recipientPhone }}</dd></div>
        <div><dt>收件详细地址</dt><dd>{{ detail.recipientAddress }}</dd></div>
        <div><dt>物品说明</dt><dd>{{ detail.itemDescription }}</dd></div>
        <div><dt>提交时间</dt><dd>{{ shanghai(detail.submittedAt) }}</dd></div>
        <div v-if="detail.acceptedAt"><dt>受理时间</dt><dd>{{ shanghai(detail.acceptedAt) }} · {{ detail.acceptedBy }}</dd></div>
        <div v-if="detail.companyName"><dt>快递公司</dt><dd>{{ detail.companyName }}</dd></div>
        <div v-if="detail.trackingNo"><dt>运单号</dt><dd>{{ detail.trackingNo }}</dd></div>
        <div v-if="detail.dispatchedAt"><dt>寄出完成时间</dt><dd>{{ shanghai(detail.dispatchedAt) }} · {{ detail.dispatchedBy }}</dd></div>
        <div v-if="detail.cancelMethod"><dt>取消方式</dt><dd>{{ cancelMethods[detail.cancelMethod] }}</dd></div>
        <div v-if="detail.cancelledAt"><dt>取消时间</dt><dd>{{ shanghai(detail.cancelledAt) }} · {{ detail.cancelledBy }}</dd></div>
        <div v-if="detail.cancelReason"><dt>取消原因</dt><dd>{{ detail.cancelReason }}</dd></div>
      </dl>

      <div v-if="detail.shipmentStatus === 'PENDING_ACCEPTANCE'" class="actions">
        <button class="quiet" type="button" :disabled="busy" @click="confirmingCancel = true">取消寄件</button>
      </div>
      <p v-else-if="detail.shipmentStatus === 'ACCEPTED'" class="notice">
        申请已受理，无法自主取消。如需取消或修改信息，请联系驿站工作人员办理。
      </p>
      <p v-else-if="detail.shipmentStatus === 'DISPATCHED'" class="notice">
        包裹已寄出，无法取消。
      </p>

      <section v-if="detail.corrections.length" class="parcel-history">
        <h2>更正与补充说明</h2>
        <article v-for="item in detail.corrections" :key="item.correctionId">
          <strong>{{ correctionTypes[item.correctionType] }}（{{ shipmentStatuses[item.statusAtCorrection] }}）</strong>
          <p>原因：{{ item.correctionReason }}</p>
          <p v-if="item.correctionNote">说明：{{ item.correctionNote }}</p>
          <small>{{ shanghai(item.correctedAt) }} · {{ item.correctedBy }}</small>
        </article>
      </section>

      <AppDialog
        v-if="confirmingCancel"
        title="取消寄件申请"
        :busy="busy"
        dismiss-backdrop
        @close="confirmingCancel = false"
      >
        <p>申请编号：{{ detail.applicationNo }}</p>
        <p>确认自主取消本次待受理寄件申请？取消后该申请将终止且无法恢复。</p>
        <div class="actions">
          <button class="quiet" type="button" :disabled="busy" @click="confirmingCancel = false">返回</button>
          <button class="primary" type="button" :disabled="busy" @click="confirmCancel">{{ busy ? '取消中…' : '确认取消' }}</button>
        </div>
      </AppDialog>
    </article>
  </section>
</template>
