<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { api } from '../api/req001'
import type { Company } from '../types/accounts'
import AppDialog from '../components/AppDialog.vue'
import FormField from '../components/FormField.vue'
import { useAction } from '../composables/useAction'

const companies = ref<Company[]>([])
const editor = ref<{ company?: Company }>()
const companyName = ref('')
const deletion = ref<{ company: Company; token: string }>()
const blocked = ref<Company>()
const list = useAction()
const edit = useAction()
const remove = useAction()
const feedback = ref('')

function load() {
  void list.run(async () => { companies.value = (await api.companies()).items })
}

function openEditor(company?: Company) {
  feedback.value = ''
  edit.clear()
  companyName.value = company?.companyName ?? ''
  editor.value = { company }
}

function save() {
  const selected = editor.value?.company
  void edit.run(async () => {
    const saved = selected
      ? await api.renameCompany(selected.companyId, companyName.value)
      : await api.createCompany(companyName.value)
    if (selected) {
      companies.value = companies.value.map(row => row.companyId === saved.companyId ? saved : row)
    } else {
      companies.value.push(saved)
    }
    editor.value = undefined
    feedback.value = selected ? '公司名称已更新。' : '快递公司已新增。'
  })
}

function check(company: Company) {
  feedback.value = ''
  blocked.value = company
  void remove.run(async () => {
    const { confirmation } = await api.checkDeletion(company.companyId)
    blocked.value = undefined
    deletion.value = { company, token: confirmation }
  })
}

function deleteCompany() {
  const selected = deletion.value
  if (!selected) return
  void remove.run(async () => {
    await api.deleteCompany(selected.company.companyId, selected.token)
    companies.value = companies.value.filter(row => row.companyId !== selected.company.companyId)
    deletion.value = undefined
    feedback.value = '快递公司已删除。'
  })
}

onMounted(load)
</script>

<template>
  <div class="page-heading panel-heading"><h1>快递公司</h1><button class="primary" @click="openEditor()">新增快递公司</button></div>
  <p v-if="feedback" class="notice" role="status">{{ feedback }}</p>
  <section class="panel">
    <p v-if="list.busy.value" role="status">正在读取公司清单…</p>
    <p v-else-if="list.error.value" class="error" role="alert">{{ list.error.value }} <button class="quiet" @click="load">重试</button></p>
    <p v-else-if="!companies.length">暂无快递公司。</p>
    <div v-else class="table-scroll">
      <table>
        <thead><tr><th scope="col">快递公司名称</th><th scope="col">操作</th></tr></thead>
        <tbody>
          <tr v-for="company in companies" :key="company.companyId">
            <td class="company-name">{{ company.companyName }}</td>
            <td class="row-actions">
              <button class="quiet" :aria-label="'修改 ' + company.companyName" @click="openEditor(company)">修改</button>
              <button class="quiet" :aria-label="'删除 ' + company.companyName" :disabled="remove.busy.value" @click="check(company)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
  <AppDialog v-if="editor" :title="editor.company ? '修改快递公司' : '新增快递公司'" drawer :busy="edit.busy.value" @close="editor = undefined">
    <form novalidate @submit.prevent="save">
      <FormField v-model="companyName" label="快递公司名称" :error="edit.fields.value.companyName" hint="去掉首尾空白后为1～50个字符。" focus />
      <p v-if="edit.error.value" class="error" role="alert">{{ edit.error.value }}</p>
      <div class="actions">
        <button class="quiet" type="button" :disabled="edit.busy.value" @click="editor = undefined">取消</button>
        <button class="primary" :disabled="edit.busy.value">{{ edit.busy.value ? '正在保存…' : '保存' }}</button>
      </div>
    </form>
  </AppDialog>

  <AppDialog v-if="blocked" title="核对公司引用" :busy="remove.busy.value" @close="blocked = undefined">
    <p v-if="remove.busy.value" role="status">正在核对{{ blocked.companyName }}的收件和寄件引用…</p>
    <p v-else-if="remove.error.value" class="error" role="alert">{{ remove.error.value }}</p>
    <div class="actions"><button class="quiet" :disabled="remove.busy.value" @click="blocked = undefined">返回清单</button></div>
  </AppDialog>

  <AppDialog v-if="deletion" title="确认删除快递公司" :busy="remove.busy.value" @close="deletion = undefined">
    <p>确认删除{{ deletion.company.companyName }}？</p>
    <p v-if="remove.error.value" class="error" role="alert">{{ remove.error.value }}</p>
    <div class="actions">
      <button class="quiet" autofocus :disabled="remove.busy.value" @click="deletion = undefined">取消</button>
      <button class="primary" :disabled="remove.busy.value" @click="deleteCompany">{{ remove.busy.value ? '正在删除…' : '确认删除' }}</button>
    </div>
  </AppDialog>
</template>
