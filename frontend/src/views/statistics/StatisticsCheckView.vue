<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { statisticsApi } from '../../api/req005'
import { useAction } from '../../composables/useAction'
import { account } from '../../stores/session'
import type { StatisticReconciliation, StatisticSummary } from '../../types/statistics'
import { displayTime, monthStartDate, todayDate } from '../../utils/date'

const from = ref(monthStartDate())
const to = ref(todayDate())
const options = ref<StatisticSummary | null>(null)
const code = ref('')
const actual = ref<number | ''>('')
const result = ref<StatisticReconciliation | null>(null)
const formError = ref('')
const { busy, error, fields, run } = useAction()

const base = computed(() => (account.value?.role === 'admin' ? '/admin/statistics' : '/staff/statistics'))
const selected = computed(
  () => options.value?.indicators.find((item) => item.indicator.code === code.value)?.indicator ?? null,
)

function loadOptions() {
  void run(async () => {
    options.value = await statisticsApi.summary(from.value, to.value)
    if (!code.value && options.value.indicators.length) {
      code.value = options.value.indicators[0].indicator.code
    }
  })
}

function submit() {
  formError.value = ''
  result.value = null
  if (!code.value) {
    formError.value = '请选择统计指标'
    return
  }
  if (!from.value || !to.value) {
    formError.value = '请选择完整的统计起止日期'
    return
  }
  if (from.value > to.value) {
    formError.value = '结束日期不得早于起始日期'
    return
  }
  if (actual.value === '' || actual.value === null || Number.isNaN(actual.value)) {
    formError.value = '请输入核对的实际值'
    return
  }
  if (actual.value < 0) {
    formError.value = '实际值不能为负数'
    return
  }
  void run(async () => {
    result.value = await statisticsApi.check({
      indicatorCode: code.value,
      from: from.value,
      to: to.value,
      actualValue: Number(actual.value),
    })
  })
}

onMounted(loadOptions)
</script>

<template>
  <div class="page-heading">
    <h1>统计结果核对</h1>
    <p><RouterLink :to="base">返回统计汇总</RouterLink></p>
  </div>
  <p v-if="error" class="error" role="alert">
    {{ error }} <button class="quiet" type="button" @click="loadOptions">重试</button>
  </p>
  <p v-else-if="!options && busy" role="status">正在读取指标…</p>
  <section v-if="options" class="panel form-panel">
    <form @submit.prevent="submit">
      <div class="field">
        <label for="check-indicator">统计指标</label>
        <select id="check-indicator" v-model="code">
          <option v-for="item in options.indicators" :key="item.indicator.code" :value="item.indicator.code">
            {{ item.indicator.name }}
          </option>
        </select>
      </div>
      <div class="field">
        <label for="check-from">起始日期</label>
        <input id="check-from" v-model="from" type="date" required />
      </div>
      <div class="field">
        <label for="check-to">结束日期</label>
        <input id="check-to" v-model="to" type="date" required />
      </div>
      <div class="field">
        <label for="check-actual">实际值（{{ selected?.unit ?? '件' }}）</label>
        <input id="check-actual" v-model.number="actual" type="number" min="0" step="1" required />
        <p v-if="fields.actualValue" class="field-error">{{ fields.actualValue }}</p>
      </div>
      <p v-if="formError" class="error" role="alert">{{ formError }}</p>
      <div class="actions">
        <button class="primary" type="submit" :disabled="busy">核对</button>
      </div>
    </form>
  </section>
  <section v-if="result" class="panel check-result">
    <h2>{{ result.indicator.name }}</h2>
    <dl>
      <div><dt>系统值</dt><dd>{{ result.systemValue ?? '暂无法计算' }}</dd></div>
      <div><dt>实际值</dt><dd>{{ result.actualValue }}</dd></div>
      <div><dt>差异（实际−系统）</dt><dd>{{ result.difference ?? '—' }}</dd></div>
      <div><dt>统计期间</dt><dd>{{ result.period.from }} 至 {{ result.period.to }}</dd></div>
      <div><dt>结果生成</dt><dd>{{ displayTime(result.generatedAt) }}</dd></div>
    </dl>
    <p v-if="!result.complete" class="notice">部分来源读取失败，系统值暂时无法完整核对。</p>
    <p v-if="result.difference === 0" class="notice">系统值与实际值一致。</p>
    <p v-else-if="result.difference !== null" class="notice">
      存在差异，请交由对应来源模块按权限核对更正；统计模块不直接改写业务记录。
    </p>
    <p class="check-note">核对结果只在当前页面展示，不保存历史记录。</p>
  </section>
</template>

<style scoped>
.check-result {
  max-width: 620px;
  margin-top: 18px;
}
.check-result dl {
  display: grid;
  gap: 8px;
  margin: 0 0 12px;
}
.check-result dl div {
  display: grid;
  grid-template-columns: 140px 1fr;
  gap: 12px;
}
.check-result dt {
  font-weight: 700;
}
.check-result dd {
  margin: 0;
}
.check-note {
  margin: 0;
  color: #555;
  font-size: 14px;
}
</style>
