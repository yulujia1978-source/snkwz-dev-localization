import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { mkdir, mkdtemp, readFile, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { test } from 'node:test';
import { chromium } from 'playwright';
import JSZip from 'jszip';
import pixelmatch from 'pixelmatch';
import { PNG } from 'pngjs';

const root = fileURLToPath(new URL('../', import.meta.url));
const artifacts = join(root, 'docs', 'screenshots');
const extension = join(root, 'dist');

async function server(directory) {
  const mime = {html: 'text/html', css: 'text/css', js: 'text/javascript', png: 'image/png'};
  const web = createServer(async (req, res) => {
    try {
      const url = new URL(req.url, 'http://127.0.0.1');
      const path = decodeURIComponent(url.pathname).replace(/^\//, '') || 'index.html';
      const data = await readFile(join(directory, path));
      res.writeHead(200, {'Content-Type': mime[path.split('.').at(-1)] ?? 'application/octet-stream'});
      res.end(data);
    } catch {
      res.writeHead(404).end();
    }
  });
  await new Promise((resolve) => web.listen(0, '127.0.0.1', resolve));
  return {url: 'http://127.0.0.1:' + web.address().port, close: () => web.close()};
}

async function session(t) {
  const profile = await mkdtemp(join(tmpdir(), 'snkwz-browser-'));
  const context = await chromium.launchPersistentContext(profile, {
    channel: 'chromium', viewport: {width: 1440, height: 940}, args: [
      '--disable-extensions-except=' + extension, '--load-extension=' + extension,
    ],
  });
  t.after(async () => { await context.close(); await rm(profile, {recursive: true, force: true}); });
  const worker = context.serviceWorkers()[0] ?? await context.waitForEvent('serviceworker');
  return {context, worker, base: worker.url().split('/').slice(0, 3).join('/')};
}

async function changeTitle(page, selector, value, frame) {
  await (frame ?? page).locator(selector).dblclick();
  await page.locator('.text-edit textarea').fill(value);
  await page.locator('#apply-text').click();
  assert.equal(await (frame ?? page).locator(selector).textContent(), value);
}

async function download(page, format) {
  await page.locator('#format').selectOption(format);
  const [saved] = await Promise.all([page.waitForEvent('download'), page.locator('#export').click()]);
  return {name: saved.suggestedFilename(), data: await readFile(await saved.path())};
}

test('local MV3 workspace retains two page edits, exported source and folder backups', {timeout: 90000}, async (t) => {
  const {context, base} = await session(t);
  await mkdir(artifacts, {recursive: true});
  const page = await context.newPage();
  const errors = [];
  page.on('pageerror', (error) => errors.push(error.message));
  await page.goto(base + '/workspace.html');
  await page.locator('#studio-new-page').waitFor();
  await page.locator('#lang').click();
  const clearWidth = await page.locator('.workspace .side.left').evaluate((element) => element.getBoundingClientRect().width);
  await page.getByRole('separator', {name: 'Resize layers panel'}).press('ArrowRight');
  assert.equal(await page.locator('.workspace .side.left').evaluate((element) => element.getBoundingClientRect().width), clearWidth + 12);
  const frame = page.frameLocator('iframe');
  await page.locator('#dir').setInputFiles(join(root, 'examples/travel'));
  await frame.locator('h1').waitFor();
  assert.equal(await frame.locator('h1').textContent(), 'Take the scenic route.');
  await page.screenshot({path: join(artifacts, 'workspace-before.png')});
  const before = PNG.sync.read(await page.locator('iframe').screenshot());
  await changeTitle(page, 'h1', 'Take the Hokuriku route.', frame);
  await page.locator('#undo').click();
  assert.equal(await frame.locator('h1').textContent(), 'Take the scenic route.');
  await page.locator('#redo').click();
  assert.equal(await frame.locator('h1').textContent(), 'Take the Hokuriku route.');
  const after = PNG.sync.read(await page.locator('iframe').screenshot());
  assert.equal(before.width, after.width);
  assert.equal(before.height, after.height);
  const difference = new PNG({width: before.width, height: before.height});
  const changedPixels = pixelmatch(before.data, after.data, difference.data, before.width, before.height);
  assert.ok(changedPixels > 500 && changedPixels < before.width * before.height / 3, String(changedPixels));
  await writeFile(join(artifacts, 'workspace-title-diff.png'), PNG.sync.write(difference));
  await page.locator('#studio-page').selectOption('pages/route.html');
  await frame.locator('h1').filter({hasText: 'The Hokuriku route.'}).waitFor();
  await changeTitle(page, 'h1', 'Hokuriku by train.', frame);
  await page.locator('#viewport').selectOption('390');
  assert.equal(await frame.locator('body').evaluate(() => innerWidth), 390);
  await page.screenshot({path: join(artifacts, 'workspace-mobile.png')});
  await page.locator('#viewport').selectOption('1280');
  assert.equal(await frame.locator('body').evaluate(() => innerWidth), 1280);
  await page.locator('#viewport').selectOption('fit');

  page.once('dialog', (dialog) => dialog.accept('pages/weekend.html'));
  await page.locator('#studio-new-page').click();
  await frame.locator('h1').filter({hasText: '新页面'}).waitFor();
  await changeTitle(page, 'h1', 'Weekend routes', frame);
  page.once('dialog', (dialog) => dialog.accept('pages/copy.html'));
  await page.locator('#studio-duplicate-page').click();
  await page.waitForFunction(() => document.querySelector('snkwz-ui-studio').shadowRoot.getElementById('studio-page').value === 'pages/copy.html');
  assert.equal(await frame.locator('h1').textContent(), 'Weekend routes');
  page.once('dialog', (dialog) => dialog.accept());
  await page.locator('#studio-remove-page').click();
  await frame.locator('h1').filter({hasText: 'Take the Hokuriku route.'}).waitFor();

  await changeTitle(page, 'h1', 'Take the scenic Hokuriku route.', frame);
  await page.waitForFunction(() => /Saved locally ·/.test(document.querySelector('snkwz-ui-studio').shadowRoot.getElementById('state').textContent));
  await page.reload();
  await frame.locator('h1').filter({hasText: 'Take the scenic Hokuriku route.'}).waitFor();
  await page.locator('#studio-page').selectOption('pages/route.html');
  await frame.locator('h1').filter({hasText: 'Hokuriku by train.'}).waitFor();
  await frame.locator('#price').click();
  const dynamic = page.locator('#properties details').filter({has: page.getByText('Dynamic data', {exact: true})});
  await dynamic.locator('summary').click();
  await dynamic.getByLabel('Data field').fill('route.price');
  await dynamic.getByLabel('Sample value').fill('19800');
  await dynamic.getByRole('button', {name: 'Save field'}).click();
  assert.equal(await frame.locator('#price').textContent(), '¥19,800');
  await dynamic.scrollIntoViewIfNeeded();
  await page.screenshot({path: join(artifacts, 'workspace-edited.png')});
  page.once('dialog', (dialog) => dialog.accept('Hokuriku Route Template'));
  const [template] = await Promise.all([
    page.waitForEvent('download'), page.locator('#studio-export-template').click(),
  ]);
  assert.equal(template.suggestedFilename(), 'Hokuriku Route Template.snkwzui');
  const codex = await download(page, 'codex');
  assert.match(codex.name, /\.codex\.zip$/);
  const handoff = await JSZip.loadAsync(codex.data);
  const example = join(root, 'examples/handoff');
  await mkdir(example, {recursive: true});
  for (const name of ['CODEX.md', 'component-bindings.json', 'export-report.json']) {
    await writeFile(join(example, name), await handoff.file(name).async('string'));
  }
  assert.match(await handoff.file('CODEX.md').async('string'), /pages\/route\.html/);
  const bindings = JSON.parse(await handoff.file('component-bindings.json').async('string'));
  assert.ok(bindings.some(({field, sample, page}) => field === 'route.price' && sample === '19800' && page === 'pages/route.html'));
  const project = await download(page, 'zip');
  const zip = await JSZip.loadAsync(project.data);
  assert.match(await zip.file('index.html').async('string'), /Take the scenic Hokuriku route\./);
  assert.match(await zip.file('pages/route.html').async('string'), /Hokuriku by train\./);
  assert.match(await zip.file('pages/weekend.html').async('string'), /Weekend routes/);
  assert.equal(zip.file('pages/copy.html'), null);
  assert.equal(await zip.file('js/site.js').async('string'), await readFile(join(root, 'examples/travel/js/site.js'), 'utf8'));

  const backup = await download(page, 'backup');
  await page.locator('#studio-close-project').click();
  await page.locator('.frame-prompt').waitFor();
  await page.locator('#files').setInputFiles({name: backup.name, mimeType: 'application/zip', buffer: backup.data});
  await frame.locator('h1').filter({hasText: 'Hokuriku by train.'}).waitFor();
  await page.locator('#studio-page').selectOption('index.html');
  await frame.locator('h1').filter({hasText: 'Take the scenic Hokuriku route.'}).waitFor();

  // Use a real browser directory handle and writable streams with a deterministic picker.
  await page.evaluate(async () => {
    const directory = await navigator.storage.getDirectory();
    const writable = await (await directory.getFileHandle('index.html', {create: true})).createWritable();
    await writable.write('previous contents');
    await writable.close();
    globalThis.showDirectoryPicker = async () => directory;
  });
  page.once('dialog', (dialog) => dialog.accept());
  await page.locator('#studio-save-folder').click();
  await page.locator('#notice').filter({hasText: 'Folder saved'}).waitFor();
  const saved = await page.evaluate(async () => {
    const directory = await navigator.storage.getDirectory();
    const name = (await Array.fromAsync(directory.keys())).find((entry) => entry.startsWith('snkwz-backup-'));
    const backup = await directory.getDirectoryHandle(name);
    const earlier = await backup.getDirectoryHandle('original');
    return {
      backup: await (await earlier.getFileHandle('index.html')).getFile().then((file) => file.text()),
      current: await (await directory.getFileHandle('index.html')).getFile().then((file) => file.text()),
    };
  });
  assert.equal(saved.backup, 'previous contents');
  assert.match(saved.current, /Take the scenic Hokuriku route\./);

  await page.locator('#files').setInputFiles({name: project.name, mimeType: 'application/zip', buffer: project.data});
  await frame.locator('h1').filter({hasText: 'Take the scenic Hokuriku route.'}).waitFor();
  const exportedSite = await mkdtemp(join(tmpdir(), 'snkwz-export-'));
  t.after(() => rm(exportedSite, {recursive: true, force: true}));
  await mkdir(join(exportedSite, 'js'));
  await writeFile(join(exportedSite, 'index.html'), await zip.file('index.html').async('string'));
  await writeFile(join(exportedSite, 'js/site.js'), await zip.file('js/site.js').async('string'));
  const website = await server(exportedSite);
  t.after(website.close);
  const preview = await context.newPage();
  await preview.goto(website.url);
  await preview.locator('#trip-toggle').click();
  assert.equal(await preview.locator('#trip-toggle').textContent(), 'Itinerary saved');
  assert.deepEqual(errors, []);
});

test('live-page editing, restore and poster example open in Chromium', {timeout: 60000}, async (t) => {
  const {context, worker, base} = await session(t);
  const website = await server(join(root, 'examples/travel'));
  t.after(website.close);
  const page = await context.newPage();
  await page.goto(website.url);
  await worker.evaluate(async (url) => {
    const [tab] = await chrome.tabs.query({url: url + '/*'});
    await chrome.scripting.executeScript({target: {tabId: tab.id}, files: ['content.js']});
  }, website.url);
  await page.locator('snkwz-ui-studio').waitFor({state: 'attached'});
  await changeTitle(page, 'main h1', 'Live editing is local.');
  await page.locator('#close').click();
  await page.locator('snkwz-ui-studio').waitFor({state: 'detached'});
  assert.equal(await page.locator('main h1').textContent(), 'Take the scenic route.');
  await page.goto(base + '/poster.html');
  await page.locator('#effects-example').click();
  await page.waitForFunction(() => document.querySelector('canvas#poster').width > 320);
  await page.screenshot({path: join(artifacts, 'poster.png')});
  await page.locator('#language').selectOption('en');
  const image = await page.evaluate(() => {
    const canvas = document.createElement('canvas');
    canvas.width = 880;
    canvas.height = 260;
    const ctx = canvas.getContext('2d');
    ctx.fillStyle = 'white';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    ctx.fillStyle = 'black';
    ctx.font = 'bold 76px Arial';
    ctx.fillText('FIELD NOTES', 70, 145);
    return canvas.toDataURL('image/png').split(',')[1];
  });
  await page.locator('#open-file').setInputFiles({name: 'field-notes.png', mimeType: 'image/png', buffer: Buffer.from(image, 'base64')});
  await page.waitForFunction(() => document.querySelector('canvas#poster').width === 880);
  await page.locator('.ocr-controls summary').click();
  await page.locator('#ocr-engine').selectOption('tesseract');
  await page.locator('#ocr-language').selectOption('eng');
  await page.locator('#scan').click();
  await page.waitForFunction(() => [...document.querySelectorAll('#results textarea, #results input[type=text]')]
    .some((input) => input.value.includes('FIELD NOTES')), null, {timeout: 30000});
  await page.screenshot({path: join(artifacts, 'poster-ocr.png')});
  const snapshot = () => page.locator('canvas#poster').evaluate((canvas) => canvas.toDataURL());
  const original = await snapshot();
  await page.locator('#results .ocr-mode').first().selectOption('line');
  await page.locator('#results .ocr-edit').first().fill('RAIL NOTES');
  await page.locator('#results .ocr-confirm').first().click();
  await page.waitForFunction(() => document.querySelector('#results .ocr-edit-status')?.textContent.includes('Confirmed'), null, {timeout: 12000});
  assert.notEqual(await snapshot(), original);
  await page.screenshot({path: join(artifacts, 'poster-repaired.png')});
});

test('Turbo fixture supports style, image, component and Moveable edits', {timeout: 45000}, async (t) => {
  const {context, base} = await session(t);
  const page = await context.newPage();
  page.setDefaultTimeout(6000);
  await page.goto(base + '/workspace.html');
  await page.locator('#lang').click();
  await page.getByRole('button', {name: /Open Turbo example/}).click();
  const frame = page.frameLocator('iframe');
  const heading = frame.locator('h1').first();
  await heading.click();
  const properties = page.locator('#properties');
  await properties.getByRole('textbox', {name: 'font-size', exact: true}).fill('48px');
  await properties.getByRole('textbox', {name: 'font-size', exact: true}).press('Enter');
  await properties.getByRole('textbox', {name: 'color', exact: true}).fill('#146850');
  await properties.getByRole('textbox', {name: 'color', exact: true}).press('Enter');
  assert.equal(await heading.evaluate((node) => getComputedStyle(node).color), 'rgb(20, 104, 80)');
  const image = frame.locator('img').first();
  await image.click();
  await properties.getByLabel('Local image').setInputFiles(join(extension, 'icons/128.png'));
  await frame.locator('img[src^="data:image/png"]').first().waitFor();
  await page.locator('#components').selectOption({label: 'Button'});
  await page.locator('#add').click();
  const added = frame.getByRole('button', {name: 'Button', exact: true});
  await added.waitFor();
  await page.locator('#delete').click();
  await added.waitFor({state: 'detached'});
  await page.locator('#undo').click();
  await added.waitFor();
  await heading.click();
  await page.locator('#move').click();
  const handle = frame.locator('.moveable-control[data-direction=se]').first();
  // Dispatch within the canvas document so Gesto receives the same event sequence as the handles.
  await handle.evaluate((node) => {
    const {x, y, width, height} = node.getBoundingClientRect();
    const view = node.ownerDocument.defaultView;
    const initial = {bubbles: true, composed: true, cancelable: true, button: 0,
      clientX: x + width / 2, clientY: y + height / 2, view};
    node.dispatchEvent(new MouseEvent('mousedown', {...initial, buttons: 1}));
    const final = {...initial, clientX: initial.clientX - 44, clientY: initial.clientY + 18};
    node.ownerDocument.documentElement.dispatchEvent(new MouseEvent('mousemove', {...final, buttons: 1}));
    node.ownerDocument.documentElement.dispatchEvent(new MouseEvent('mouseup', {...final, buttons: 0}));
  }, null, {timeout: 5000});
  assert.ok(await heading.evaluate((node) => node.style.width));
  await page.locator('#undo').click();
  assert.equal(await heading.evaluate((node) => node.style.width), '');
  await heading.evaluate((node) => {
    const {x, y} = node.getBoundingClientRect();
    const view = node.ownerDocument.defaultView;
    const start = {bubbles: true, composed: true, cancelable: true, button: 0,
      clientX: x + 20, clientY: y + 16, view};
    node.dispatchEvent(new MouseEvent('mousedown', {...start, buttons: 1}));
    const end = {...start, clientX: start.clientX + 12, clientY: start.clientY + 8};
    node.ownerDocument.documentElement.dispatchEvent(new MouseEvent('mousemove', {...end, buttons: 1}));
    node.ownerDocument.documentElement.dispatchEvent(new MouseEvent('mouseup', {...end, buttons: 0}));
  });
  assert.ok(await heading.evaluate((node) => node.style.translate));
  await page.screenshot({path: join(artifacts, 'turbo.png')});
});
