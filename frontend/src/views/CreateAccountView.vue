<script setup lang="ts">
import { reactive } from 'vue'
import { api } from '../api/req001'
import FormField from '../components/FormField.vue'
import { useAction } from '../composables/useAction'
import { roleLabels, type Role } from '../types/accounts'

const emptyForm = () => ({ accountNo: '', accountName: '', boundPhone: '', role: 'student' as Role, initialPassword: '' })
const form = reactive(emptyForm())
const { busy, error, fields, notice, run } = useAction()
const formats = {
  student: '8位学号，保留前导零。',
  staff: '小写staff加3位数字。',
  admin: '小写admin加3位数字。',
}

function createAccount() {
  void run(async () => {
    const created = await api.createAccount(form)
    Object.assign(form, emptyForm())
    notice.value = `账号 ${created.accountNo} 已创建，首次登录须修改密码。`
  })
}
</script>

<template>
  <div class="page-heading"><h1>创建账号</h1></div>
  <form class="panel form-panel" novalidate @submit.prevent="createAccount">
    <div class="field">
      <label for="role">固定角色</label>
      <select id="role" v-model="form.role">
        <option v-for="(label, value) in roleLabels" :key="value" :value="value">{{ label }}</option>
      </select>
      <span v-if="fields.role" class="field-error" role="alert">{{ fields.role }}</span>
    </div>
    <FormField v-model="form.accountNo" label="账号" :hint="formats[form.role]" :error="fields.accountNo" />
    <FormField v-model="form.accountName" label="账号姓名" :error="fields.accountName" />
    <FormField v-model="form.boundPhone" label="绑定手机号" inputmode="tel" :error="fields.boundPhone" />
    <FormField v-model="form.initialPassword" label="初始密码" type="password" autocomplete="new-password" :error="fields.initialPassword"
      hint="8～20个半角字符，包含英文字母和数字，不含空白。" />
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <div class="actions"><button class="primary" :disabled="busy">{{ busy ? '正在创建…' : '创建账号' }}</button></div>
  </form>
</template>
