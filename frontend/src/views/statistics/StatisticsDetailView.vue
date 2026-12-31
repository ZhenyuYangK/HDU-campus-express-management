<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { statisticsApi } from '../../api/req005'
import { useAction } from '../../composables/useAction'
import { account } from '../../stores/session'
import type { StatisticDetail, StatisticIndicatorCode } from '../../types/statistics'
import {
  indicatorGuide,
  statisticEventLabels,
  statisticStatusLabels,
  statisticTypes,
} from '../../types/statistics'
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
const guide = computed(() => indicatorGuide[indicator.value as StatisticIndicatorCode])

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
    <section class="panel detail-hero">
      <div>
        <p class="detail-badge">{{ statisticTypes[detail.indicator.type] }}</p>
        <p class="detail-value">{{ detail.total }}<span>{{ detail.indicator.unit }}</span></p>
        <p class="detail-caption">
          <template v-if="detail.indicator.type === 'POINT'">
            按查询时刻 {{ displayTime(detail.queriedAt) }} 计算，不使用统计期间。
          </template>
          <template v-else>
            统计期间 {{ detail.period.from }} 至 {{ detail.period.to }}，按{{ guide.timeField }}筛选。
          </template>
        </p>
      </div>
      <dl>
        <div><dt>来源</dt><dd>{{ guide.source }}</dd></div>
        <div><dt>时间字段</dt><dd>{{ guide.timeField }}</dd></div>
        <div><dt>结果生成</dt><dd>{{ displayTime(detail.generatedAt) }}</dd></div>
      </dl>
    </section>
    <div class="detail-layout">
      <section class="panel detail-main">
        <div class="detail-heading">
          <h2>来源记录</h2>
          <span>共{{ detail.total }}条 · 仅列出计入本次统计的记录</span>
        </div>
        <div v-if="!detail.items.length">无符合条件的记录。</div>
        <template v-else>
          <div class="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>记录编号</th>
                  <th>运单号</th>
                  <th>事件</th>
                  <th>事件时间</th>
                  <th>状态</th>
                  <th>快递公司</th>
                  <th>计入</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in detail.items" :key="item.recordNo">
                  <td>{{ item.recordNo }}</td>
                  <td>{{ item.trackingNo ?? '—' }}</td>
                  <td>{{ statisticEventLabels[item.eventType] ?? item.eventType }}</td>
                  <td>{{ displayTime(item.eventTime) }}</td>
                  <td>{{ statusLabel(item.status) }}</td>
                  <td>{{ item.companyName ?? '—' }}</td>
                  <td><span class="counted">计入</span></td>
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
      </section>
      <aside class="panel detail-side">
        <h2>口径说明</h2>
        <p>{{ detail.indicator.caliberText }}</p>
        <p class="detail-note">来源记录只读；统计不写回入库、取件、拒收、退件或寄件记录。</p>
      </aside>
    </div>
  </template>
</template>

<style scoped>
.detail-hero {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 18px;
  background: var(--mint);
}
.detail-badge {
  margin: 0 0 6px;
  color: #555;
  font-size: 13px;
}
.detail-value {
  margin: 0;
  font-size: 48px;
  line-height: 1.1;
}
.detail-value span {
  margin-left: 8px;
  font-size: 18px;
}
.detail-caption {
  margin: 8px 0 0;
  color: #555;
}
.detail-hero dl {
  display: grid;
  gap: 8px;
  margin: 0;
  min-width: min(100%, 260px);
}
.detail-hero dl div {
  display: grid;
  grid-template-columns: 80px 1fr;
  gap: 10px;
}
.detail-hero dt {
  color: #555;
}
.detail-hero dd {
  margin: 0;
  font-weight: 700;
}
.detail-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(240px, 320px);
  gap: 18px;
  align-items: start;
}
.detail-heading {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 10px;
  align-items: baseline;
  margin-bottom: 10px;
}
.detail-heading h2 {
  margin: 0;
}
.detail-heading span {
  color: #555;
  font-size: 14px;
}
.detail-side h2 {
  margin-bottom: 10px;
}
.detail-side p {
  margin: 0 0 12px;
  line-height: 1.6;
}
.detail-note {
  color: #555;
  font-size: 14px;
}
.counted {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--mint);
  font-size: 13px;
  white-space: nowrap;
}
.pager {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 16px;
}
@media (max-width: 900px) {
  .detail-layout {
    grid-template-columns: 1fr;
  }
}
</style>
