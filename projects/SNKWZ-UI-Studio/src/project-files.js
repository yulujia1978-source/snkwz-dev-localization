import {
  J as JSZip, applySourceChanges, localizeAssets, summarizeChanges, exportStyleChanges,
} from './package-CYHMR2l_.js';

export const isPage = (path) => /\.html?$/i.test(path);
export const emptyHistory = () => ({ commands: [], cursor: 0 });
const exportManifest = 'snkwz-workspace.json';
const encoder = new TextEncoder();

export function pageHistory(project, path) {
  if (path === project.entry) return { commands: project.commands, cursor: project.cursor };
  return Object.hasOwn(project.pageHistory ?? {}, path) ? project.pageHistory[path] : emptyHistory();
}

export function portablePath(path) {
  return typeof path === 'string' && !/[\\:\x00-\x1f]/.test(path)
    && path.split('/').every((part) => part && part !== '.' && part !== '..');
}

function activeCommands(history) {
  return history.commands.slice(0, history.cursor);
}

function freeDirectory(files, prefix) {
  let directory = prefix;
  for (let index = 2; files.some(({path}) => path === directory || path.startsWith(directory + '/')); index++) {
    directory = prefix + '-' + index;
  }
  return directory;
}

function generatedPath(project, zip, path) {
  if (!project.files.some((file) => file.path === path)) return path;
  return Object.keys(zip.files).find((key) =>
    /^snkwz-studio(?:-\d+)?\//.test(key) && key.endsWith('/' + path)
    && !project.files.some((file) => file.path === key));
}

async function extendMetadata(project, zip, path, data) {
  const target = generatedPath(project, zip, path);
  if (!target || !zip.file(target)) return;
  const original = JSON.parse(await zip.file(target).async('string'));
  zip.file(target, JSON.stringify({...original, ...data}, null, 2));
}

const zipBlob = (zip) => zip.generateAsync({ type: 'blob', compression: 'DEFLATE' });

export async function exportProject(format, input, buildExport) {
  const {project} = input;
  if (format === 'backup') {
    const result = await buildExport(format, input);
    const zip = await JSZip.loadAsync(result.blob);
    zip.file(exportManifest, JSON.stringify({
      schema: 1,
      main: project.main ?? project.entry,
      pageHistory: project.pageHistory ?? {},
    }));
    return {...result, blob: await zipBlob(zip)};
  }
  if (format !== 'zip' && format !== 'codex') return buildExport(format, input);

  const pages = project.files.filter(({path}) => isPage(path));
  const main = pages.some(({path}) => path === project.main) ? project.main : project.entry;
  const mainCommands = activeCommands(pageHistory(project, main));
  const result = await buildExport('zip', {
    ...input, entry: main, commands: mainCommands,
    conflicts: input.entry === main ? input.conflicts : [],
  });
  const zip = await JSZip.loadAsync(result.blob);
  const directory = freeDirectory(
    Object.keys(zip.files).filter((path) => !zip.files[path].dir).map((path) => ({path})),
    'snkwz-workspace',
  );
  const report = [];
  const bindings = [];
  const outputPaths = new Set(project.files.map(({path}) => path));
  for (const page of pages) {
    const commands = activeCommands(pageHistory(project, page.path));
    const summary = summarizeChanges(commands);
    bindings.push(...summary.bindings.map((item) => ({...item, page: page.path})));
    const conflicts = page.path === input.entry ? [...(input.conflicts ?? [])] : [];
    if (page.path === main && commands.length) {
      const applied = applySourceChanges(await page.blob.text(), commands);
      conflicts.push(...applied.conflicts);
      if (applied.fallback) conflicts.push('HTML parser serialized unsupported source ranges.');
    }
    if (page.path !== main && commands.length) {
      const localized = localizeAssets(commands, page.path, (path, base64) => {
        zip.file(path, base64, {base64: true});
        outputPaths.add(path);
      }, directory);
      const applied = applySourceChanges(await page.blob.text(), localized);
      zip.file(page.path, applied.html);
      conflicts.push(...applied.conflicts);
      if (applied.fallback) conflicts.push('HTML parser serialized unsupported source ranges.');
    }
    const overrides = exportStyleChanges(commands, true);
    if (overrides) zip.file(directory + '/styles/' + page.path + '.css', overrides);
    report.push({page: page.path, commands, conflicts: [...new Set(conflicts)], ...summary});
  }
  const mainAssetDirectory = freeDirectory(project.files, 'snkwz-studio') + '/assets/';
  for (const [path, entry] of Object.entries(zip.files)) {
    if (!entry.dir && path.startsWith(mainAssetDirectory)) outputPaths.add(path);
  }
  zip.file(directory + '/page-changes.json', JSON.stringify(report, null, 2));
  await extendMetadata(project, zip, 'changes.json', {pageChanges: directory + '/page-changes.json'});
  await extendMetadata(project, zip, 'design.json', {pages: pages.map(({path}) => path)});
  const bindingPath = generatedPath(project, zip, 'component-bindings.json');
  if (bindingPath) zip.file(bindingPath, JSON.stringify(bindings, null, 2));

  const codexPath = generatedPath(project, zip, 'CODEX.md');
  if (codexPath) {
    const original = await zip.file(codexPath).async('string');
    zip.file(codexPath, original + '\n## 页面 / Pages\n\n'
      + pages.map(({path}) => '- ' + JSON.stringify(path)).join('\n')
      + '\n\n各页修改记录 / Per-page changes: ' + directory + '/page-changes.json\n'
      + '\n请根据项目中的 HTML、CSS、JavaScript 和设计素材接入实际业务功能、数据库及 API，保持已确认的页面布局、配色、字体、图片和视觉效果。\n');
  }
  await extendMetadata(project, zip, 'export-report.json', {
    pages: report.map(({page, conflicts}) => ({page, conflicts})),
    files: Object.keys(zip.files).filter((path) => !zip.files[path].dir),
  });
  return {
    name: format === 'codex' ? result.name.replace(/\.zip$/, '.codex.zip') : result.name,
    blob: await zipBlob(zip),
    outputPaths: [...outputPaths],
  };
}

export async function restorePageHistory(project, files) {
  if (files.length !== 1 || !/\.snkwzui$/i.test(files[0].name)) return project;
  const zip = await JSZip.loadAsync(files[0]);
  const item = zip.file(exportManifest);
  if (!item) return project;
  const chunks = [];
  let size = 0;
  await new Promise((resolve, reject) => {
    const stream = item.internalStream('uint8array');
    stream.on('data', (chunk) => {
      size += chunk.length;
      if (size > 16 * 1024 * 1024) {
        stream.pause();
        reject(new Error('项目历史超过 16 MB / Project history exceeds 16 MB'));
        return;
      }
      chunks.push(Uint8Array.from(chunk));
    }).on('end', resolve).on('error', reject).resume();
  });
  const metadata = JSON.parse(await new Blob(chunks).text());
  const paths = new Set(project.files.filter(({path}) => isPage(path)).map(({path}) => path));
  if (metadata.schema !== 1 || !metadata.pageHistory || !paths.has(metadata.main)) {
    throw new Error('多页面项目数据无效 / Invalid page history metadata');
  }
  const entries = Object.entries(metadata.pageHistory).filter(([path]) => path !== project.entry);
  for (const [path, history] of entries) {
    if (!paths.has(path) || !Array.isArray(history?.commands) || !Number.isInteger(history.cursor)
        || history.cursor < 0 || history.cursor > history.commands.length
        || history.commands.some((command) => !Array.isArray(command?.changes))) {
      throw new Error('页面历史无效 / Invalid history for ' + path);
    }
  }
  return {...project, main: metadata.main, pageHistory: Object.fromEntries(entries)};
}

async function fileAt(root, path, create) {
  const parts = path.split('/');
  const name = parts.pop();
  let folder = root;
  for (const part of parts) folder = await folder.getDirectoryHandle(part, {create});
  return folder.getFileHandle(name, {create});
}

async function writeFile(root, path, data) {
  const handle = await fileAt(root, path, true);
  const writable = await handle.createWritable();
  try {
    await writable.write(data);
    await writable.close();
  } catch (error) {
    await writable.abort().catch(() => {});
    throw error;
  }
}

export async function saveFolder(directory, bundle, backup) {
  const zip = await JSZip.loadAsync(bundle.blob);
  const sources = [];
  for (const path of bundle.outputPaths) {
    const entry = zip.file(path);
    if (!portablePath(path) || !entry) throw new Error('Invalid export path / 导出路径无效 ' + path);
    sources.push({path, data: await entry.async('uint8array')});
  }

  const originals = [];
  for (const {path} of sources) {
    const handle = await fileAt(directory, path, false).catch((error) => {
      if (error.name !== 'NotFoundError') throw error;
    });
    if (!handle) continue;
    const file = await handle.getFile();
    originals.push({path, file});
  }
  let backupName;
  do {
    backupName = 'snkwz-backup-' + crypto.randomUUID();
  } while (sources.some(({path}) => path === backupName || path.startsWith(backupName + '/')));
  await writeFile(directory, backupName + '/editable-project.snkwzui', backup.blob);
  for (const {path, file} of originals) {
    await writeFile(directory, backupName + '/original/' + path, file);
  }
  await writeFile(directory, backupName + '/original-files.json', encoder.encode(
    JSON.stringify(originals.map(({path}) => path), null, 2),
  ));
  let current;
  try {
    for (const {path, data} of sources) {
      current = path;
      await writeFile(directory, path, data);
    }
  } catch (error) {
    throw new Error('写入失败 / Write failed · ' + current
      + ' · ' + error.message + ' · Backup / 备份 ' + backupName, {cause: error});
  }
  return backupName;
}
