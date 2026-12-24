// Opens every website channel in Chrome with the app's own page script, the way the TV's web view does,
// and reports whether the player starts by itself, with sound and full screen.
import { readFileSync, mkdirSync } from 'node:fs';
import { chromium } from 'playwright';

const channels = [...readFileSync('core/src/main/kotlin/be/zapper/core/Channels.kt', 'utf8')
  .matchAll(/website\("(\w+)", "[^"]+", "([^"]+)", (?:"([^"]+)"|null)/g)].map(([, id, url, player]) => ({ id, url, player }));
const script = readFileSync('app/src/main/assets/player.js', 'utf8');
mkdirSync('live', { recursive: true });

const browser = await chromium.launch({ channel: 'chrome', args: ['--autoplay-policy=no-user-gesture-required'] });
for (const { id, url, player } of channels) {
  const context = await browser.newContext({ viewport: { width: 960, height: 540 }, locale: 'nl-BE' });
  await context.addInitScript(script.replace('__SELECTOR__', player ?? ''));
  const page = await context.newPage();
  page.on('console', (m) => m.text().startsWith('Zapper') && console.log(id, m.text()));
  let ready = 0, fullScreenAfter = null, start = Date.now();
  try {
    await page.goto(url, { waitUntil: 'commit', timeout: 30000 });
    while (Date.now() - start < 40000) {
      await page.waitForTimeout(1000);
      const state = await page.evaluate(() => ({ full: !!document.fullscreenElement, ready: window.__zapperPlayer?.(false) })).catch(() => ({}));
      if (state.full) { fullScreenAfter ??= Math.round((Date.now() - start) / 1000); if (Date.now() - start > fullScreenAfter * 1000 + 8000) break; continue; }
      ready = state.ready ? ready + 1 : 0;
      if (ready >= 3) {
        ready = 0;
        await page.keyboard.press('F9');
        await page.evaluate(() => window.__zapperPlayer(true));
      }
    }
  } catch (e) { console.log(id, String(e).split('\n')[0]); }
  const videos = [];
  for (const frame of page.frames()) {
    videos.push(...await frame.evaluate(() => {
      const deep = (r) => [...r.querySelectorAll('*')].flatMap((e) => (e.tagName === 'VIDEO' ? [e] : []).concat(e.shadowRoot ? deep(e.shadowRoot) : []));
      return deep(document).map((v) => `${v.paused ? 'paused' : 'playing'} ${v.muted || !v.volume ? 'MUTED' : 'sound'} ${Math.round(v.getBoundingClientRect().width)}px t=${Math.round(v.currentTime)} ${v.title}`);
    }).catch(() => []));
  }
  console.log(`LIVE ${id}: full screen ${fullScreenAfter === null ? 'NO' : `after ${fullScreenAfter} s`}; ${videos.join(' | ') || 'no video'}`);
  await page.screenshot({ path: `live/live-${id}.jpg`, type: 'jpeg', quality: 60 }).catch(() => {});
  await context.close();
}
await browser.close();
