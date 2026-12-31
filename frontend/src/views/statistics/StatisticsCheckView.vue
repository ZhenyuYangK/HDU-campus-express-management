<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { statisticsApi } from '../../api/req005'
import { useAction } from '../../composables/useAction'
import { account } from '../../stores/session'
import type { StatisticReconciliation, StatisticSummary } from '../../types/statistics'
import { displayTime, monthStartDate, todayDate } from '../../utils/date'

const from = ref(monthStartDate())
const to = ref(todayDate())
const summary = ref<StatisticSummary | null>(null)
const actuals = reactive<Record<string, string>>({})
const notes = reactive<Record<string, string>>({})
const checked = reactive<Record<string, StatisticReconciliation | undefined>>({})
const checking = ref(false)
const formError = ref('')
const checkError = ref('')
const { busy, error, run } = useAction()

const base = computed(() => (account.value?.role === 'admin' ? '/admin/statistics' : '/staff/statistics'))
const rows = computed(() => summary.value?.indicators ?? [])

function resetEntries() {
  for (const key of Object.keys(actuals)) delete actuals[key]
  for (const key of Object.keys(notes)) delete notes[key]
  for (const key of Object.keys(checked)) delete checked[key]
  for (const row of rows.value) {
    actuals[row.indicator.code] = ''
    notes[row.indicator.code] = ''
  }
}

function loadSummary() {
  formError.value = ''
  checkError.value = ''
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
    resetEntries()
  })
}

function systemValue(code: string): number | null {
  if (checked[code]) return checked[code]?.systemValue ?? null
  return summary.value?.indicators.find((item) => item.indicator.code === code)?.value ?? null
}

function actualValue(code: string): number | null {
  const raw = actuals[code]
  if (raw === '' || raw === undefined) return null
  const value = Number(raw)
  return Number.isFinite(value) ? value : null
}

function difference(code: string): number | null {
  const system = systemValue(code)
  const actual = actualValue(code)
  return system === null || actual === null ? null : actual - system
}

function status(code: string): string {
  if (systemValue(code) === null) return '暂无法计算'
  const diff = difference(code)
  if (diff === null) return '未核对'
  return diff === 0 ? '一致' : '差异'
}

function statusClass(code: string): string {
  const value = status(code)
  if (value === '一致') return 'ok'
  if (value === '差异') return 'diff'
  return 'muted'
}

function formatDiff(code: string): string {
  const diff = difference(code)
  if (diff === null) return '—'
  return diff > 0 ? `+${diff}` : String(diff)
}

async function runChecks() {
  formError.value = ''
  checkError.value = ''
  const filled = rows.value.filter((row) => actuals[row.indicator.code] !== '')
  if (!filled.length) {
    formError.value = '请至少填写一项实际值'
    return
  }
  for (const row of filled) {
    const value = actualValue(row.indicator.code)
    if (value === null || value < 0 || !Number.isInteger(value)) {
      formError.value = `${row.indicator.name}的实际值须为非负整数`
      return
    }
  }
  checking.value = true
  const failures: string[] = []
  await Promise.all(
    filled.map(async (row) => {
      const code = row.indicator.code
      try {
        checked[code] = await statisticsApi.check({
          indicatorCode: code,
          from: from.value,
          to: to.value,
          actualValue: actualValue(code) as number,
        })
      } catch {
        checked[code] = undefined
        failures.push(row.indicator.name)
      }
    }),
  )
  checking.value = false
  if (failures.length) checkError.value = `部分指标核对失败：${failures.join('、')}，请重试`
}

onMounted(loadSummary)
</script>

<template>
  <div class="page-heading">
    <h1>统计结果核对</h1>
    <p><RouterLink :to="base">返回统计汇总</RouterLink></p>
  </div>
  <section class="panel">
    <form class="check-filter" @submit.prevent="loadSummary">
      <label>
        起始日期
        <input v-model="from" type="date" required />
      </label>
      <label>
        结束日期
        <input v-model="to" type="date" required />
      </label>
      <button class="primary" type="submit" :disabled="busy">重新查询</button>
    </form>
    <p v-if="formError" class="error" role="alert">{{ formError }}</p>
  </section>
  <p v-if="busy" role="status">正在读取七项指标…</p>
  <p v-else-if="error" class="error" role="alert">
    {{ error }} <button class="quiet" type="button" @click="loadSummary">重试</button>
  </p>
  <template v-else-if="summary">
    <section class="panel check-basis">
      <div><span>统计期间</span><strong>{{ summary.period.from }} 至 {{ summary.period.to }}</strong></div>
      <div><span>查询时刻</span><strong>{{ displayTime(summary.queriedAt) }}</strong></div>
      <div><span>结果生成</span><strong>{{ displayTime(summary.generatedAt) }}</strong></div>
      <div><span>统计口径</span><strong>六项期间指标 + 当前待取量</strong></div>
    </section>
    <section class="panel">
      <div class="check-heading">
        <h2>指标核对</h2>
        <span>同一统计期间、同一批业务记录核对</span>
      </div>
      <div class="table-scroll">
        <table>
          <thead>
            <tr>
              <th>指标</th>
              <th>系统值</th>
              <th>实际值</th>
              <th>差异</th>
              <th>状态</th>
              <th>差异说明</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in summary.indicators" :key="row.indicator.code">
              <td>{{ row.indicator.name }}</td>
              <td>
                <template v-if="systemValue(row.indicator.code) !== null">
                  {{ systemValue(row.indicator.code) }} {{ row.indicator.unit }}
                </template>
                <template v-else>暂无法计算</template>
              </td>
              <td>
                <input
                  v-model="actuals[row.indicator.code]"
                  class="actual-input"
                  type="number"
                  min="0"
                  step="1"
                  :aria-label="`${row.indicator.name}实际值`"
                />
              </td>
              <td>{{ formatDiff(row.indicator.code) }}</td>
              <td><span class="check-status" :class="statusClass(row.indicator.code)">{{ status(row.indicator.code) }}</span></td>
              <td>
                <input
                  v-model="notes[row.indicator.code]"
                  class="note-input"
                  type="text"
                  maxlength="200"
                  :disabled="status(row.indicator.code) !== '差异'"
                  :aria-label="`${row.indicator.name}差异说明`"
                  placeholder="仅本次页面"
                />
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-if="checkError" class="error" role="alert">{{ checkError }}</p>
      <div class="actions">
        <button class="primary" type="button" :disabled="checking" @click="runChecks">
          {{ checking ? '核对中…' : '核对全部' }}
        </button>
      </div>
      <p class="check-note">
        差异说明只在当前页面保留，不保存历史；差异交来源模块按权限核对更正，统计模块不直接改写业务记录。
      </p>
    </section>
  </template>
</template>

<style scoped>
.check-filter {
  display: flex;
  flex-wrap: wrap;
  align-items: end;
  gap: 16px;
}
.check-filter label {
  display: grid;
  gap: 6px;
  font-weight: 700;
}
.check-filter input {
  min-height: 44px;
  padding: 8px 10px;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: var(--surface);
}
.check-basis {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 200px), 1fr));
  gap: 14px;
  margin-bottom: 18px;
}
.check-basis div {
  display: grid;
  gap: 2px;
}
.check-basis span {
  color: #555;
  font-size: 13px;
}
.check-basis strong {
  font-weight: 700;
}
.check-heading {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 10px;
}
.check-heading h2 {
  margin: 0;
}
.check-heading span {
  color: #555;
  font-size: 14px;
}
.actual-input,
.note-input {
  width: 100%;
  min-height: 40px;
  padding: 6px 8px;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: var(--surface);
}
.actual-input {
  min-width: 96px;
}
.note-input {
  min-width: 160px;
}
.check-status {
  display: inline-block;
  padding: 2px 10px;
  border-radius: 999px;
  font-size: 13px;
}
.check-status.ok {
  background: var(--mint);
}
.check-status.diff {
  background: var(--error-bg);
}
.check-status.muted {
  background: var(--sand);
}
.check-note {
  margin: 12px 0 0;
  color: #555;
  font-size: 14px;
}
</style>
