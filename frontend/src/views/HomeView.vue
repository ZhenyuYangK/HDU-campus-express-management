<script setup lang="ts">
import { account } from '../stores/session'
</script>

<template>
  <section v-if="account" class="page-heading home">
    <h1>{{ account.role === 'student' ? '学生首页' : '工作人员工作台' }}</h1>
    <nav v-if="account.role === 'student'" class="staff-shortcuts" aria-label="快捷办理">
      <RouterLink to="/student/parcels">我的包裹</RouterLink>
      <RouterLink to="/student/pickup">自助取件 →</RouterLink>
      <RouterLink to="/student/shipments/new">寄件申请</RouterLink>
      <RouterLink to="/student/shipments">我的寄件</RouterLink>
    </nav>
    <nav v-else class="staff-shortcuts" aria-label="快捷办理">
      <RouterLink to="/staff/inbounds">登记新包裹 →</RouterLink>
      <RouterLink to="/staff/pending">处理待关联包裹</RouterLink>
      <RouterLink to="/staff/returns">办理退件</RouterLink>
      <RouterLink to="/staff/records">查找收件与退件记录</RouterLink>
      <RouterLink to="/staff/shipments">寄件办理</RouterLink>
      <RouterLink to="/staff/statistics">查看业务统计</RouterLink>
    </nav>
  </section>
</template>

<style scoped>
.staff-shortcuts { display: flex; flex-wrap: wrap; gap: 8px 24px; margin-top: 20px; }
.staff-shortcuts a { padding: 10px 0; color: var(--focus); text-underline-offset: 5px; }
</style>
