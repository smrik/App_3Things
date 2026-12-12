<script setup>
import { useData, withBase } from 'vitepress'
import TaskStack from './TaskStack.vue'

const { theme } = useData()
const icons = [
  'M12 6C9 4 5 4 2 5v14c3-1 7-1 10 1 3-2 7-2 10-1V5c-3-1-7-1-10 1Zm0 0v14',
  'M12 2 2 7l10 5 10-5-10-5ZM2 12l10 5 10-5M2 17l10 5 10-5',
  'm7 7-5 5 5 5m10-10 5 5-5 5M14 4l-4 16',
]
</script>

<template>
  <main class="docs-home">
    <section class="intro">
      <div>
        <a class="version" :href="withBase('/android.html')">Android &nbsp; / &nbsp; v1.0.12</a>
        <h1>Documentation</h1>
        <p>Plan your day with up to three priorities. Learn how to use 3 Things, explore its design, or build it yourself.</p>
        <div class="actions">
          <a :href="withBase('/using-3-things.html')">
            Get started
            <svg viewBox="0 0 20 20" aria-hidden="true"><path d="M3 10h14m-6-6 6 6-6 6"/></svg>
          </a>
          <a :href="withBase('/getting-started.html')">
            <svg viewBox="0 0 20 20" aria-hidden="true"><path d="m3 5 5 5-5 5m7 0h7"/></svg>
            Developer setup
          </a>
        </div>
      </div>
      <TaskStack />
    </section>
    <nav class="directory" aria-label="Documentation sections">
      <section v-for="(group, i) of theme.sidebar" :key="group.text">
        <h2>
          <svg viewBox="0 0 24 24" aria-hidden="true"><path :d="icons[i]" /></svg>
          {{ group.text }}
        </h2>
        <ul>
          <li v-for="page of group.items" :key="page.link">
            <a :href="withBase(page.link.endsWith('/') ? page.link : page.link + '.html')">
              {{ page.text }}
              <svg viewBox="0 0 20 20" aria-hidden="true"><path d="m8 5 5 5-5 5"/></svg>
            </a>
          </li>
        </ul>
      </section>
    </nav>
    <footer>
      <span>3 Things &nbsp; / &nbsp; Android</span>
      <a href="https://github.com/smrik/App_3Things/issues">Report an issue
        <svg viewBox="0 0 20 20" aria-hidden="true"><path d="M5 15 15 5M5 5h10v10"/></svg>
      </a>
    </footer>
  </main>
</template>
