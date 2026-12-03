import icons from './studio-icons.js';
import {
  emptyHistory, exportProject, isPage, pageHistory, portablePath, restorePageHistory, saveFolder,
} from './project-files.js';

const startPage = `<!doctype html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>SNKWZ</title>
  <style>
    body{margin:0;background:#f8faf7;color:#192a24;font:16px/1.65 system-ui,sans-serif}
    main{max-width:960px;margin:auto;padding:clamp(36px,10vw,144px) 32px}
    h1{font-size:clamp(2.5rem,7vw,5.5rem);line-height:1.04;letter-spacing:-.065em;margin:0 0 22px}
    p{max-width:42ch;color:#425b50}
  </style>
</head>
<body><main><h1>新页面</h1><p>双击此处开始编辑文字。</p></main></body>
</html>
`;

export function installWorkspace(editor, api) {
  const t = editor.t;
  let busy = false;
  const section = document.createElement('section');
  section.className = 'studio-pages';
  const sheet = document.createElement('link');
  sheet.rel = 'stylesheet';
  sheet.href = new URL('./workspace.css', import.meta.url);
  editor.root.append(sheet);

  function button(id, chinese, english, icon, action, {disabled = false} = {}) {
    const element = document.createElement('button');
    element.id = id;
    element.type = 'button';
    element.disabled = disabled;
    element.title = t(chinese, english);
    element.setAttribute('aria-label', element.title);
    element.innerHTML = icons[icon];
    element.onclick = () => run(action);
    return element;
  }

  function run(action) {
    if (busy) return;
    busy = true;
    render();
    editor.canvas.inert = true;
    return editor.run(async () => {
      try {
        await action();
      } finally {
        busy = false;
        editor.canvas.inert = false;
        render();
      }
    });
  }

  function snapshot() {
    const project = api.current();
    if (!project || !editor.history) return;
    return {...project, commands: structuredClone(editor.history.commands), cursor: editor.history.cursor};
  }

  async function switchPage(path, {file, history, remove} = {}) {
    await editor.save(false);
    const project = snapshot();
    if (!project) return;
    const next = history ?? pageHistory(project, path);
    const pageHistories = {...project.pageHistory};
    pageHistories[project.entry] = pageHistory(project, project.entry);
    delete pageHistories[path];
    if (remove) delete pageHistories[remove];
    const files = project.files.filter((item) => item.path !== remove);
    if (file) files.push(file);
    const oldMain = project.main ?? project.entry;
    await api.open({
      ...project, ...next, files, entry: path, main: oldMain === remove ? path : oldMain,
      pageHistory: pageHistories, updated: Date.now(),
    }, false);
  }

  async function newPage(duplicate) {
    const project = snapshot();
    const parent = project?.entry.split('/').slice(0, -1).join('/');
    const suggested = duplicate
      ? project.entry.replace(/\.html?$/i, '-copy.html') : (parent ? parent + '/' : '') + (project ? 'page.html' : 'index.html');
    const path = window.prompt(t('页面文件路径', 'Page file path'), suggested)?.trim();
    if (!path) return;
    if (!portablePath(path) || !isPage(path)
        || project?.files.some((file) => file.path === path || file.path.startsWith(path + '/')
          || path.startsWith(file.path + '/'))) {
      throw new Error(t('请输入未使用的相对 HTML 路径。', 'Enter an unused relative HTML path.'));
    }
    const original = duplicate ? project.files.find((file) => file.path === project.entry).blob
      : new Blob([startPage], {type: 'text/html'});
    const file = await api.makeFile(path, original);
    if (!project) {
      await api.open({
        id: crypto.randomUUID(), name: 'Untitled website', entry: path, main: path,
        files: [file], ...emptyHistory(), updated: Date.now(),
      });
      return;
    }
    await switchPage(path, {file, history: duplicate ? pageHistory(project, project.entry) : emptyHistory()});
  }

  async function removePage() {
    const project = snapshot();
    const next = project.files.find(({path}) => path !== project.entry && isPage(path));
    if (!next) return;
    if (window.confirm(t('删除工作区页面 ' + project.entry + '？', 'Remove ' + project.entry + ' from the workspace?'))) {
      await switchPage(next.path, {remove: project.entry});
    }
  }

  async function exportTemplate() {
    const project = snapshot();
    const title = window.prompt(t('模板名称', 'Template name'), project.name + ' · ' + project.entry)?.trim();
    if (!title) return;
    const template = {...project, name: title, main: project.entry, pageHistory: {}};
    const result = await exportProject('backup', {
      project: template, name: title, entry: template.entry,
      commands: template.commands.slice(0, template.cursor), conflicts: editor.history.conflicts,
    }, api.buildExport);
    api.download(result);
    editor.notice(t('模板已导出 · ', 'Template exported · ') + result.name);
  }

  async function writeSources() {
    if (!window.showDirectoryPicker) {
      throw new Error(t('此浏览器不支持直接写入文件夹。请导出项目 ZIP。', 'Use project ZIP export to save the project in this browser.'));
    }
    let target;
    try {
      target = await window.showDirectoryPicker({mode: 'readwrite'});
    } catch (error) {
      if (error.name === 'AbortError') return;
      throw error;
    }
    if (!window.confirm(t(
      '将源码写入「' + target.name + '」并备份目标中已有的同名文件？',
      'Write source files to “' + target.name + '” and back up matching files first?',
    ))) return;
    await editor.save(false);
    const project = snapshot();
    const input = {
      project, name: project.name, entry: project.entry,
      commands: project.commands.slice(0, project.cursor), conflicts: editor.history.conflicts,
    };
    const [bundle, backup] = await Promise.all([
      exportProject('zip', input, api.buildExport), exportProject('backup', input, api.buildExport),
    ]);
    const folder = await saveFolder(target, bundle, backup);
    editor.notice(t('已写入文件夹 · 备份 ', 'Folder saved · backup ') + folder);
  }

  function render() {
    for (const {handle, side} of panelHandles) {
      handle.setAttribute('aria-label', side === 'left'
        ? t('调整图层面板宽度', 'Resize layers panel') : t('调整属性面板宽度', 'Resize properties panel'));
    }
    const project = api.current();
    const pages = project?.files.filter(({path}) => isPage(path)) ?? [];
    const active = Boolean(project);
    const header = editor.root.querySelector('.top');
    header.querySelector('.studio-project-tools')?.remove();
    const tools = document.createElement('div');
    tools.className = 'studio-project-tools';
    tools.append(
      button('studio-new-page', active ? '新增页面' : '新建网站', active ? 'New page' : 'New website',
        'file-plus', () => newPage(false), {disabled: busy}),
      button('studio-save-folder', '保存源码到文件夹', 'Save source to folder', 'folder-output', writeSources,
        {disabled: busy || !active}),
      button('studio-export-template', '导出页面模板', 'Export page template', 'layout-template', exportTemplate,
        {disabled: busy || !active}),
      button('studio-close-project', '关闭项目', 'Close project', 'log-out', async () => {
        await editor.save(false);
        api.reset();
      }, {disabled: busy || !active}),
    );
    editor.el('recent').after(tools);
    section.replaceChildren();
    const heading = document.createElement('h2');
    heading.textContent = t('页面', 'Pages');
    section.append(heading);
    if (active) {
      const open = document.createElement('select');
      open.id = 'studio-page';
      open.setAttribute('aria-label', t('当前页面', 'Active page'));
      open.disabled = busy;
      for (const {path} of pages) {
        const name = path.split('/').at(-1);
        const repeated = pages.filter((page) => page.path.split('/').at(-1) === name).length > 1;
        const option = new Option(repeated ? path : name, path);
        option.title = path;
        option.selected = path === project.entry;
        open.add(option);
      }
      open.title = project.entry;
      open.onchange = () => {
        const path = open.value;
        run(() => switchPage(path));
      };
      section.append(open, button('studio-duplicate-page', '复制页面', 'Duplicate page', 'files', () => newPage(true),
        {disabled: busy}),
      button('studio-remove-page', '删除页面', 'Remove page', 'trash-2', removePage,
        {disabled: busy || pages.length < 2}));
    } else {
      const empty = document.createElement('span');
      empty.textContent = t('暂无页面', 'No pages');
      section.append(empty);
    }
    editor.root.querySelector('.left').prepend(section);
  }

  function renderBinding(panel, element) {
    const menu = document.createElement('details');
    menu.open = editor.open.has('studio-dynamic-field');
    menu.ontoggle = () => {
      if (menu.open) editor.open.add('studio-dynamic-field');
      else editor.open.delete('studio-dynamic-field');
    };
    const summary = document.createElement('summary');
    summary.textContent = t('动态数据', 'Dynamic data');
    menu.append(summary);
    let binding = {};
    try {
      binding = JSON.parse(element.getAttribute('data-snkwz-binding') ?? '{}') ?? {};
      if (typeof binding !== 'object' || Array.isArray(binding)) binding = {};
    } catch {}

    function input(chinese, english, value) {
      const row = document.createElement('label');
      row.className = 'prop';
      const caption = document.createElement('span');
      caption.textContent = t(chinese, english);
      const field = document.createElement('input');
      field.type = 'text';
      field.value = value ?? '';
      row.append(caption, field);
      menu.append(row);
      return field;
    }

    const field = input('字段', 'Data field', binding.field);
    field.placeholder = 'hotel.price';
    const sample = input('样例值', 'Sample value', binding.sample);
    const apply = document.createElement('button');
    apply.type = 'button';
    apply.textContent = t('保存字段', 'Save field');
    apply.onclick = () => editor.run(() => {
      if (!field.value.trim()) throw new Error(t('请输入字段名称。', 'Enter a field name.'));
      const value = JSON.stringify({
        ...binding,
        type: element.matches('img, picture, svg') ? 'dynamic-image' : 'dynamic-text',
        field: field.value.trim(), sample: sample.value,
      });
      editor.history.commit(t('标记动态字段', 'Mark dynamic field'), [
        editor.attr(element, 'data-snkwz-binding', value),
      ]);
    });
    menu.append(apply);
    panel.append(menu);
  }

  const panelHandles = ['left', 'right'].map((side) => {
    const handle = document.createElement('div');
    handle.className = 'studio-resizer studio-resizer-' + side;
    handle.setAttribute('role', 'separator');
    handle.setAttribute('aria-orientation', 'vertical');
    handle.tabIndex = 0;
    const panel = editor.root.querySelector('.side.' + side);
    const direction = side === 'left' ? 1 : -1;
    const lower = 160;
    function resize(width) {
      const upper = Math.max(lower, Math.min(460, Math.round(innerWidth * .36)));
      const next = Math.min(upper, Math.max(lower, Math.round(width)));
      editor.host.style.setProperty('--studio-' + side + '-width', next + 'px');
      handle.setAttribute('aria-valuemin', String(lower));
      handle.setAttribute('aria-valuemax', String(upper));
      handle.setAttribute('aria-valuenow', String(next));
    }
    handle.onpointerdown = (start) => {
      if (start.button !== 0) return;
      start.preventDefault();
      handle.focus();
      handle.setPointerCapture(start.pointerId);
      const initial = panel.getBoundingClientRect().width;
      handle.onpointermove = (pointer) => {
        if (handle.hasPointerCapture(pointer.pointerId)) resize(initial + direction * (pointer.clientX - start.clientX));
      };
    };
    handle.onkeydown = (key) => {
      if (!['ArrowLeft', 'ArrowRight'].includes(key.key)) return;
      key.preventDefault();
      resize(panel.getBoundingClientRect().width + direction * (key.key === 'ArrowLeft' ? -12 : 12));
    };
    editor.shell.append(handle);
    return {handle, side};
  });
  editor.hooks.properties = renderBinding;
  editor.hooks.render = render;
  const language = localStorage.getItem('snkwz-workspace-language');
  if (language === 'en') {
    editor.locale = language;
    editor.render();
  } else {
    render();
  }
  editor.root.addEventListener('click', (event) => {
    if (event.target.closest?.('#lang')) {
      localStorage.setItem('snkwz-workspace-language', editor.locale);
      document.documentElement.lang = editor.locale === 'en' ? 'en' : 'zh-CN';
    }
  });
  document.documentElement.lang = editor.locale === 'en' ? 'en' : 'zh-CN';

  return {
    render,
    async import(files, folder) {
      const project = await api.importProject(files, folder);
      await api.open(await restorePageHistory(project, files));
    },
    export(format, input) {
      return exportProject(format, input, api.buildExport);
    },
  };
}
