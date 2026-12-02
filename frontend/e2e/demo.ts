import type { Locator, Page, TestInfo } from '@playwright/test'
import { mkdirSync } from 'node:fs'

/**
 * Presentation mode for the recorded demo fallback. With E2E_RECORD set, every helper slows down so a
 * person watching the video can read each screen: a caption names the step, the pointer moves to a
 * control and pauses before the click, a red ring marks each click, typing is visible and long pages
 * scroll slowly. Without E2E_RECORD every helper is the plain, fast test action.
 */
export const RECORD = !!process.env.E2E_RECORD
const PACE = Number(process.env.E2E_PACE ?? 1)
export const RECORDINGS = '../docs/walkthroughs/recordings'

/** Hold the current screen so a viewer can read it. */
export async function beat(page: Page, ms = 2500) {
  if (RECORD) await page.waitForTimeout(ms * PACE)
}

/** Draws the pointer, a ring on every click and the caption bar. Survives page navigations. */
export async function installOverlay(page: Page) {
  if (!RECORD) return
  await page.addInitScript(() => {
    const ready = (fn: () => void) =>
      document.body ? fn() : document.addEventListener('DOMContentLoaded', fn, { once: true })
    ready(() => {
      const css = document.createElement('style')
      css.textContent = `
        #demo-pointer{position:fixed;z-index:2147483647;width:22px;height:22px;margin:-11px 0 0 -11px;
          border-radius:50%;background:rgba(229,57,53,.35);border:2px solid #e53935;pointer-events:none;
          transition:left .45s ease,top .45s ease;left:-50px;top:-50px}
        .demo-ring{position:fixed;z-index:2147483647;width:24px;height:24px;margin:-12px 0 0 -12px;
          border-radius:50%;border:4px solid #e53935;pointer-events:none;animation:demo-ring 1s ease-out forwards}
        @keyframes demo-ring{to{transform:scale(3.2);opacity:0}}
        #demo-caption{position:fixed;z-index:2147483646;left:50%;bottom:28px;transform:translateX(-50%);
          max-width:80%;padding:12px 22px;border-radius:10px;background:rgba(20,30,48,.9);color:#fff;
          font:600 20px/1.35 Segoe UI,Arial,sans-serif;box-shadow:0 6px 20px rgba(0,0,0,.3);pointer-events:none;
          text-align:center}
        #demo-caption:empty{display:none}`
      document.head.appendChild(css)
      const pointer = document.createElement('div')
      pointer.id = 'demo-pointer'
      document.body.appendChild(pointer)
      const caption = document.createElement('div')
      caption.id = 'demo-caption'
      caption.textContent = sessionStorage.getItem('demo-caption') ?? ''
      document.body.appendChild(caption)
      document.addEventListener('mousemove', e => {
        pointer.style.left = `${e.clientX}px`
        pointer.style.top = `${e.clientY}px`
      }, true)
      document.addEventListener('mousedown', e => {
        const ring = document.createElement('div')
        ring.className = 'demo-ring'
        ring.style.left = `${e.clientX}px`
        ring.style.top = `${e.clientY}px`
        document.body.appendChild(ring)
        setTimeout(() => ring.remove(), 1100)
      }, true)
    })
  })
}

/** Shows a caption at the bottom of the screen (kept across navigations) and gives time to read it. */
export async function caption(page: Page, text: string, ms = 3000) {
  if (!RECORD) return
  await page.evaluate(t => {
    sessionStorage.setItem('demo-caption', t)
    const el = document.getElementById('demo-caption')
    if (el) el.textContent = t
  }, text)
  await beat(page, ms)
}

/** Moves the pointer to the control, pauses, clicks, then lets the result appear. */
export async function click(target: Locator, after = 1500) {
  if (RECORD) {
    await target.scrollIntoViewIfNeeded()
    await target.hover()
    await target.page().waitForTimeout(900 * PACE)
  }
  await target.click()
  if (RECORD) await target.page().waitForTimeout(after * PACE)
}

/** Types visibly, a character at a time, when recording. */
export async function type(target: Locator, text: string) {
  if (!RECORD) return target.fill(text)
  await click(target, 300)
  await target.pressSequentially(text, { delay: 55 })
  await target.page().waitForTimeout(1000 * PACE)
}

/** Scrolls the page's main scroll area slowly to the bottom and back, so a long result can be read. */
export async function readThrough(page: Page, stepPx = 260, perStepMs = 1100) {
  if (!RECORD) return
  const scroll = (dy: number | 'top') => page.evaluate(d => {
    const candidates = [document.scrollingElement, ...Array.from(document.querySelectorAll('*'))]
      .filter((el): el is Element => !!el && el.scrollHeight > el.clientHeight + 20 &&
        (el === document.scrollingElement || /(auto|scroll)/.test(getComputedStyle(el).overflowY)))
    const el = candidates.sort((a, b) => b.clientHeight - a.clientHeight)[0]
    if (!el) return false
    const before = el.scrollTop
    if (d === 'top') el.scrollTo({ top: 0, behavior: 'smooth' })
    else el.scrollBy({ top: d, behavior: 'smooth' })
    return d === 'top' || el.scrollTop !== before || el.scrollTop + el.clientHeight < el.scrollHeight - 2
  }, dy)
  for (let i = 0; i < 40; i++) {
    if (!(await scroll(stepPx))) break
    await page.waitForTimeout(perStepMs * PACE)
  }
  await beat(page, 1500)
  await scroll('top')
  await beat(page, 1200)
}

/** Saves this test's video under its fallback name, so the recordings folder holds only the final files. */
export async function saveRecording(page: Page, testInfo: TestInfo, name: string) {
  if (!RECORD) return
  const video = page.video()
  await beat(page, 1500)
  await page.close()
  if (video && testInfo.status === testInfo.expectedStatus) {
    mkdirSync(RECORDINGS, { recursive: true })
    await video.saveAs(`${RECORDINGS}/${name}.webm`)
  }
}
