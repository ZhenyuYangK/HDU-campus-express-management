<script setup lang="ts">
import { onBeforeUnmount, onMounted, useTemplateRef, watch } from 'vue'

const props = defineProps<{ activePath: string }>()
const highlight = useTemplateRef<HTMLElement>('highlight')
const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)')

interface Bounds {
  x: number
  y: number
  width: number
  height: number
}

let destination: Bounds | undefined
let animation: Animation | undefined
let resizeObserver: ResizeObserver | undefined

function boundsWithin(element: HTMLElement, origin: DOMRect): Bounds {
  const { left, top, width, height } = element.getBoundingClientRect()
  return { x: left - origin.left, y: top - origin.top, width, height }
}

function styleFor({ x, y, width, height }: Bounds) {
  return {
    transform: `translate(${x}px, ${y}px)`,
    width: `${width}px`,
    height: `${height}px`,
  }
}

function motionFrames(start: Bounds, end: Bounds, startRadius: string): Keyframe[] {
  const startCenter = start.y + start.height / 2
  const endCenter = end.y + end.height / 2
  const travel = endCenter - startCenter
  const maxStretch = 8
  const stretch = Math.min(maxStretch, Math.abs(travel) * 0.22)
  const launchStretch = Math.min(stretch, Math.max(0, end.height + maxStretch - start.height))
  const mix = (from: number, to: number, progress: number) => from + (to - from) * progress

  function frame(progress: number, center: number, height: number, offset: number, easing: string): Keyframe {
    return {
      ...styleFor({
        x: mix(start.x, end.x, progress),
        y: center - height / 2,
        width: mix(start.width, end.width, progress),
        height,
      }),
      offset,
      easing,
    }
  }

  return [
    // Hold the trailing edge as the leading edge starts moving.
    { ...styleFor(start), borderRadius: startRadius, offset: 0, easing: 'cubic-bezier(.4, 0, .8, .6)' },
    {
      ...frame(.05, startCenter + Math.sign(travel) * stretch / 2, start.height + launchStretch,
        .12, 'cubic-bezier(.35, .1, .65, 1)'),
      borderRadius: 'calc(var(--nav-radius) + 1px)',
    },
    {
      ...frame(.68, mix(startCenter, endCenter, .68), mix(start.height, end.height, .68) + stretch * .32,
        .50, 'cubic-bezier(.2, .5, .4, 1)'),
      borderRadius: 'var(--nav-radius)',
    },
    { ...styleFor(end), borderRadius: 'var(--nav-radius)', offset: .68, easing: 'ease-out' },
    { ...frame(1, endCenter, end.height - 3, .77, 'ease-in-out'), borderRadius: 'calc(var(--nav-radius) - 1px)' },
    { ...frame(1, endCenter, end.height + 1.5, .88, 'ease-out'), borderRadius: 'calc(var(--nav-radius) + .5px)' },
    { ...styleFor(end), borderRadius: 'var(--nav-radius)', offset: 1 },
  ]
}

function stopAnimation() {
  animation?.cancel()
  animation = undefined
}

function updateHighlight(animate = false) {
  const element = highlight.value
  const nav = element?.parentElement
  if (!element || !nav) return

  const target = nav.querySelector<HTMLElement>('a[aria-current="page"]')
  if (!target) {
    stopAnimation()
    destination = undefined
    element.hidden = true
    return
  }

  const origin = nav.getBoundingClientRect()
  const end = boundsWithin(target, origin)
  if (destination?.x === end.x && destination.y === end.y
    && destination.width === end.width && destination.height === end.height) return

  // Read the rendered bounds before cancelling so interrupted motion starts here.
  const frames = destination && animate && !reducedMotion.matches
    ? motionFrames(boundsWithin(element, origin), end, getComputedStyle(element).borderRadius)
    : undefined
  stopAnimation()
  destination = end
  Object.assign(element.style, styleFor(end))
  element.hidden = false
  if (frames) animation = element.animate(frames, { duration: 350 })
}

watch(() => props.activePath, () => updateHighlight(true), { flush: 'post' })

onMounted(() => {
  updateHighlight()
  const nav = highlight.value?.parentElement
  if (!nav) return

  resizeObserver = new ResizeObserver(() => updateHighlight())
  resizeObserver.observe(nav)
  for (const link of nav.querySelectorAll('a')) resizeObserver.observe(link)
  reducedMotion.addEventListener('change', stopAnimation)
})

onBeforeUnmount(() => {
  stopAnimation()
  resizeObserver?.disconnect()
  reducedMotion.removeEventListener('change', stopAnimation)
})
</script>

<template>
  <span ref="highlight" class="sidebar-highlight" aria-hidden="true" hidden></span>
</template>
