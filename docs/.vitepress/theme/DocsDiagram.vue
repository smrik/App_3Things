<script setup>
import { ref } from 'vue'

defineProps({ src: String })
const expanded = ref(false)
</script>

<template>
  <figure class="diagram">
    <button type="button" :aria-pressed="expanded" @click="expanded = !expanded">
      {{ expanded ? 'Fit to page' : 'Enlarge diagram' }}
    </button>
    <div tabindex="0" :class="{ expanded }">
      <img :src="src" alt="Flow diagram for the steps in this section" />
    </div>
  </figure>
</template>

<style scoped>
.diagram { margin: 20px 0; background: var(--paper); border-radius: 2px; }
.diagram button {
  display: block; margin-left: auto; padding: 10px 14px;
  font: 12px var(--vp-font-family-mono); color: var(--secondary);
}
.diagram button:hover { text-decoration: underline; }
.diagram div { overflow: auto; }
.diagram img { margin: auto; }
.diagram .expanded img { width: max(150%, 680px); max-width: none; }
.dark .diagram img { filter: invert(1); }
</style>
