<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'

const props = defineProps<{ title: string; drawer?: boolean; locked?: boolean; busy?: boolean; dismissBackdrop?: boolean }>()
const emit = defineEmits<{ close: [] }>()
const dialog = ref<HTMLDialogElement | null>(null)

onMounted(() => dialog.value?.showModal())
onBeforeUnmount(() => dialog.value?.close())

function backdrop(event: MouseEvent) {
  if (!props.dismissBackdrop || !dialog.value) return
  const rect = dialog.value.getBoundingClientRect()
  if (event.clientX < rect.left || event.clientX > rect.right || event.clientY < rect.top || event.clientY > rect.bottom) {
    cancel(event)
  }
}

function cancel(event: Event) {
  event.preventDefault()
  if (!props.locked && !props.busy) emit('close')
}
</script>

<template>
  <dialog ref="dialog" :class="{ drawer }" :aria-label="title" @cancel="cancel" @click.self="backdrop">
    <header class="panel-heading">
      <h2>{{ title }}</h2>
      <button v-if="drawer && !locked" type="button" class="quiet" :disabled="busy" @click="emit('close')">关闭</button>
    </header>
    <slot />
  </dialog>
</template>
