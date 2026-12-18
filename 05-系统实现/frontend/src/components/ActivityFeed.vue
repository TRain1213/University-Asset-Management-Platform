<template>
  <article class="feed" :data-test="'feed-' + def.key">
    <header class="feed__head">
      <div class="feed__headline">
        <span class="feed__title">{{ def.title }}</span>
        <span class="feed__hint">{{ def.hint }}</span>
      </div>
      <router-link class="feed__more" :to="def.to" :data-test="'feed-more-' + def.key">全部</router-link>
    </header>

    <div class="feed__body">
      <p v-if="feed.state === 'loading'" class="feed__empty">加载中…</p>
      <p v-else-if="feed.state === 'failed'" class="feed__empty feed__empty--error">
        {{ feed.error }}
        <button class="link" :data-test="'feed-retry-' + def.key" @click="loadFeed">重试</button>
      </p>
      <p v-else-if="!feed.items.length" class="feed__empty" :data-test="'feed-empty-' + def.key">{{ def.empty }}</p>
      <ul v-else class="feed__list">
        <li v-for="row in feed.items" :key="row.id" class="feed__row" :data-test="'feed-row-' + def.key">
          <router-link class="feed__main" :to="row.to" v-text="row.main"></router-link>
          <span class="feed__meta" v-text="row.meta"></span>
          <span class="feed__when" v-text="row.when"></span>
          <span v-if="row.status" class="feed__tag" v-text="row.status"></span>
        </li>
      </ul>
    </div>
  </article>
</template>

<script setup>
import { onMounted, reactive } from 'vue'
import { errorTextOf } from '../api/errors'

const props = defineProps({ def: { type: Object, required: true } })
const feed = reactive({ state: 'idle', items: [], total: 0, error: '' })
onMounted(loadFeed)

async function loadFeed() {
  feed.state = 'loading'
  feed.error = ''
  try {
    const page = await props.def.fetch()
    const rows = (page && page.items) || []
    feed.items = rows.slice(0, 5).map(props.def.row)
    feed.total = (page && page.total) || rows.length
    feed.state = 'ready'
  } catch (error) {
    feed.state = 'failed'
    feed.error = errorTextOf(error)
    feed.items = []
  }
}
</script>

<style scoped>
.feed {
  display: flex;
  flex-direction: column;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  box-shadow: var(--shadow-xs);
  overflow: hidden;
}

.feed__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  background: var(--surface-alt);
  border-bottom: 1px solid var(--line);
}

.feed__headline {
  display: grid;
  gap: 2px;
  min-width: 0;
}

.feed__title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink);
}

.feed__hint {
  font-size: 11.5px;
  color: var(--muted);
}

.feed__more {
  flex: 0 0 auto;
  font-size: 12px;
  font-weight: 500;
  color: var(--accent);
  text-decoration: none;
  padding: 2px 8px;
  border-radius: var(--radius-sm);
  background: var(--accent-soft);
}

.feed__more:hover {
  background: var(--accent-border);
}

.feed__body {
  padding: 4px 0;
}

.feed__empty {
  margin: 0;
  padding: 18px 14px;
  font-size: 12.5px;
  color: var(--muted);
  text-align: center;
}

.feed__empty--error {
  color: var(--err-text);
}

.feed__list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.feed__row {
  display: grid;
  grid-template-columns: minmax(110px, 1fr) minmax(0, 1.5fr) auto auto;
  align-items: center;
  gap: 10px;
  padding: 9px 14px;
  border-bottom: 1px solid var(--line);
  transition: background-color 0.12s ease;
}

.feed__row:last-child {
  border-bottom: 0;
}

.feed__row:hover {
  background: var(--surface-alt);
}

.feed__main {
  font-size: 13px;
  font-weight: 500;
  color: var(--accent);
  text-decoration: none;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.feed__main:hover {
  text-decoration: underline;
}

.feed__meta {
  font-size: 12px;
  color: var(--muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.feed__when {
  font-size: 11.5px;
  color: var(--muted);
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

.feed__tag {
  padding: 1px 8px;
  font-size: 11px;
  font-weight: 500;
  color: var(--ok-text);
  background: var(--ok-bg);
  border: 1px solid var(--ok-border);
  border-radius: 999px;
  white-space: nowrap;
}
.feed {
  box-shadow: none;
}

.feed__head {
  background: var(--surface);
  padding: 12px 16px;
}

.feed__row {
  padding: 10px 16px;
  border-bottom-color: #edf1f5;
}

.feed__more {
  background: transparent;
}

.feed__more:hover {
  background: var(--accent-soft);
}

@media (max-width: 650px) {
  .feed__headline, .feed__row { flex-wrap: wrap; }
  .feed__main { min-width: 100%; }
}
</style>
