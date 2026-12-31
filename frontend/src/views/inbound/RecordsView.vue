<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { account } from '../../stores/session'
import { statuses, type Filters, type Target } from '../../types/inbounds'
import FormField from '../../components/FormField.vue'
import ChoiceField from './ChoiceField.vue'
import ParcelList from './ParcelList.vue'
import ParcelPanel from './ParcelPanel.vue'
import '../../styles/inbound.css'

const props = defineProps<{ page: 'pending' | 'returns' | 'corrections' | 'records' }>()
const titles = { pending: '待关联包裹补关联', returns: '退件办理与完成登记', corrections: '记录更正', records: '收件退件记录查询' }
const manual = ref(false)
const selected = ref<Target>()
const revision = ref(0)
const notice = ref('')
const errors = ref<Record<string, string>>({})
const empty = { keyword: '', startDate: '', endDate: '', timeField: 'arrivedAt', packageStatus: '', linkStatus: '', returnSource: '' }
const draft = reactive({ ...empty })
const applied = ref<Filters>({})
const full = props.page === 'records' || props.page === 'corrections'
const filters = computed(() => props.page === 'pending' ? { ...applied.value, pendingOnly: true } : applied.value)
const queue = computed(() => ({ ...applied.value, packageStatus: manual.value ? 'PENDING_PICKUP' : 'REFUSED_PENDING_RETURN' }))
const inProgress = computed(() => ({ ...applied.value, packageStatus: 'RETURNING' }))
const searchReturn = computed(() => /^TJ[0-9]{14}$/i.test(applied.value.keyword || ''))
const no = ref('')

function query() {
  errors.value = {}
  const { startDate, endDate } = draft
  if (!!startDate !== !!endDate) errors.value[startDate ? 'endDate' : 'startDate'] = '请同时填写起止日期'
  else if (startDate > endDate) errors.value.endDate = '结束日期不能早于开始日期'
  if ([...draft.keyword.trim()].length > 50) errors.value.keyword = '关键词不能超过50个字符'
  if (Object.keys(errors.value).length) return
  notice.value = ''
  applied.value = { ...draft, keyword: draft.keyword.trim() }
}
function locate() {
  const id = no.value.trim().toUpperCase()
  if (!/^(RK|TJ)[0-9]{14}$/.test(id)) {
    errors.value = { no: '请输入RK或TJ开头的16位编号' }
    return
  }
  errors.value = {}
  open({ no: id, mode: 'correct' })
}
function open(target: Target) {
  notice.value = ''
  selected.value = target
}
</script>

<template>
  <div class="inbound">
    <header class="page-heading panel-heading">
      <h1>{{ titles[page] }}</h1>
      <span v-if="account?.role === 'admin'" class="status-pill">管理员只读</span>
    </header>
    <form v-if="page === 'corrections'" class="panel locator" @submit.prevent="locate">
      <FormField v-model="no" label="入库或退件记录编号" hint="支持RK入库编号和TJ退件编号" :error="errors.no" />
      <button class="quiet">定位记录</button>
    </form>
    <form class="panel parcel-filters" novalidate @submit.prevent="query">
      <div class="parcel-grid">
        <FormField v-model="draft.keyword" label="运单号、收件人或手机号" :error="errors.keyword"
          :hint="page === 'pending' ? undefined : '也可输入完整TJ退件编号'" />
        <template v-if="full">
          <ChoiceField v-model="draft.packageStatus" label="包裹状态" placeholder="全部状态">
            <option v-for="(label, key) in statuses" :key="key" :value="key">{{ label }}</option>
          </ChoiceField>
          <ChoiceField v-model="draft.linkStatus" label="关联状态" placeholder="全部关联状态" :choices="['已关联', '待关联']" />
          <ChoiceField v-model="draft.returnSource" label="退件来源" placeholder="全部来源" :choices="['人工异常', '学生拒收']" />
          <ChoiceField v-model="draft.timeField" label="日期类型" required-choice>
            <option value="arrivedAt">到站时间</option>
            <option value="startedAt">开始退件时间</option>
            <option value="completedAt">退件完成时间（倒序）</option>
          </ChoiceField>
        </template>
        <FormField v-model="draft.startDate" :label="full ? '开始日期' : '到站起始日期'" type="date" :error="errors.startDate" />
        <FormField v-model="draft.endDate" :label="full ? '结束日期' : '到站结束日期'" type="date" :error="errors.endDate" />
        <div class="actions">
          <button type="button" class="quiet" @click="Object.assign(draft, empty); query()">重置</button>
          <button class="primary">查询</button>
        </div>
      </div>
    </form>
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <ParcelList v-if="page === 'returns' && searchReturn" title="退件进度" mode="detail"
      :filters="filters" :revision="revision" @open="open" />
    <template v-else-if="page === 'returns'">
      <div class="parcel-tabs">
        <button :aria-pressed="!manual" @click="manual = false">学生拒收</button>
        <button :aria-pressed="manual" @click="manual = true">人工发起</button>
      </div>
      <ParcelList :title="manual ? '待取件' : '拒收待退件'" mode="start" :filters="queue" :revision="revision" @open="open" />
      <ParcelList title="退件中" mode="finish" :filters="inProgress" :revision="revision" @open="open" />
    </template>
    <ParcelList v-else :title="page === 'pending' ? '待关联清单' : '收件与退件记录'" :filters="filters"
      :mode="page === 'pending' ? 'link' : page === 'corrections' ? 'correct' : 'detail'" :revision="revision" @open="open" />
    <ParcelPanel v-if="selected" :target="selected" @close="selected = undefined" @refresh="notice = $event || ''; revision++" />
  </div>
</template>
