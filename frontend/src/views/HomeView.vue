<script setup lang="ts">
import { account } from '../stores/session'
</script>

<template>
  <section v-if="account" class="page-heading home">
    <h1>{{ account.role === 'student' ? '学生首页' : '工作人员工作台' }}</h1>
    <p v-if="account.role === 'student'">我的包裹与自助取件由REQ-003接入。</p>
    <p v-else>收件入库、退件和寄件办理由REQ-002、REQ-004接入。</p>
  </section>
</template>
