<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api/req001'
import AppDialog from '../components/AppDialog.vue'
import FormField from '../components/FormField.vue'
import { useAction } from '../composables/useAction'
import { home } from '../router'
import { account } from '../stores/session'

const router = useRouter()
const oldPassword = ref('')
const newPassword = ref('')
const forced = computed(() => account.value?.mustChangePassword === true)
const { busy, error, fields, notice, run } = useAction()
const hint = '8～20个半角字符，包含英文字母和数字，不含空白。'

function save() {
  void run(async () => {
    const initial = forced.value
    const current = await api.changePassword(newPassword.value, initial ? undefined : oldPassword.value)
    oldPassword.value = ''
    newPassword.value = ''
    account.value = current
    if (initial) await router.replace(home[current.role])
    else notice.value = '密码已修改，其他会话已退出。'
  })
}

function logout() {
  void run(async () => {
    await api.logout()
    account.value = null
    await router.replace('/login')
  })
}
</script>

<template>
  <template v-if="forced">
    <h1>{{ account?.role === 'student' ? '学生首页' : '工作台' }}</h1>
    <AppDialog title="请先修改密码" locked :busy="busy">
      <p>当前账号 {{ account?.accountNo }}</p>
      <form novalidate @submit.prevent="save">
        <FormField v-model="newPassword" label="新密码" type="password" autocomplete="new-password" :hint="hint" :error="fields.newPassword" focus />
        <p v-if="error" class="error" role="alert">{{ error }}</p>
        <div class="actions">
          <button type="button" class="quiet" :disabled="busy" @click="logout">退出登录</button>
          <button class="primary" :disabled="busy">{{ busy ? '正在保存…' : '保存新密码' }}</button>
        </div>
      </form>
    </AppDialog>
  </template>
  <template v-else>
    <div class="page-heading"><h1>修改密码</h1><p>当前账号 {{ account?.accountNo }}</p></div>
    <form class="panel form-panel" novalidate @submit.prevent="save">
      <FormField v-model="oldPassword" label="原密码" type="password" autocomplete="current-password" :error="fields.oldPassword" />
      <FormField v-model="newPassword" label="新密码" type="password" autocomplete="new-password" :hint="hint" :error="fields.newPassword" />
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <p v-if="notice" class="notice" role="status">{{ notice }}</p>
      <div class="actions"><button class="primary" :disabled="busy">{{ busy ? '正在保存…' : '保存新密码' }}</button></div>
    </form>
  </template>
</template>
