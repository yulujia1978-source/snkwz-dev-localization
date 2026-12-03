import { createHash } from 'node:crypto';
import { cp, mkdir, readFile, rm, writeFile } from 'node:fs/promises';
import { format } from 'prettier';

const path = (value) => new URL('../' + value, import.meta.url);
const read = (value) => readFile(path(value), 'utf8');
const write = (value, data) => writeFile(path(value), data);
const workspace = 'assets/workspace-CUf1NRy6.js';
const shared = 'assets/package-CYHMR2l_.js';
const { version } = JSON.parse(await read('package.json'));

function replaceOnce(source, before, after) {
  const first = source.indexOf(before);
  if (first < 0 || source.indexOf(before, first + before.length) >= 0) {
    throw new Error('Expected one match for ' + before);
  }
  return source.replace(before, () => after);
}

async function readBaseline(file, expectedHash) {
  const source = await read('baseline/dist/' + file);
  if (createHash('sha256').update(source).digest('hex') !== expectedHash) {
    throw new Error('Unexpected SNKWZ 0.1.10 baseline for ' + file);
  }
  return format(source, { parser: 'babel' });
}

let chrome = await readBaseline(workspace, '824691384aa5d45c6c6cd499bbfc7cb770154bf90e1b2fd07963272e177311ce');
let core = await readBaseline(shared, 'cef89973185b9bea62027a449f18996af48f1bc3b5294d12abe92fb90797cf0c');

chrome = 'import { installWorkspace } from "./studio-workspace.js";\n' + chrome;
chrome = replaceOnce(chrome, 'this.drawProperties(),\n      this.states());\n  }\n  setFrame', 'this.drawProperties(),\n      this.states());\n    this.hooks.render?.();\n  }\n  setFrame');
chrome = replaceOnce(chrome, 'await Dn(await Bl(r, t));', 'await studio.import(r, t);');
chrome = replaceOnce(chrome, 'return Gl(r, {\n        project: t,', 'return studio.export(r, {\n        project: t,');
chrome = replaceOnce(chrome, 'async function Dn(r) {', 'async function Dn(r, savePrevious = true) {');
chrome = replaceOnce(chrome, 'Yt && ut.history && (await ut.save(!1));', 'savePrevious && Yt && ut.history && (await ut.save(!1));');
chrome = replaceOnce(chrome, '((Yt = r), ut.attach(a.contentDocument, r.commands, r.cursor), s());', '((Yt = r), ut.attach(a.contentDocument, r.commands, r.cursor), studio.render(), s());');
chrome = replaceOnce(chrome, '(t.scrollTop = n));\n  }\n  attr', '(t.scrollTop = n));\n    this.hooks.properties?.(t, e);\n  }\n  attr');
chrome = replaceOnce(chrome, '\npd();\nut.run', `
const studio = installWorkspace(ut, {
  buildExport: Gl,
  open: Dn,
  current: () => Yt,
  makeFile: Fl,
  download: Rl,
  importProject: Bl,
  reset() {
    ++Ve;
    localStorage.removeItem(ca);
    Yt = undefined;
    location.reload();
  },
});
pd();
ut.run`);
chrome = replaceOnce(chrome, 'JSON.stringify({\n            event: "click",', 'JSON.stringify({\n            ...R,\n            event: "click",');
chrome = replaceOnce(chrome, 'this.t("已保存到本机", "Saved locally")', 'this.t("已保存到本机", "Saved locally") + " · " + new Date().toLocaleTimeString()');
chrome = replaceOnce(chrome, '"Saved locally",\n          ))', '"Saved locally",\n          ) + " · " + new Date().toLocaleTimeString())');

core = replaceOnce(core, 'const Ad = "0.1.10",', 'const Ad = ' + JSON.stringify(version) + ',');
core += '\nexport { ld as applySourceChanges, md as localizeAssets, fd as summarizeChanges, hd as exportStyleChanges };\n';

const manifest = JSON.parse(await read('baseline/dist/manifest.json'));
manifest.version = version;
manifest.version_name = version + ' · V4.0';
manifest.description = '__MSG_studioDescription__';
manifest.default_locale = 'zh_CN';

await rm(path('dist'), { recursive: true, force: true });
await cp(path('baseline/dist'), path('dist'), { recursive: true, force: true });
await write('dist/' + workspace, chrome);
await write('dist/' + shared, core);
await write('dist/manifest.json', JSON.stringify(manifest, null, 2) + '\n');
for (const [locale, description] of Object.entries({
  zh_CN: 'SNKWZ 网页可视化设计工作台。本地编辑网页、海报与项目源码。',
  en: 'SNKWZ Visual Web Editor. Edit web pages, posters and project source locally.',
})) {
  await mkdir(path('dist/_locales/' + locale), { recursive: true });
  await write('dist/_locales/' + locale + '/messages.json', JSON.stringify({studioDescription: {message: description}}));
}
for (const file of ['studio-workspace.js', 'project-files.js', 'workspace.css']) {
  await cp(path('src/' + file), path('dist/assets/' + file));
}
const icons = ['file-plus', 'folder-output', 'files', 'trash-2', 'log-out', 'layout-template'];
const iconSource = Object.fromEntries(await Promise.all(icons.map(async (name) => {
  const svg = await read('node_modules/lucide-static/icons/' + name + '.svg');
  return [name, svg.replace(/<svg\b/, '<svg aria-hidden="true" focusable="false"')];
})));
await write('dist/assets/studio-icons.js', 'export default ' + JSON.stringify(iconSource) + ';\n');
await cp(path('node_modules/lucide-static/LICENSE'), path('dist/licenses/lucide-static-LICENSE'));
const lucide = JSON.parse(await read('node_modules/lucide-static/package.json'));
await write('dist/THIRD_PARTY_NOTICES.md', await read('baseline/dist/THIRD_PARTY_NOTICES.md')
  + '\n## Workspace integration\n\nLucide Static ' + lucide.version
  + '. Selected unmodified Lucide SVG geometry. See licenses/lucide-static-LICENSE.\n');
console.log('Built SNKWZ UI Studio ' + version);
