<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { api } from '../api/req001'
import { useAction } from '../composables/useAction'

const locations = ref<string[]>([])
const zones = computed(() => {
  const groups = new Map<string, string[]>()
  for (const code of locations.value) {
    const zone = code[0]
    if (!groups.has(zone)) groups.set(zone, [])
    groups.get(zone)?.push(code)
  }
  return groups
})
const { busy, error, run } = useAction()

function load() {
  void run(async () => { locations.value = (await api.locations()).items })
}

onMounted(load)
</script>

<template>
  <div class="page-heading">
    <h1>存放位置</h1>
    <p v-if="locations.length">{{ zones.size }}个区 · {{ locations.length }}个固定层位</p>
  </div>
  <p v-if="busy" role="status">正在读取固定层位…</p>
  <p v-else-if="error" class="error" role="alert">{{ error }} <button class="quiet" @click="load">重试</button></p>
  <p v-else-if="!locations.length">暂无存放位置。</p>
  <div v-else class="zone-grid">
    <section v-for="[zone, shelves] in zones" :key="zone" class="panel zone">
      <h2>{{ zone }}区</h2>
      <ul><li v-for="shelf in shelves" :key="shelf">{{ shelf }}</li></ul>
    </section>
  </div>
</template>
