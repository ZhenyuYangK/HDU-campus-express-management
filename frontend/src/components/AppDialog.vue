<script setup lang="ts">
import { onMounted, ref } from 'vue'

const props = defineProps<{ title: string; drawer?: boolean; locked?: boolean; busy?: boolean }>()
const emit = defineEmits<{ close: [] }>()
const dialog = ref<HTMLDialogElement | null>(null)

onMounted(() => dialog.value?.showModal())

function cancel(event: Event) {
  event.preventDefault()
  if (!props.locked && !props.busy) emit('close')
}
</script>

<template>
  <dialog ref="dialog" :class="{ drawer }" :aria-label="title" @cancel="cancel">
    <header class="panel-heading">
      <h2>{{ title }}</h2>
      <button v-if="drawer && !locked" type="button" class="quiet" :disabled="busy" @click="emit('close')">关闭</button>
    </header>
    <slot />
  </dialog>
</template>
