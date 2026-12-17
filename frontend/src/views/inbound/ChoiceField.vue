<script setup lang="ts">
import { useId } from 'vue'

const model = defineModel<string>({ required: true })
defineProps<{ label: string; error?: string; choices?: string[]; locations?: string[]; placeholder?: string; requiredChoice?: boolean }>()
const id = useId()
</script>

<template>
  <div class="field">
    <label :for="id">{{ label }}</label>
    <select :id="id" v-model="model" :aria-invalid="!!error" :aria-describedby="error ? id + '-error' : undefined">
      <option v-if="!requiredChoice" value="">{{ placeholder || '请选择' }}</option>
      <template v-if="locations">
        <optgroup v-for="zone in new Set(locations.map(x => x[0]))" :key="zone" :label="zone + '区'">
          <option v-for="loc in locations.filter(x => x[0] === zone)" :key="loc">{{ loc }}</option>
        </optgroup>
      </template>
      <option v-for="item in choices" :key="item">{{ item }}</option>
      <slot />
    </select>
    <span v-if="error" :id="id + '-error'" class="field-error" role="alert">{{ error }}</span>
  </div>
</template>
