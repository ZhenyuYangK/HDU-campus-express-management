<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { api } from '../api/req001'
import type { AccountPage, Identity } from '../types/accounts'
import { roleLabels } from '../types/accounts'
import FormField from '../components/FormField.vue'
import { useAction } from '../composables/useAction'

const props = defineProps<{ mode: 'reset' | 'phone' }>()
const reset = computed(() => props.mode === 'reset')
const title = computed(() => reset.value ? '重置密码' : '变更绑定手机号')
const list = ref<AccountPage>()
const requestedPage = ref(1)
const selected = ref('')
const identity = ref<Identity>()
const confirmed = ref(false)
const value = ref('')
const listAction = useAction()
const selectionAction = useAction()
const { busy, error, fields, notice, clear, run } = useAction()

function load(page: number) {
  requestedPage.value = page
  void listAction.run(async () => { list.value = await api.accounts(page) })
}

function selectTarget(id: string) {
  selected.value = id
  identity.value = undefined
  confirmed.value = false
  value.value = ''
  clear()
  void selectionAction.run(async () => { identity.value = await api.identity(id) })
}

function save() {
  const current = identity.value
  if (!current || !confirmed.value) return
  void run(async () => {
    const { accountId, ...snapshot } = current
    const proof = { ...snapshot, confirmed: confirmed.value }
    if (reset.value) {
      await api.reset(accountId, proof, value.value)
      notice.value = '密码已重置，目标账号的全部会话已失效。'
    } else {
      await api.changePhone(accountId, proof, value.value)
      identity.value = { ...current, boundPhone: value.value }
      load(list.value?.page ?? 1)
      notice.value = '绑定手机号已更新。'
    }
    confirmed.value = false
    value.value = ''
  })
}

onMounted(() => load(1))
</script>

<template>
  <div class="page-heading"><h1>{{ title }}</h1></div>
  <div class="identity-grid">
    <section class="panel">
      <h2>选择目标账号</h2>
      <p v-if="listAction.busy.value" role="status">正在读取账号…</p>
      <p v-else-if="listAction.error.value" class="error" role="alert">
        {{ listAction.error.value }} <button class="quiet" @click="load(requestedPage)">重试</button>
      </p>
      <p v-else-if="!list?.items.length">暂无账号。</p>
      <div v-else class="table-scroll">
        <table>
          <thead><tr><th scope="col">账号</th><th scope="col">姓名</th><th scope="col">角色</th><th scope="col">操作</th></tr></thead>
          <tbody>
            <tr v-for="row in list.items" :key="row.accountId" :class="{ selected: selected === row.accountId }">
              <td>{{ row.accountNo }}</td><td>{{ row.accountName }}</td><td>{{ roleLabels[row.role] }}</td>
              <td><button class="quiet" :aria-label="'选择 ' + row.accountNo" :aria-pressed="selected === row.accountId"
                :disabled="busy || selectionAction.busy.value" @click="selectTarget(row.accountId)">选择</button></td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-if="list && list.total > list.size" class="actions">
        <button class="quiet" :disabled="list.page === 1 || listAction.busy.value" @click="load(list.page - 1)">上一页</button>
        <span>第{{ list.page }}页</span>
        <button class="quiet" :disabled="list.page * list.size >= list.total || listAction.busy.value" @click="load(list.page + 1)">下一页</button>
      </div>
    </section>

    <section class="panel">
      <h2>身份核对</h2>
      <p v-if="selectionAction.busy.value" role="status">正在读取身份资料…</p>
      <p v-else-if="selectionAction.error.value" class="error" role="alert">
        {{ selectionAction.error.value }} <button class="quiet" @click="selectTarget(selected)">重试</button>
      </p>
      <p v-else-if="!identity">请先选择目标账号。</p>
      <form v-else novalidate @submit.prevent="save">
        <dl class="identity-details">
          <div><dt>账号</dt><dd>{{ identity.accountNo }}</dd></div>
          <div><dt>账号姓名</dt><dd>{{ identity.accountName }}</dd></div>
          <div><dt>当前绑定手机号</dt><dd>{{ identity.boundPhone }}</dd></div>
        </dl>
        <label class="check"><input v-model="confirmed" type="checkbox"> 已完成线下身份核对</label>
        <p v-if="fields.identity" class="error" role="alert">
          {{ fields.identity }} <button type="button" class="quiet" @click="selectTarget(selected)">刷新身份资料</button>
        </p>
        <FormField v-if="reset" v-model="value" label="临时密码" type="password" autocomplete="new-password"
          :error="fields.temporaryPassword" hint="8～20个半角字符，包含英文字母和数字，不含空白。" />
        <FormField v-else v-model="value" label="新绑定手机号" inputmode="tel" :error="fields.newPhone" />
        <p v-if="error" class="error" role="alert">{{ error }}</p>
        <p v-if="notice" class="notice" role="status">{{ notice }}</p>
        <div class="actions">
          <button class="primary" :disabled="busy || !confirmed || Boolean(fields.identity)">{{ busy ? '正在保存…' : title }}</button>
        </div>
      </form>
    </section>
  </div>
</template>
