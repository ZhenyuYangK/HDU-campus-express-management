<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api/req001'
import BrandMark from '../components/BrandMark.vue'
import FormField from '../components/FormField.vue'
import { useAction } from '../composables/useAction'
import { home } from '../router'
import { account, sessionNotice } from '../stores/session'

const router = useRouter()
const identifier = ref('')
const password = ref('')
const { busy, error, fields, run } = useAction()

function login() {
  sessionNotice.value = ''
  void run(async () => {
    const current = await api.login(identifier.value, password.value)
    password.value = ''
    account.value = current
    await router.replace(current.mustChangePassword ? '/password' : home[current.role])
  })
}
</script>

<template>
  <main class="login-frame">
    <div class="login-copy">
      <BrandMark />
      <img class="login-illustration" src="/assets/campus-express.svg" alt="校园驿站的包裹分拣与自助取件">
    </div>
    <section class="login-panel">
      <h1>登录校园驿站</h1>
      <form novalidate @submit.prevent="login">
        <FormField v-model="identifier" label="账号或绑定手机号" autocomplete="username" :error="fields.identifier" />
        <FormField v-model="password" label="密码" type="password" autocomplete="current-password" :error="fields.password" />
        <p v-if="error || sessionNotice" class="error" role="alert">{{ error || sessionNotice }}</p>
        <button class="primary full" :disabled="busy">{{ busy ? '正在登录…' : '登录' }}</button>
      </form>
      <p class="login-help">忘记密码？请联系管理员核对身份并重置密码。</p>
    </section>
  </main>
</template>
