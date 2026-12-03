const $ = id => document.getElementById(id);
const form = $("config");
const state = {pid: null, job: null, output: null, edits: {}, view: 0};
const defaults = readForm();
const categories = {combat:"战斗",cutscene:"剧情",weapon:"武器",equipment:"装备",exploration:"探索",other:"其他"};
const statusNames = {queued:"排队",running:"运行",done:"完成",failed:"失败"};
const fileUrl = (id, file) => "/api/jobs/" + id + "/files/" + file;

async function api(path, method = "GET", data = {}) {
  const response = await fetch(path, method === "GET" ? {} : {
    method, headers: {"Content-Type":"application/json"}, body: JSON.stringify(data)
  });
  const value = await response.json();
  if (!response.ok) {
    const detail = Array.isArray(value.detail) ? value.detail.map(v => v.loc.at(-1) + " · " + v.msg).join("\n") : value.detail;
    throw new Error(detail || "操作失败");
  }
  return value;
}
function element(tag, content, cls) {
  const e = document.createElement(tag);
  if (content != null) e.textContent = content;
  if (cls) e.className = cls;
  return e;
}
function notice(text, kind = "") {
  $("status").textContent = text;
  $("status").className = kind;
}
function readForm() {
  return Object.fromEntries([...form.elements].filter(e => e.name).map(e => [
    e.name, e.name === "media" ? e.value.split(/\r?\n/).map(x => x.trim()).filter(Boolean)
      : e.type === "number" ? Number(e.value) : e.type === "checkbox" ? e.checked : e.value
  ]));
}
function writeForm(config) {
  for (const [field, value] of Object.entries(config)) {
    const input = form.elements.namedItem(field);
    if (!input) continue;
    if (input.type === "checkbox") input.checked = value;
    else input.value = Array.isArray(value) ? value.join("\n") : value;
  }
  voiceFields();
  $("title").textContent = config.name;
}
function voiceFields() {
  document.querySelectorAll("[data-voice]").forEach(el => {
    el.hidden = !el.dataset.voice.split(" ").includes(form.elements.voice_mode.value);
  });
}
function guard(fn) {
  return async (...args) => {
    try { await fn(...args); }
    catch (error) { notice(error.message, "error"); }
  };
}
async function list() {
  const data = await api("/api/projects");
  $("projects").replaceChildren(...data.map(p => {
    const b = element("button", p.name, p.id === state.pid ? "selected" : "");
    b.onclick = guard(() => openProject(p.id));
    return b;
  }));
  return data;
}
function clearPreview() {
  const video = $("video");
  video.removeAttribute("src");
  video.load();
  video.hidden = true;
  $("empty").hidden = false;
  $("preview-meta").textContent = "等待成片";
  $("downloads").replaceChildren();
  $("tracks").replaceChildren();
  $("shots").textContent = "成片生成后可检查与替换镜头。";
  $("recut").disabled = true;
  state.output = null;
  state.edits = {};
}
async function openProject(pid) {
  const view = ++state.view;
  state.pid = pid;
  state.job = null;
  clearPreview();
  notice("");
  await list();
  if (view !== state.view) return;
  if (!pid) {
    writeForm(defaults);
    showJobs([]);
    return;
  }
  const detail = await api("/api/projects/" + pid);
  if (view !== state.view) return;
  writeForm(detail.config);
  showJobs(detail.jobs);
  const active = detail.jobs.find(j => ["queued","running"].includes(j.status));
  const latest = detail.jobs.find(j => j.status === "done");
  if (latest) await showOutput(latest.id, view);
  if (view !== state.view) return;
  if (active) poll(active.id, view);
  else if (detail.jobs[0]?.status === "failed") notice(detail.jobs[0].message, "error");
}
async function save() {
  if (!form.reportValidity()) throw new Error("请检查项目设置。");
  const config = readForm();
  const pid = state.pid;
  const view = state.view;
  const result = await api(pid ? "/api/projects/" + pid : "/api/projects", pid ? "PUT" : "POST", config);
  if (view !== state.view) return null;
  state.pid = result.id;
  $("title").textContent = config.name;
  await list();
  return view === state.view ? result.id : null;
}
function showJobs(jobs) {
  $("jobs").replaceChildren(...jobs.map(j => {
    const row = element("div", null, "job");
    row.append(element("span", statusNames[j.status] + " · " + new Date(j.created * 1000).toLocaleString() + " · " + j.message));
    if (j.status === "done") {
      const button = element("button", "查看成片");
      button.onclick = guard(() => showOutput(j.id, state.view));
      row.append(button);
    }
    if (j.status === "failed") {
      const link = element("a", "错误日志");
      link.href = fileUrl(j.id,"error.log"); link.target = "_blank"; link.rel = "noopener";
      row.append(link);
    }
    return row;
  }));
  if (!jobs.length) $("jobs").textContent = "暂无记录";
}
function poll(id, view) {
  state.job = id;
  const tick = async () => {
    if (view !== state.view || state.job !== id) return;
    try {
      const job = await api("/api/jobs/" + id);
      if (view !== state.view || state.job !== id) return;
      notice(job.message, job.status === "failed" ? "error" : job.status === "done" ? "success" : "");
      if (["queued","running"].includes(job.status)) {
        setTimeout(tick, 1300);
      } else {
        state.job = null;
        const detail = await api("/api/projects/" + state.pid);
        if (view !== state.view) return;
        showJobs(detail.jobs);
        if (job.status === "done") await showOutput(id, view);
      }
    } catch (error) {
      if (view !== state.view) return;
      notice(error.message, "error");
      setTimeout(tick, 2500);
    }
  };
  tick();
}
const seconds = x => x.toFixed(2) + " 秒";
async function showOutput(id, view) {
  const plan = await api(fileUrl(id,"timeline.json"));
  if (view !== state.view) return;
  state.output = id;
  state.edits = {};
  const lookup = new Map(plan.shots.map(s => [s.id, s]));
  const video = $("video");
  $("empty").hidden = true;
  video.hidden = false;
  video.src = fileUrl(id,"final.mp4");
  $("preview-meta").textContent = seconds(plan.duration) + " · " + plan.fps + " fps";
  $("downloads").replaceChildren(...Object.entries({"final.mp4":"MP4 成片","subtitles.srt":"SRT 字幕","voice.wav":"WAV 配音","timeline.json":"JSON 时间轴"}).map(([file, title]) => {
    const a = element("a", title);
    a.href = fileUrl(id,file); a.download = file;
    return a;
  }));
  const strip = element("div", null, "strip");
  const track = (title, content) => {
    const el = element("div", null, "track");
    el.append(element("span", title), content);
    return el;
  };
  $("recut").disabled = true;
  $("shots").replaceChildren(...plan.timeline.map((r, i) => {
    const initial = lookup.get(r.shot_id);
    const row = element("article", null,"shot");
    const img = element("img");
    img.loading = "lazy";
    const block = element("div");
    const title = element("h3");
    const desc = element("p");
    const details = element("p", null, "muted");
    const score = r.similarity == null ? "手动替换" : "相关度 " + r.similarity.toFixed(2);
    const select = element("select");
    select.setAttribute("aria-label", "替换镜头 " + (i+1));
    const seek = () => { video.currentTime = r.at / plan.fps; };
    const marker = element("button", String(i+1), r.review ? "warn" : "");
    marker.style.flex = r.frames + " 1 0";
    marker.title = "镜头 " + (i+1) + " · " + r.text;
    marker.onclick = () => { seek(); row.scrollIntoView({block:"nearest"}); };
    strip.append(marker);
    const resume = element("button", "定位到 " + seconds(r.at / plan.fps));
    resume.onclick = seek;
    const candidates = [...new Set([r.shot_id, ...r.candidates])].map(key => lookup.get(key))
      .filter(s => s.id === initial.id || (!["menu","loading","black"].includes(s.scene_type) && (s.end-s.start)*plan.fps >= r.frames-0.0001));
    select.replaceChildren(...candidates.map(s => {
      const opt = element("option", (s.id === initial.id ? "当前 · " : "") + s.name + " · " + seconds(s.start) + " · " + (categories[s.scene_type] || s.scene_type));
      opt.value = s.id;
      return opt;
    }));
    const describe = s => {
      img.src = "/api/projects/" + state.pid + "/thumbs/" + s.thumbnail;
      img.alt = s.visual_description;
      title.textContent = r.text;
      const current = s.id === r.shot_id;
      desc.textContent = s.visual_description;
      details.textContent = s.name + " · 入点 " + seconds(s.start + (current ? r.offset / plan.fps : 0)) + " · " + (current ? score : "候选镜头") + (current && r.review ? " · 建议复核" : "");
    };
    describe(initial);
    select.onchange = () => {
      if (select.value === r.shot_id) delete state.edits[i];
      else state.edits[i] = select.value;
      describe(lookup.get(select.value));
      $("recut").disabled = !Object.keys(state.edits).length;
    };
    block.append(title,desc,details,resume,select);
    row.append(img,block);
    return row;
  }));
  const voice = element("div", null, "strip");
  voice.append(element("i"));
  const captions = element("div", null, "strip");
  let end = 0;
  for (const cue of plan.cues) {
    if (cue.start > end) {
      const gap = element("span");
      gap.style.flex = (cue.start - end) + " 1 0";
      captions.append(gap);
    }
    const caption = element("i");
    caption.style.flex = (cue.end - cue.start) + " 1 0";
    caption.title = cue.text;
    captions.append(caption);
    end = cue.end;
  }
  $("tracks").replaceChildren(track("主视频", strip), track("配音", voice), track("字幕", captions));
}
form.addEventListener("submit", e => e.preventDefault());
form.elements.voice_mode.onchange = voiceFields;
$("script-file").onchange = guard(async event => {
  const file = event.target.files[0];
  if (file) form.elements.script.value = (await file.text()).replace(/^\ufeff/, "");
  event.target.value = "";
});
$("new").onclick = guard(() => openProject(null));
$("save").onclick = guard(async () => { if (await save()) notice("项目已保存", "success"); });
$("run").onclick = guard(async () => {
  const button = $("run"); button.disabled = true;
  try {
    const view = state.view;
    const pid = await save();
    if (pid && view === state.view) {
      const job = await api("/api/projects/" + pid + "/run", "POST");
      if (view === state.view) poll(job.id, view);
    }
  } finally { button.disabled = false; }
});
$("recut").onclick = guard(async () => {
  const view = state.view;
  const job = await api("/api/projects/" + state.pid + "/recut", "POST", {source:state.output, edits:state.edits});
  if (view === state.view) poll(job.id, view);
});
await guard(async () => {
  const sys = await api("/api/system");
  $("health").textContent = Object.values(sys.tools).every(Boolean) ? "● FFmpeg 已就绪" : "● 缺少 FFmpeg / FFprobe";
  form.elements.voice_mode.querySelector('[value="local"]').disabled = !sys.local_voice;
  defaults.embedding_model = sys.default_embedding;
  if (state.view === 0 && !form.elements.embedding_model.value) {
    form.elements.embedding_model.value = defaults.embedding_model;
  }
  const saved = await list();
  if (saved.length && state.view === 0) await openProject(saved[0].id);
})();
