import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { mkdtemp, readFile, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join, resolve, sep } from 'node:path';
import { chromium } from 'playwright';

const refs = resolve(process.argv[2]);
const mime = {html: 'text/html', css: 'text/css', js: 'text/javascript', json: 'application/json', svg: 'image/svg+xml'};
const web = createServer(async (req, res) => {
  try {
    const pathname = decodeURIComponent(new URL(req.url, 'http://localhost').pathname);
    const path = resolve(refs, '.' + pathname);
    if (!path.startsWith(refs + sep)) return res.writeHead(404).end();
    const body = await readFile(path);
    res.writeHead(200, {'Content-Type': mime[path.split('.').at(-1)] ?? 'application/octet-stream'});
    res.end(body);
  } catch {
    res.writeHead(404).end();
  }
});
await new Promise((resolve) => web.listen(0, '127.0.0.1', resolve));
const url = 'http://127.0.0.1:' + web.address().port;

async function browserTest(location, test) {
  const profile = await mkdtemp(join(tmpdir(), 'snkwz-upstream-browser-'));
  const extension = location && join(refs, location);
  const context = await chromium.launchPersistentContext(profile, {channel: 'chromium',
    args: extension ? ['--load-extension=' + extension, '--disable-extensions-except=' + extension] : []});
  try {
    await context.route('**/*', (route) => {
      const address = route.request().url();
      return /^https?:/.test(address) && !address.startsWith(url + '/') ? route.abort() : route.continue();
    });
    await test(context);
  } finally {
    await context.close();
    await rm(profile, {recursive: true, force: true});
  }
}

const checks = [
  ['Design Mode', 'design-mode/packages/extension/dist', async (context) => {
    const page = await context.newPage();
    await page.goto(url + '/html-visual-editor/test-page.html');
    const worker = context.serviceWorkers()[0] ?? await context.waitForEvent('serviceworker');
    const state = await worker.evaluate(async (address) => {
      const [tab] = await chrome.tabs.query({url: address + '/*'});
      const state = await chrome.tabs.sendMessage(tab.id, {type: 'ACTIVATE_DESIGN_MODE'});
      await chrome.tabs.sendMessage(tab.id, {type: 'DEACTIVATE_DESIGN_MODE'});
      return state;
    }, url);
    assert.equal(state.enabled, true);
  }],
  ['HTML Visual Editor', 'html-visual-editor', async (context) => {
    const page = await context.newPage();
    await page.goto(url + '/html-visual-editor/test-page.html');
    const worker = context.serviceWorkers()[0] ?? await context.waitForEvent('serviceworker');
    const response = await worker.evaluate(async (address) => {
      const [tab] = await chrome.tabs.query({active: true, currentWindow: true});
      await chrome.tabs.sendMessage(tab.id, {type: 'ENABLE_EDITOR'});
      return chrome.tabs.sendMessage(tab.id, {type: 'QUERY_STATE'});
    }, url);
    assert.equal(response.active, true);
  }],
  ['VisBug2', null, async (context) => {
    const page = await context.newPage();
    await page.goto(url + '/ProjectVisBug2/app/index.html');
    await page.waitForFunction(() => Boolean(customElements.get('vis-bug')
      && document.querySelector('vis-bug')?.selectorEngine), null, {timeout: 10000});
  }],
  ['VvvebJs', null, async (context) => {
    const page = await context.newPage();
    await page.goto(url + '/VvvebJs/editor.html');
    await page.waitForFunction(() => Boolean(window.Vvveb?.Builder?.frameBody?.querySelector('h1')
      && window.Vvveb?.FileManager && window.Vvveb?.Undo), null, {timeout: 10000});
  }],
];
try {
  const results = await Promise.allSettled(checks.map(async ([name, location, run]) => {
    await browserTest(location, run);
    return name;
  }));
  for (const [index, result] of results.entries()) {
    console.log(checks[index][0], result.status === 'fulfilled' ? 'PASS' : 'FAIL ' + result.reason);
  }
  process.exitCode = Number(results.some(({status}) => status === 'rejected'));
} finally {
  web.close();
}
