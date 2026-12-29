<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { statisticsApi } from '../../api/req005'
import { useAction } from '../../composables/useAction'
import { account } from '../../stores/session'
import type { StatisticSummary } from '../../types/statistics'
import { statisticTypes } from '../../types/statistics'
import { displayTime, monthStartDate, todayDate } from '../../utils/date'

const from = ref(monthStartDate())
const to = ref(todayDate())
const summary = ref<StatisticSummary | null>(null)
const formError = ref('')
const { busy, error, run } = useAction()

const base = computed(() => (account.value?.role === 'admin' ? '/admin/statistics' : '/staff/statistics'))
const failedNames = computed(() =>
  (summary.value?.indicators ?? [])
    .filter((item) => !item.available)
    .map((item) => item.indicator.name),
)

function load() {
  formError.value = ''
  if (!from.value || !to.value) {
    formError.value = '请选择完整的统计起止日期'
    return
  }
  if (from.value > to.value) {
    formError.value = '结束日期不得早于起始日期'
    return
  }
  void run(async () => {
    summary.value = await statisticsApi.summary(from.value, to.value)
  })
}

function detailLink(code: string) {
  return { path: `${base.value}/${code}`, query: { from: from.value, to: to.value } }
}

onMounted(load)
</script>

<template>
  <div class="page-heading">
    <h1>业务统计</h1>
    <p>管理员与工作人员可查看全站七项统计；学生没有统计查看权限。</p>
  </div>
  <section class="panel">
    <form class="statistic-filter" @submit.prevent="load">
      <label>
        起始日期
        <input v-model="from" type="date" required />
      </label>
      <label>
        结束日期
        <input v-model="to" type="date" required />
      </label>
      <button class="primary" type="submit" :disabled="busy">查询</button>
      <RouterLink class="statistic-check-link" :to="`${base}/check`">结果核对</RouterLink>
    </form>
    <p v-if="formError" class="error" role="alert">{{ formError }}</p>
  </section>
  <p v-if="busy" role="status">正在计算统计结果…</p>
  <p v-else-if="error" class="error" role="alert">
    {{ error }} <button class="quiet" type="button" @click="load">重试</button>
  </p>
  <template v-else-if="summary">
    <p v-if="!summary.complete" class="notice" role="alert">
      本次结果不完整：{{ failedNames.join('、') }}暂时无法计算，其余指标不受影响。
      <button class="quiet" type="button" :disabled="busy" @click="load">重试</button>
    </p>
    <p class="statistic-generated">
      统计期间 {{ summary.period.from }} 至 {{ summary.period.to }}，生成于
      {{ displayTime(summary.generatedAt) }}
    </p>
    <div class="statistic-grid">
      <article v-for="result in summary.indicators" :key="result.indicator.code" class="panel statistic-card">
        <h2>{{ result.indicator.name }}</h2>
        <p v-if="result.available" class="statistic-value">
          {{ result.value }}<span>{{ result.indicator.unit }}</span>
        </p>
        <p v-else class="statistic-failed">暂无法计算</p>
        <p class="statistic-meta">
          {{ statisticTypes[result.indicator.type] }}
          <template v-if="result.failedSource"> · 来源{{ result.failedSource }}读取失败</template>
          <template v-else-if="result.indicator.type === 'POINT'">
            · 按查询时刻 {{ displayTime(summary.queriedAt) }}
          </template>
        </p>
        <p class="statistic-caliber">{{ result.indicator.caliberText }}</p>
        <RouterLink :to="detailLink(result.indicator.code)">查看来源明细</RouterLink>
      </article>
    </div>
  </template>
</template>

<style scoped>
.statistic-filter {
  display: flex;
  flex-wrap: wrap;
  align-items: end;
  gap: 16px;
}
.statistic-filter label {
  display: grid;
  gap: 6px;
  font-weight: 700;
}
.statistic-filter input {
  min-height: 44px;
  padding: 8px 10px;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: var(--surface);
}
.statistic-check-link {
  align-self: center;
}
.statistic-generated {
  margin: 0 0 16px;
  color: #555;
}
.statistic-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 250px), 1fr));
  gap: 16px;
}
.statistic-card {
  display: grid;
  align-content: start;
  gap: 8px;
}
.statistic-card h2 {
  margin: 0;
  font-size: 18px;
}
.statistic-value {
  margin: 0;
  font-size: 40px;
  line-height: 1.1;
}
.statistic-value span {
  margin-left: 6px;
  font-size: 16px;
}
.statistic-failed {
  margin: 0;
  font-size: 22px;
  color: #913b43;
}
.statistic-meta,
.statistic-caliber {
  margin: 0;
  color: #555;
  font-size: 14px;
  line-height: 1.5;
}
</style>
