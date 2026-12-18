<template>
  <div class="metric" :class="'metric--' + tone">
    <span class="metric__icon" aria-hidden="true">
      <svg viewBox="0 0 24 24" width="21" height="21" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
        <path :d="paths[icon]" />
      </svg>
    </span>
    <span class="metric__label">{{ label }}</span>
    <strong :data-test="testId">{{ value }}</strong>
    <slot />
  </div>
</template>

<script setup>
defineProps({ label: String, value: [Number, String], icon: String, tone: String, testId: String })
const paths = {
  device: 'M3 4h18v13H3zM12 17v4m-5 0h10',
  return: 'M9 5l-6 6 6 6M3 11h12a6 6 0 0 1 6 6v2',
  repair: 'M14 4a6 6 0 0 0-4 8l-7 7 2 2 7-7a6 6 0 0 0 8-7l-4 4-3-3 4-4z',
  stock: 'M3 7l9-5 9 5v10l-9 5-9-5zM3 7l9 5 9-5M12 12v10M8 5l9 5',
  user: 'M16 8a4 4 0 1 1-8 0 4 4 0 1 1 8 0M4 21a8 7 0 0 1 16 0',
  lab: 'M8 3h8M10 3v7L4 20h16l-6-10V3M8 14h8',
}
</script>

<style scoped>
.metric {
  --tone: var(--accent);
  position: relative;
  padding: 20px;
  display: grid;
  gap: 8px;
  align-content: start;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: white;
  box-shadow: var(--shadow-xs);
}
.metric--amber { --tone: #b76409; }
.metric--blue { --tone: #3466c3; }
.metric--red { --tone: #c4433b; }
.metric__icon {
  color: var(--tone);
  background: color-mix(in srgb, var(--tone) 9%, white);
  position: absolute;
  top: 16px;
  right: 16px;
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: 11px;
}
.metric__label { color: var(--ink-2); font-size: 13px; padding-right: 32px; }
strong { font-size: 32px; line-height: 1.15; font-variant-numeric: tabular-nums; }
@media (max-width: 1150px) {
  .metric { padding: 16px; }
  .metric__icon { top: auto; bottom: 14px; right: 12px; width: 29px; height: 29px; }
  .metric__label { padding: 0; }
}
</style>
