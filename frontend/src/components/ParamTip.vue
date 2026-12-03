<template>
  <span ref="root" class="param-tip">
    <button
      ref="btn"
      type="button"
      class="param-tip__btn"
      :aria-expanded="open"
      :aria-controls="open ? popId : undefined"
      :aria-label="label"
      @mouseenter="onEnter"
      @mouseleave="onLeave"
      @click.stop="onClick"
      @keydown.esc.prevent="close"
    >
      <svg viewBox="0 0 16 16" width="14" height="14" aria-hidden="true">
        <circle cx="8" cy="8" r="6.25" fill="none" stroke="currentColor" stroke-width="1.25" />
        <path d="M8 4.5v4.3" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" />
        <circle cx="8" cy="11.25" r="0.8" fill="currentColor" />
      </svg>
    </button>
  </span>
  <Teleport to="body">
    <div
      v-if="open"
      :id="popId"
      ref="pop"
      class="param-tip__pop"
      role="dialog"
      :aria-label="label"
      :style="popStyle"
      @mouseenter="onEnter"
      @mouseleave="onLeave"
      @keydown.esc.prevent="close"
    >
      <p class="param-tip__text">{{ text }}</p>
      <button type="button" class="param-tip__close" @click.stop="close">关闭</button>
    </div>
  </Teleport>
</template>

<script>
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'

// 同时只展开一条，避免几条说明叠在一起
const hub = { current: null }
let seq = 0

export default {
  props: {
    text: { type: String, required: true },
    label: { type: String, required: true }
  },
  setup() {
    const open = ref(false)
    const pinned = ref(false)
    const popStyle = ref({})
    const root = ref(null)
    const btn = ref(null)
    const pop = ref(null)
    const popId = `param-tip-${++seq}`
    let hideTimer = 0

    const api = {
      close() {
        open.value = false
        pinned.value = false
        if (hub.current === api) hub.current = null
      }
    }

    const place = () => {
      const el = btn.value
      if (!el) return
      const r = el.getBoundingClientRect()
      const width = Math.min(264, window.innerWidth - 24)
      let left = r.left
      if (left + width > window.innerWidth - 12) left = window.innerWidth - 12 - width
      if (left < 12) left = 12
      const spaceBelow = window.innerHeight - r.bottom
      const above = spaceBelow < 168 && r.top > spaceBelow
      popStyle.value = {
        left: `${left}px`,
        width: `${width}px`,
        ...(above
          ? { top: 'auto', bottom: `${window.innerHeight - r.top + 8}px` }
          : { top: `${r.bottom + 8}px`, bottom: 'auto' })
      }
    }

    const show = () => {
      window.clearTimeout(hideTimer)
      if (hub.current && hub.current !== api) hub.current.close()
      hub.current = api
      open.value = true
      nextTick(place)
    }

    const onEnter = () => show()

    const onLeave = () => {
      if (pinned.value) return
      hideTimer = window.setTimeout(() => {
        if (!pinned.value) api.close()
      }, 180)
    }

    const onClick = () => {
      window.clearTimeout(hideTimer)
      if (open.value && pinned.value) api.close()
      else {
        pinned.value = true
        show()
      }
    }

    const onDoc = (event) => {
      if (!open.value) return
      const t = event.target
      if (root.value?.contains(t) || pop.value?.contains(t)) return
      api.close()
    }

    const onMove = () => { if (open.value) place() }

    onMounted(() => {
      document.addEventListener('pointerdown', onDoc, true)
      window.addEventListener('resize', onMove)
      window.addEventListener('scroll', onMove, true)
    })
    onBeforeUnmount(() => {
      window.clearTimeout(hideTimer)
      document.removeEventListener('pointerdown', onDoc, true)
      window.removeEventListener('resize', onMove)
      window.removeEventListener('scroll', onMove, true)
      if (hub.current === api) hub.current = null
    })

    return { open, pinned, popStyle, root, btn, pop, popId, onEnter, onLeave, onClick, close: api.close }
  }
}
</script>

<style scoped>
.param-tip { position: relative; display: inline-flex; vertical-align: middle; }
.param-tip__btn {
  display: inline-grid; place-items: center; width: 1.5rem; height: 1.5rem; margin-left: 0.3rem;
  padding: 0; border-radius: var(--radius-full); border: 1px solid var(--border-strong);
  background: var(--bg); color: var(--accent-text); cursor: pointer;
}
.param-tip__btn:hover,
.param-tip__btn[aria-expanded="true"] { background: var(--accent-soft); border-color: var(--accent); }
</style>

<style>
.param-tip__pop {
  position: fixed; z-index: 40; padding: var(--space-3);
  background: var(--bg); color: var(--text); border: 1px solid var(--border);
  border-radius: var(--radius-md); box-shadow: var(--shadow-3);
  font: var(--weight-regular) var(--text-sm)/var(--leading-snug) var(--font-sans);
  letter-spacing: normal; text-transform: none;
}
.param-tip__text { margin: 0; }
.param-tip__close {
  display: inline-block; margin-top: var(--space-2); padding: 0; border: 0; background: transparent;
  color: var(--accent-text); font: inherit; font-size: var(--text-xs); cursor: pointer;
}
.param-tip__close:hover { text-decoration: underline; }
</style>
