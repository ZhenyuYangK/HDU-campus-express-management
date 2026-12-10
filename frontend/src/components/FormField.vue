<script setup lang="ts">
import { useId } from 'vue'

const model = defineModel<string>({ required: true })
defineProps<{
  label: string
  error?: string
  type?: string
  autocomplete?: string
  inputmode?: 'numeric' | 'tel' | 'text'
  hint?: string
  focus?: boolean
}>()
const id = useId()
</script>

<template>
  <div class="field">
    <label :for="id">{{ label }}</label>
    <input
      :id="id"
      v-model="model"
      :type="type || 'text'"
      :autocomplete="autocomplete"
      :inputmode="inputmode"
      :autofocus="focus"
      :aria-invalid="Boolean(error)"
      :aria-describedby="error || hint ? id + '-help' : undefined"
    >
    <span v-if="error || hint" :id="id + '-help'" :class="error ? 'field-error' : 'field-hint'" :role="error ? 'alert' : undefined">
      {{ error || hint }}
    </span>
  </div>
</template>
