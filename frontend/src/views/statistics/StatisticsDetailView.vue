<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { statisticsApi } from '../../api/req005'
import { useAction } from '../../composables/useAction'
import { account } from '../../stores/session'
import type { StatisticDetail } from '../../types/statistics'
import { statisticEventLabels, statisticStatusLabels } from '../../types/statistics'
import { displayTime, monthStartDate, todayDate } from '../../utils/date'

const route = useRoute()
const indicator = computed(() => String(route.params.indicator ?? ''))
const from = ref(String(route.query.from ?? monthStartDate()))
const to = ref(String(route.query.to ?? todayDate()))
const page = ref(1)
const size = 20
const detail = ref<StatisticDetail | null>(null)
const { busy, error, run } = useAction()

const base = computed(() => (account.value?.role === 'admin' ? '/admin/statistics' : '/staff/statistics'))
const pages = computed(() => Math.max(1, Math.ceil((detail.value?.total ?? 0) / size)))

function load() {
  void run(async () => {
    detail.value = await statisticsApi.detail(indicator.value, from.value, to.value, page.value, size)
  })
}

function statusLabel(status: string): string {
  return status in statisticStatusLabels
    ? statisticStatusLabels[status as keyof typeof statisticStatusLabels]
    : status
}

function go(target: number) {
  if (target < 1 || target > pages.value || target === page.value) return
  page.value = target
  load()
}

onMounted(load)
</script>

<template>
  <div class="page-heading">
    <h1>{{ detail?.indicator.name ?? '来源明细' }}</h1>
    <p>
      <RouterLink :to="{ path: base, query: { from, to } }">返回统计汇总</RouterLink>
    </p>
  </div>
  <p v-if="busy" role="status">正在读取来源明细…</p>
  <p v-else-if="error" class="error" role="alert">
    {{ error }} <button class="quiet" type="button" @click="load">重试</button>
  </p>
  <template v-else-if="detail">
    <p v-if="detail.indicator.type === 'POINT'" class="notice">
      当前待取量按查询时刻 {{ displayTime(detail.queriedAt) }} 计算，不使用统计期间。
    </p>
    <p class="detail-meta">
      统计期间 {{ detail.period.from }} 至 {{ detail.period.to }} · 共 {{ detail.total }} 条
    </p>
    <p class="detail-caliber">{{ detail.indicator.caliberText }}</p>
    <div v-if="!detail.items.length" class="panel">无符合条件的记录。</div>
    <template v-else>
      <div class="panel table-scroll">
        <table>
          <thead>
            <tr>
              <th>记录编号</th>
              <th>事件</th>
              <th>事件时间</th>
              <th>状态</th>
              <th>快递公司</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in detail.items" :key="item.recordNo">
              <td>{{ item.recordNo }}</td>
              <td>{{ statisticEventLabels[item.eventType] ?? item.eventType }}</td>
              <td>{{ displayTime(item.eventTime) }}</td>
              <td>{{ statusLabel(item.status) }}</td>
              <td>{{ item.companyName ?? '—' }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="pager">
        <button class="quiet" type="button" :disabled="page <= 1 || busy" @click="go(page - 1)">上一页</button>
        <span>第 {{ page }} / {{ pages }} 页</span>
        <button class="quiet" type="button" :disabled="page >= pages || busy" @click="go(page + 1)">下一页</button>
      </div>
    </template>
  </template>
</template>

<style scoped>
.detail-meta,
.detail-caliber {
  margin: 0 0 12px;
  color: #555;
}
.detail-caliber {
  max-width: 900px;
  line-height: 1.6;
}
.pager {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 16px;
}
</style>
