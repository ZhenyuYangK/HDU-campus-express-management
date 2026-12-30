<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { statisticsApi } from '../../api/req005'
import { useAction } from '../../composables/useAction'
import { account } from '../../stores/session'
import { roleLabels } from '../../types/accounts'
import type { StatisticIndicatorCode, StatisticSummary } from '../../types/statistics'
import { indicatorGuide, statisticTypes } from '../../types/statistics'
import { displayTime, monthStartDate, todayDate } from '../../utils/date'

const from = ref(monthStartDate())
const to = ref(todayDate())
const summary = ref<StatisticSummary | null>(null)
const formError = ref('')
const { busy, error, run } = useAction()

const base = computed(() => (account.value?.role === 'admin' ? '/admin/statistics' : '/staff/statistics'))
const roleLabel = computed(() => (account.value ? roleLabels[account.value.role] : ''))
const failedNames = computed(() =>
  (summary.value?.indicators ?? [])
    .filter((item) => !item.available)
    .map((item) => item.indicator.name),
)

function guide(code: string) {
  return indicatorGuide[code as StatisticIndicatorCode]
}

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
    <div class="statistic-top">
      <section class="panel access-card">
        <h2>统计访问</h2>
        <dl>
          <div><dt>当前账号</dt><dd>{{ account?.accountNo }}</dd></div>
          <div><dt>角色</dt><dd>{{ roleLabel }}</dd></div>
          <div><dt>允许范围</dt><dd>全部业务统计（只读）</dd></div>
          <div><dt>数据范围</dt><dd>入库、取件、拒收、退件、寄件记录</dd></div>
        </dl>
        <p class="access-note">统计结果只读，按已确认口径从业务记录生成，不写回来源模块。</p>
      </section>
      <section class="panel basis-card">
        <h2>当前统计基准</h2>
        <dl>
          <div><dt>统计开始</dt><dd>{{ summary.period.from }}</dd></div>
          <div><dt>统计结束</dt><dd>{{ summary.period.to }}</dd></div>
          <div><dt>查询时刻</dt><dd>{{ displayTime(summary.queriedAt) }}</dd></div>
          <div><dt>结果生成</dt><dd>{{ displayTime(summary.generatedAt) }}</dd></div>
        </dl>
        <p class="access-note">六项期间指标按统计期间筛选；当前待取量按查询时刻计算，不按期间筛选。</p>
      </section>
    </div>
    <p v-if="!summary.complete" class="notice" role="alert">
      本次结果不完整：{{ failedNames.join('、') }}暂时无法计算，其余指标不受影响。
      <button class="quiet" type="button" :disabled="busy" @click="load">重试</button>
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
        <p class="statistic-caliber">{{ guide(result.indicator.code).summary }}</p>
        <RouterLink :to="detailLink(result.indicator.code)">查看来源明细</RouterLink>
      </article>
    </div>
    <section class="panel statistic-summary-table">
      <h2>指标汇总</h2>
      <div class="table-scroll">
        <table>
          <thead>
            <tr>
              <th>指标</th>
              <th>类型</th>
              <th>数值</th>
              <th>时间字段</th>
              <th>来源</th>
              <th>说明</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="result in summary.indicators" :key="result.indicator.code">
              <td>
                <RouterLink :to="detailLink(result.indicator.code)">{{ result.indicator.name }}</RouterLink>
              </td>
              <td>{{ statisticTypes[result.indicator.type] }}</td>
              <td>
                <template v-if="result.available">{{ result.value }} {{ result.indicator.unit }}</template>
                <template v-else>暂无法计算</template>
              </td>
              <td>{{ guide(result.indicator.code).timeField }}</td>
              <td>{{ guide(result.indicator.code).source }}</td>
              <td>{{ guide(result.indicator.code).summary }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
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
.statistic-top {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 360px), 1fr));
  gap: 16px;
  margin-bottom: 18px;
}
.access-card h2,
.basis-card h2,
.statistic-summary-table h2 {
  margin-bottom: 12px;
}
.access-card dl,
.basis-card dl {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 16px;
  margin: 0 0 12px;
}
.access-card dl div,
.basis-card dl div {
  display: grid;
  gap: 2px;
}
.access-card dt,
.basis-card dt {
  color: #555;
  font-size: 13px;
}
.access-card dd,
.basis-card dd {
  margin: 0;
  font-weight: 700;
}
.access-note {
  margin: 0;
  color: #555;
  font-size: 14px;
}
.statistic-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 250px), 1fr));
  gap: 16px;
  margin-bottom: 18px;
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
.statistic-summary-table td {
  font-size: 14px;
}
</style>
