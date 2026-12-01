<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'

const clock = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'Asia/Shanghai', hour: 'numeric', hourCycle: 'h23'
})

function currentPeriod() {
  const hour = Number(clock.format(new Date()))
  if (hour >= 6 && hour < 10) return 'morning'
  if (hour >= 10 && hour < 17) return 'day'
  if (hour >= 17 && hour < 20) return 'dusk'
  return 'night'
}

const period = ref(currentPeriod())
let timer

onMounted(() => {
  timer = window.setInterval(() => { period.value = currentPeriod() }, 15000)
})
onBeforeUnmount(() => window.clearInterval(timer))
</script>

<template>
    <div :class="['time-banner', period]" aria-hidden="true">
      <svg viewBox="0 0 1200 160" preserveAspectRatio="xMidYMid slice" focusable="false">
        <path class="sky-streak" d="M0 32Q300 8 620 38T1200 20v13Q900 65 600 48T0 47ZM0 69Q350 53 620 79T1200 61v10Q920 102 610 86T0 80Z" />
        <g v-if="period === 'night'" class="daylight">
          <path d="M795 23a22 22 0 1 0 23 31 19 19 0 0 1-23-31Z" />
          <circle cx="680" cy="28" r="2" /><circle cx="738" cy="49" r="2" /><circle cx="868" cy="31" r="2" />
        </g>
        <circle v-else class="daylight" cx="800" :cy="period === 'day' ? 40 : 95" :r="period === 'day' ? 22 : 40" />
        <path class="far-hills" d="M0 118 124 70l76 32 130-64 112 61 124-47 101 60 119-29 102 30 156-58 156 52v53H0Z" />
        <path class="near-hills" d="M0 125q120-14 228 0t223 4q168 12 260-5t230 7q122-25 259-11v40H0Z" />
        <path class="tree-silhouette" d="M138 144v-18h-28l19-22h-14l26-35 26 35h-14l19 22h-28v18Zm896 2v-20h-33l23-26h-17l30-41 30 41h-17l23 26h-33v20Zm-58 0v-12h-16l19-27 19 27h-16v12Z" />
      </svg>
    </div>
</template>

<style scoped>
.time-banner {
  --sky-top: #ee976d;
  --sky-bottom: #ffe3a1;
  --sun: #fff1b9;
  --far: #bd7779;
  --near: #774152;
  --trees: #48263c;
  height: clamp(52px, 12dvh, 130px);
  overflow: hidden;
  background: linear-gradient(var(--sky-top), var(--sky-bottom));
}

.time-banner.day { --sky-top: #80bada; --sky-bottom: #e4f3ec; --far: #7ba7a0; --near: #4c8275; --trees: #285b50; }
.time-banner.dusk { --sky-top: #db655e; --sky-bottom: #ffbc70; --sun: #ffcf84; --far: #ab5965; --near: #673849; --trees: #392339; }
.time-banner.night { --sky-top: #1e294a; --sky-bottom: #526383; --sun: #fff3cf; --far: #45536f; --near: #2d3956; --trees: #19243b; }
.time-banner svg { display: block; width: 100%; height: 100%; }
.sky-streak { fill: #ffffff38; }
.daylight { fill: var(--sun); }
.far-hills { fill: var(--far); }
.near-hills { fill: var(--near); }
.tree-silhouette { fill: var(--trees); }
</style>
