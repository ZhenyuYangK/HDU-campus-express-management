<script setup lang="ts">
import { onBeforeUnmount, onMounted, useTemplateRef, watch } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import BrandMark from '../components/BrandMark.vue'
import SidebarHighlight from '../components/SidebarHighlight.vue'
import { account } from '../stores/session'
import { api } from '../api/req001'
import { roleLabels } from '../types/accounts'
import { home } from '../router'
import { useAction } from '../composables/useAction'

const router = useRouter()
const { busy, error, run } = useAction()
const content = useTemplateRef<HTMLElement>('content')
const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)')
const contentDuration = 180
let contentAnimation: Animation | undefined
let lastRouteChange = -Infinity

function stopContentAnimation() {
  contentAnimation?.cancel()
  contentAnimation = undefined
}

watch(() => router.currentRoute.value.path, () => {
  const now = performance.now()
  const interrupted = contentAnimation?.playState === 'running' || now - lastRouteChange < contentDuration
  lastRouteChange = now
  stopContentAnimation()

  // Let rapid navigation show the latest page at full opacity.
  if (interrupted || reducedMotion.matches) return

  contentAnimation = content.value?.animate([
    { transform: 'translateY(6px)', opacity: 0 },
    { transform: 'none', opacity: 1 },
  ], { duration: contentDuration, easing: 'ease-out' })
}, { flush: 'post' })

onMounted(() => reducedMotion.addEventListener('change', stopContentAnimation))
onBeforeUnmount(() => {
  stopContentAnimation()
  reducedMotion.removeEventListener('change', stopContentAnimation)
})

function logout() {
  void run(async () => {
    await api.logout()
    account.value = null
    await router.replace('/login')
  })
}
</script>

<template>
  <a class="skip-link" href="#main">跳至主要内容</a>
  <div v-if="account" class="workbench">
    <aside class="sidebar">
      <BrandMark />
      <nav v-if="!account.mustChangePassword" aria-label="工作台导航">
        <SidebarHighlight :active-path="$route.path" />
        <template v-if="account.role === 'admin'">
          <p class="nav-heading">账号管理</p>
          <RouterLink to="/admin/accounts/create">创建账号</RouterLink>
          <RouterLink to="/admin/accounts/reset">重置密码</RouterLink>
          <RouterLink to="/admin/accounts/phone">变更绑定手机号</RouterLink>
          <p class="nav-heading">基础信息</p>
          <RouterLink to="/admin/reference/companies">快递公司</RouterLink>
          <RouterLink to="/admin/reference/locations">存放位置</RouterLink>
          <p class="nav-heading">收件与退件</p>
          <RouterLink to="/admin/inbounds">记录查询（只读）</RouterLink>
          <p class="nav-heading">寄件与取消</p>
          <RouterLink to="/admin/shipments">寄件查询（只读）</RouterLink>
          <p class="nav-heading">业务统计</p>
          <RouterLink to="/admin/statistics">统计查询</RouterLink>
        </template>
        <template v-else>
          <RouterLink :to="home[account.role]">首页</RouterLink>
          <template v-if="account.role === 'student'">
            <RouterLink to="/student/parcels">我的包裹</RouterLink>
            <RouterLink to="/student/pickup">自助取件</RouterLink>
            <p class="nav-heading">寄件服务</p>
            <RouterLink to="/student/shipments/new">寄件申请</RouterLink>
            <RouterLink to="/student/shipments">我的寄件</RouterLink>
          </template>
          <template v-if="account.role === 'staff'">
            <p class="nav-heading">收件与退件</p>
            <RouterLink to="/staff/inbounds">收件入库</RouterLink>
            <RouterLink to="/staff/pending">待关联补关联</RouterLink>
            <RouterLink to="/staff/returns">退件办理</RouterLink>
            <RouterLink to="/staff/corrections">记录更正</RouterLink>
            <RouterLink to="/staff/records">记录查询</RouterLink>
            <p class="nav-heading">寄件与取消</p>
            <RouterLink to="/staff/shipments">寄件办理</RouterLink>
            <p class="nav-heading">业务统计</p>
            <RouterLink to="/staff/statistics">统计查询</RouterLink>
          </template>
        </template>
        <p class="nav-heading">账号安全</p>
        <RouterLink to="/password">修改密码</RouterLink>
      </nav>
    </aside>
    <div class="workspace">
      <header class="account-bar">
        <span>{{ roleLabels[account.role] }} · {{ account.accountNo }}</span>
        <button v-if="!account.mustChangePassword" class="quiet" type="button" :disabled="busy" @click="logout">退出登录</button>
      </header>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <main id="main" ref="content" class="work-content">
        <RouterView :key="$route.path" />
      </main>
    </div>
  </div>
</template>
