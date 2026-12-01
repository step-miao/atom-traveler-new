<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import springImage from '../assets/spring_1.png'
import summerImage from '../assets/summer_1.png'
import autumnImage from '../assets/autumn_1.png'
import winterImage from '../assets/winter_1.png'
import TravelTimeBanner from '../components/TravelTimeBanner.vue'

const seasonalImages = { spring: springImage, summer: summerImage, autumn: autumnImage, winter: winterImage }

const userInput = ref('')
const messages = ref([])
const pending = ref(false)
const nearBottom = ref(true)
const transcript = ref(null)
const composer = ref(null)
const landscapeClock = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'Asia/Shanghai', month: 'numeric', hour: 'numeric', hourCycle: 'h23'
})
const landscape = ref(getLandscape())
let landscapeTimer
const suggestions = [
  { icon: '⛰️', title: '川西风光', prompt: '帮我规划一条从成都出发的川西三日游路线。' },
  { icon: '🥢', title: '成都寻味', prompt: '推荐一条成都一日美食路线，兼顾地道小吃和交通。' },
  { icon: '🧭', title: '周末轻旅行', prompt: '推荐几个成都周边适合周末放松、公共交通方便的景点。' }
]
let activeRequest

function getLandscape(now = new Date()) {
  const parts = landscapeClock.formatToParts(now)
  const month = Number(parts.find(part => part.type === 'month').value)
  const hour = Number(parts.find(part => part.type === 'hour').value)
  return {
    season: month >= 3 && month <= 5 ? 'spring' : month >= 6 && month <= 8 ? 'summer' : month >= 9 && month <= 11 ? 'autumn' : 'winter',
    period: hour >= 6 && hour < 10 ? 'morning' : hour >= 10 && hour < 17 ? 'day' : hour >= 17 && hour < 20 ? 'dusk' : 'night'
  }
}

function trackScroll() {
  const panel = transcript.value
  nearBottom.value = !panel || panel.scrollHeight - panel.scrollTop - panel.clientHeight < 64
}

async function scrollToLatest(behavior = 'instant') {
  await nextTick()
  const panel = transcript.value
  panel?.scrollTo({ top: panel.scrollHeight, behavior })
  trackScroll()
}

function resizeComposer() {
  const input = composer.value
  if (!input) return
  input.style.height = 'auto'
  input.style.height = `${Math.min(input.scrollHeight, 144)}px`
}

async function useSuggestion(prompt) {
  userInput.value = prompt
  await nextTick()
  resizeComposer()
  composer.value?.focus()
}

function handleComposerKey(event) {
  if (event.key !== 'Enter' || event.shiftKey || event.isComposing || event.keyCode === 229) return
  event.preventDefault()
  sendMessage()
}

async function sendMessage() {
  const text = userInput.value.trim()
  if (!text || pending.value) return

  const controller = new AbortController()
  activeRequest = controller
  messages.value.push({ role: 'user', content: text })
  userInput.value = ''
  pending.value = true
  nextTick(resizeComposer)
  scrollToLatest()

  try {
    const response = await fetch('/api/travel-ai', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ message: text }),
      signal: controller.signal
    })
    const data = await response.json()
    if (typeof data.reply !== 'string' || !data.reply.trim()) throw new Error('Empty reply')
    if (!controller.signal.aborted) messages.value.push({ role: 'ai', content: data.reply })
  } catch {
    if (!controller.signal.aborted) {
      messages.value.push({ role: 'ai', content: '旅行家暂时离线了，请稍后再试。' })
    }
  } finally {
    if (activeRequest === controller) {
      const follow = nearBottom.value
      pending.value = false
      activeRequest = undefined
      if (follow) scrollToLatest()
      else nextTick(trackScroll)
    }
  }
}

function stopReply() {
  activeRequest?.abort()
}

onMounted(() => {
  landscapeTimer = window.setInterval(() => { landscape.value = getLandscape() }, 15000)
})

onBeforeUnmount(() => {
  window.clearInterval(landscapeTimer)
  activeRequest?.abort()
})
</script>

<template>
  <div class="travel-ai">
    <header class="chat-header">
      <div class="brand">
        <span class="brand-icon" aria-hidden="true">🎒</span>
        <h1>原子旅行家</h1>
      </div>
      <router-link to="/travel" class="back-link">← 返回旅游模式</router-link>
    </header>

    <TravelTimeBanner />

    <main class="chat-main">
      <div :class="['landscape', landscape.period]" aria-hidden="true">
        <img
          v-for="side in ['west', 'east']"
          :key="side"
          :class="side"
          :src="seasonalImages[landscape.season]"
          alt=""
          decoding="async"
        />
      </div>
      <div ref="transcript" class="transcript" @scroll.passive="trackScroll">
        <div v-if="!messages.length" class="welcome">
          <span class="welcome-icon" aria-hidden="true">🎒</span>
          <span class="welcome-label">四川旅行指南</span>
          <h2>今天想去哪里旅行？</h2>
          <p>问我四川景点、行程路线，或让我帮你估算旅行预算。</p>
          <div class="suggestions" aria-label="旅行问题示例">
            <button v-for="suggestion in suggestions" :key="suggestion.title" type="button" @click="useSuggestion(suggestion.prompt)">
              <span aria-hidden="true">{{ suggestion.icon }}</span>
              {{ suggestion.title }}
            </button>
          </div>
        </div>
        <div v-else class="chat-column message-list" role="log" aria-label="旅游对话">
          <article v-for="(message, index) in messages" :key="index" :class="['message', message.role]">
            <span class="sr-only">{{ message.role === 'user' ? '你：' : '原子旅行家：' }}</span>
            <span v-if="message.role === 'ai'" class="brand-icon" aria-hidden="true">🎒</span>
            <p>{{ message.content }}</p>
          </article>
          <div v-if="pending" class="message ai pending" role="status">
            <span class="brand-icon" aria-hidden="true">🎒</span>
            <p>正在准备回复…</p>
          </div>
        </div>
      </div>
      <button v-if="!nearBottom" class="jump-button" type="button" aria-label="回到最新消息" title="回到最新消息" @click="scrollToLatest()">↓</button>
    </main>

    <footer class="chat-footer">
      <form class="chat-column composer" @submit.prevent="sendMessage">
        <textarea
          ref="composer"
          v-model="userInput"
          rows="1"
          aria-label="输入旅行问题"
          placeholder="问问原子旅行家…"
          @input="resizeComposer"
          @keydown="handleComposerKey"
        ></textarea>
        <button v-if="pending" class="send-button" type="button" aria-label="停止回复" title="停止回复" @click="stopReply">▪</button>
        <button v-else class="send-button" type="submit" :disabled="!userInput.trim()" aria-label="发送消息" title="发送消息">↑</button>
      </form>
    </footer>
  </div>
</template>

<style scoped>
.travel-ai {
  --chat-width: 760px;
  --muted: #52655b;
  --forest: #214e3d;
  --line: #d8e5dc;
  display: grid;
  grid-template-rows: auto auto minmax(0, 1fr) auto;
  height: 100vh;
  height: 100dvh;
  overflow: hidden;
  background: #f8faf6;
  color: #20372c;
}

.chat-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px clamp(12px, 3vw, 28px);
  border-bottom: 1px solid var(--line);
  background: #edf5ef;
}

.brand,
.brand-icon {
  display: flex;
  align-items: center;
}

.brand {
  gap: 10px;
}

.brand h1 {
  font-size: 17px;
  font-weight: 650;
}

.brand-icon,
.welcome-icon {
  display: grid;
  place-items: center;
  flex: none;
  width: 34px;
  height: 34px;
  border-radius: 50%;
  background: #dcece2;
}

.back-link {
  padding: 8px 10px;
  border-radius: 10px;
  color: var(--muted);
  font-size: 14px;
  text-decoration: none;
}

.back-link:hover,
.jump-button:hover {
  background: #e2efe6;
}


.chat-main {
  position: relative;
  min-height: 0;
}

.landscape {
  position: absolute;
  inset: 0;
  z-index: 1;
  pointer-events: none;
}

.landscape img {
  position: absolute;
  top: 50%;
  width: min(260px, calc((100% - var(--chat-width)) / 2 - clamp(12px, 3vw, 48px) - 18px));
  height: min(500px, 88%);
  transform: translateY(-50%);
  object-fit: cover;
  border-radius: clamp(16px, 2vw, 28px);
  box-shadow: 0 10px 28px #214e3d22;
}

.landscape .west {
  left: clamp(12px, 3vw, 48px);
  object-position: left center;
}

.landscape .east {
  right: clamp(12px, 3vw, 48px);
  object-position: right center;
}

.landscape.morning img { filter: sepia(.12); }
.landscape.dusk img { filter: sepia(.2) brightness(.88); }
.landscape.night img { filter: brightness(.65) saturate(.8); }

@media (max-width: 1050px) {
  .landscape { display: none; }
}

.transcript {
  height: 100%;
  overflow-y: auto;
  overscroll-behavior-y: contain;
  scrollbar-gutter: stable both-edges;
}

.chat-column {
  width: min(calc(100% - 32px), var(--chat-width));
  margin-inline: auto;
}

.welcome {
  display: grid;
  min-height: 100%;
  align-content: center;
  justify-items: center;
  gap: 14px;
  padding: 24px 16px;
  text-align: center;
  background:
    radial-gradient(ellipse at 18% 12%, #dbece0, transparent 55%),
    radial-gradient(ellipse at 87% 78%, #f5ecd8, transparent 55%);
}

.welcome-icon {
  width: 66px;
  height: 66px;
  font-size: 32px;
  background: #e5f0e7;
  box-shadow: 0 0 0 6px #ffffff80, 0 9px 24px #214e3d22;
}

.welcome-label {
  margin-top: 6px;
  color: var(--forest);
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.16em;
}

.suggestions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 8px;
  margin-top: 8px;
}

.suggestions button {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 9px 13px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: #ffffffd9;
  color: var(--forest);
  font: inherit;
  font-size: 14px;
  cursor: pointer;
}

.suggestions button:hover {
  border-color: #769a86;
  background: #edf5ef;
}

.welcome h2 {
  font-size: clamp(24px, 4vw, 34px);
  font-weight: 650;
}

.welcome p,
.pending {
  color: var(--muted);
}

.message-list {
  display: grid;
  gap: 24px;
  padding-block: 30px 56px;
}

.message {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  min-width: 0;
  line-height: 1.75;
  font-size: 16px;
}

.message p {
  min-width: 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.message.ai p {
  padding-block: 3px;
}

.message.user {
  justify-self: end;
  max-width: 82%;
  padding: 9px 16px;
  border-radius: 22px;
  background: #e0eee4;
}

.jump-button,
.send-button {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  flex: none;
  border-radius: 50%;
  font: 700 22px/1 system-ui, sans-serif;
  cursor: pointer;
}

.jump-button {
  position: absolute;
  bottom: 8px;
  left: 50%;
  transform: translateX(-50%);
  border: 1px solid var(--line);
  background: #fff;
  color: var(--forest);
  box-shadow: 0 2px 8px #0001;
}

.chat-footer {
  padding: 6px 0 max(8px, env(safe-area-inset-bottom));
  background: #f8faf6;
}

.composer {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  padding: 9px 10px 9px 17px;
  border: 1px solid var(--line);
  border-radius: 26px;
  background: #fff;
  box-shadow: 0 4px 16px #214e3d12;
}

.composer:focus-within {
  border-color: #638c76;
}

.composer textarea {
  flex: 1;
  min-width: 0;
  min-height: 36px;
  max-height: 144px;
  padding: 7px 0;
  resize: none;
  border: 0;
  outline: none;
  background: transparent;
  color: inherit;
  font: inherit;
  line-height: 22px;
}

.send-button {
  border: 0;
  background: var(--forest);
  color: #fff;
}

.send-button:disabled {
  background: #e8efe9;
  color: var(--muted);
  cursor: default;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
}
</style>
