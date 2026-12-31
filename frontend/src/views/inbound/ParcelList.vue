<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { parcels } from '../../api/req002'
import { ApiError } from '../../api/http'
import { shanghai } from '../../composables/useParcelAction'
import { statuses, type Target, type Filters, type Page, type Parcel, type Mode } from '../../types/inbounds'

const props = defineProps<{
  title: string; filters: Filters; mode: Mode; recent?: boolean; revision: number
}>()
const emit = defineEmits<{ open: [target: Target] }>()
const labels = { detail: '详情', link: '补关联', correct: '更正', start: '开始退件', finish: '完成登记' }
const page = ref<Page>()
const loading = ref(false)
const failure = ref('')
const byCompletion = computed(() => props.filters.timeField === 'completedAt')
let requested = 1
let sequence = 0

async function load(number: number) {
  requested = number
  const ticket = ++sequence
  loading.value = true
  failure.value = ''
  try {
    const result = await parcels.list(props.filters, number, props.recent ? 5 : 20)
    if (ticket !== sequence) return
    if (!result.items.length && number > 1) {
      return await load(Math.max(1, Math.ceil(result.total / result.size)))
    }
    page.value = result
  } catch (err) {
    if (ticket === sequence) failure.value = err instanceof ApiError ? err.message : '暂时无法读取记录'
  } finally {
    if (ticket === sequence) loading.value = false
  }
}

function action(row: Parcel) {
  return props.mode === 'correct' && ['PICKED_UP', 'RETURNED'].includes(row.packageStatus)
    ? '追加说明' : labels[props.mode]
}
watch(() => props.filters, () => load(1), { immediate: true })
watch(() => props.revision, () => load(requested))
</script>

<template>
  <section class="panel parcel-list" :aria-label="title">
    <header class="panel-heading">
      <h2>{{ title }}</h2>
      <RouterLink v-if="recent" to="/staff/records">查看全部 →</RouterLink>
      <button v-else class="text-action" :disabled="loading" @click="load(requested)">刷新</button>
    </header>
    <p v-if="loading" role="status">正在读取记录…</p>
    <p v-else-if="failure" class="error" role="alert">{{ failure }} <button class="quiet" @click="load(requested)">重试</button></p>
    <p v-else-if="!page?.items.length" class="empty" role="status">暂无符合条件的记录</p>
    <template v-else>
      <div class="table-scroll">
        <table>
          <thead><tr>
            <th scope="col">入库编号 / 运单号</th>
            <th scope="col">快递公司 / 位置</th>
            <th v-if="!recent" scope="col">收件人 / 手机号</th>
            <th scope="col">包裹状态 / 关联</th>
            <th scope="col">{{ mode === 'finish' ? '退件编号 / 开始时间' : byCompletion ? '退件完成时间' : '到站时间' }}</th>
            <th scope="col">操作</th>
          </tr></thead>
          <tbody>
            <tr v-for="row in page.items" :key="row.inboundNo">
              <td>{{ row.inboundNo }}<small>{{ row.trackingNo }}</small></td>
              <td>{{ row.companyName }}<small>{{ row.locationCode }}</small></td>
              <td v-if="!recent">{{ row.receiverName }}<small>{{ row.receiverPhone }}</small></td>
              <td><span class="status-pill" :class="row.packageStatus">{{ statuses[row.packageStatus] }}</span><small>{{ row.linkStatus }}</small></td>
              <td v-if="mode === 'finish'">{{ row.returnInfo?.returnNo }}<small>{{ shanghai(row.returnInfo?.startedAt) }}</small></td>
              <td v-else>{{ shanghai(byCompletion ? row.returnInfo?.completedAt : row.arrivedAt) }}<small v-if="row.returnInfo">{{ row.returnInfo.returnNo }}</small></td>
              <td>
                <button class="text-action" @click="emit('open', { no: row.inboundNo, mode, version: row.version })">{{ action(row) }}</button>
                <button v-if="mode !== 'detail'" class="text-action" @click="emit('open', { no: row.inboundNo, mode: 'detail', version: row.version })">详情</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-if="!recent" class="actions pagination">
        <span>共{{ page.total }}条 · 第{{ page.page }}页</span>
        <button class="quiet" :disabled="page.page === 1" @click="load(page.page - 1)">上一页</button>
        <button class="quiet" :disabled="page.page * page.size >= page.total" @click="load(page.page + 1)">下一页</button>
      </div>
    </template>
  </section>
</template>
