<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import ShipmentPanel from './ShipmentPanel.vue'
import { shipmentsApi } from '../../api/req004'
import { account } from '../../stores/session'
import { shanghai } from '../../composables/useParcelAction'
import { shipmentStatuses, type ShipmentSummary } from '../../types/shipments'
import '../../styles/inbound.css'

const staff = computed(() => account.value?.role === 'staff')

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
const busy = ref(false)
const error = ref('')
const notice = ref('')
const activeNo = ref<string>()
const activeMode = ref<'detail' | 'accept' | 'dispatch' | 'cancel' | 'correct'>('detail')

async function load(target = 1) {
  error.value = ''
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

function resetFilters() {
  filters.shipmentStatus = ''
  filters.submittedFrom = ''
  filters.submittedTo = ''
  filters.keyword = ''
  notice.value = ''
  void load(1)
}

function openDrawer(applicationNo: string, mode: 'detail' | 'accept' | 'dispatch' | 'cancel' | 'correct' = 'detail') {
  activeMode.value = mode
  activeNo.value = applicationNo
}

function onRefresh(message?: string) {
  if (message) notice.value = message
  void load(page.value)
}

onMounted(() => void load(1))
</script>

<template>
  <section class="inbound">
    <header class="page-heading panel-heading">
      <h1>{{ staff ? '寄件办理清单' : '寄件记录查询（只读）' }}</h1>
      <button class="quiet" type="button" :disabled="busy" @click="load(page)">刷新</button>
    </header>

    <p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <p v-if="error" class="error" role="alert">{{ error }}</p>

    <form class="panel parcel-filters" @submit.prevent="load(1)">
      <div class="parcel-grid">
        <div class="field">
          <label for="ship-status">寄件状态</label>
          <select id="ship-status" v-model="filters.shipmentStatus">
            <option value="">全部状态</option>
            <option v-for="(label, code) in shipmentStatuses" :key="code" :value="code">{{ label }}</option>
          </select>
        </div>
        <div class="field">
          <label for="ship-from">提交开始日期</label>
          <input id="ship-from" v-model="filters.submittedFrom" type="date">
        </div>
        <div class="field">
          <label for="ship-to">提交结束日期</label>
          <input id="ship-to" v-model="filters.submittedTo" type="date">
        </div>
        <div class="field">
          <label for="ship-kw">关键词</label>
          <input id="ship-kw" v-model="filters.keyword" type="text" placeholder="申请编号或运单号" maxlength="50">
        </div>
        <div class="actions">
          <button class="quiet" type="button" :disabled="busy" @click="resetFilters">重置</button>
          <button class="primary" type="submit" :disabled="busy">查询</button>
        </div>
      </div>
    </form>

    <section class="panel parcel-list">
      <header class="panel-heading">
        <h2>寄件记录</h2>
        <span v-if="!busy && !error" role="status">共{{ total }}条记录</span>
      </header>
      <p v-if="busy" role="status">正在加载寄件记录…</p>
      <p v-else-if="!rows.length && !error" class="empty">暂无符合条件的寄件申请。</p>
      <div v-else class="table-scroll">
        <table>
          <thead>
            <tr>
              <th>申请编号</th>
              <th>寄件人</th>
              <th>收件人</th>
              <th>快递与运单</th>
              <th>状态</th>
              <th>提交时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in rows" :key="row.applicationNo">
              <td>
                <strong>{{ row.applicationNo }}</strong>
                <small>{{ row.applicantAccountNo }}</small>
              </td>
              <td>{{ row.senderName }}<small>{{ row.senderPhone }}</small></td>
              <td>{{ row.recipientName }}<small>{{ row.recipientPhone }}</small></td>
              <td>
                <template v-if="row.companyName || row.trackingNo">
                  {{ row.companyName || '—' }}<small>{{ row.trackingNo || '—' }}</small>
                </template>
                <template v-else>{{ row.itemDescription }}</template>
              </td>
              <td><span class="status-pill" :class="row.shipmentStatus">{{ shipmentStatuses[row.shipmentStatus] }}</span></td>
              <td>{{ shanghai(row.submittedAt) }}</td>
              <td class="row-actions">
                <button class="quiet" type="button" @click="openDrawer(row.applicationNo, 'detail')">
                  {{ staff ? '办理与详情' : '查看详情' }}
                </button>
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

    <ShipmentPanel
      v-if="activeNo"
      :key="activeNo"
      :application-no="activeNo"
      :initial-mode="activeMode"
      @close="activeNo = undefined"
      @refresh="onRefresh"
    />
  </section>
</template>
