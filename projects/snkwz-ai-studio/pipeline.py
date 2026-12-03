import asyncio
import base64
from collections import Counter
from difflib import SequenceMatcher
import hashlib
import json
import math
import os
from pathlib import Path
import re
import shutil
import subprocess
import wave

import edge_tts
import httpx

ROOT = Path(__file__).resolve().parent
VIDEO = {".mp4", ".mov", ".mkv", ".avi", ".webm", ".m4v"}
AUDIO = {".wav", ".mp3", ".m4a", ".flac", ".aac", ".ogg"}
FPS = 30
PRESETS = {
    "review": ("深度评测", 5, 1920, 1080),
    "action": ("热血推荐", 3, 1920, 1080),
    "story": ("剧情解说", 6, 1920, 1080),
    "short": ("竖屏推荐", 3, 1080, 1920),
}
EXCLUDED = {"menu", "loading", "black"}
SCENES = EXCLUDED | {"combat", "cutscene", "weapon", "equipment", "exploration", "other"}


def binary(name):
    configured = os.environ.get(f"STUDIO_{name.upper()}")
    bundled = ROOT.parent / "video-dedupe-macos/dist/视频去重.app/Contents/Resources/bin" / name
    value = configured or shutil.which(name) or (str(bundled) if bundled.is_file() else None)
    if not value:
        raise ValueError(f"找不到 {name}，请安装 FFmpeg 或设置 STUDIO_{name.upper()}。")
    return value


def run(args, cwd=None, timeout=None):
    result = subprocess.run(args, cwd=cwd, capture_output=True, timeout=timeout)
    if result.returncode:
        raise RuntimeError(result.stderr.decode("utf-8", "replace")[-3200:] or "命令执行失败")
    return result


def ff(*args, cwd=None, timeout=None):
    return run([binary("ffmpeg"), "-nostdin", "-hide_banner", "-loglevel", "error", "-y", *map(str, args)], cwd, timeout)


def probe(path):
    return json.loads(run([binary("ffprobe"), "-v", "error", "-show_streams", "-show_format", "-of", "json", str(path)], timeout=60).stdout)


def media_paths(entries):
    paths = {}
    for entry in entries:
        p = Path(entry).expanduser().resolve(strict=True)
        files = sorted(p.rglob("*")) if p.is_dir() else [p]
        for f in files:
            if f.suffix.lower() in VIDEO and f.is_file():
                resolved = f.resolve()
                paths[str(resolved)] = resolved
        if p.is_file() and p.suffix.lower() not in VIDEO:
            raise ValueError(f"不支持的视频格式：{p.name}")
    if not paths:
        raise ValueError("没有找到游戏视频。")
    return list(paths.values())


def detect(path, length, window, stream):
    # Sparse scene detection runs locally. Long continuous shots remain searchable.
    result = run([binary("ffmpeg"), "-nostdin", "-hide_banner", "-v", "info", "-i", str(path),
                  "-map", f"0:{stream}", "-an", "-vf", "fps=4,scale=320:-2,select='gt(scene,0.30)',showinfo",
                  "-f", "null", "-"])
    cut_points = [0.0]
    for raw in re.findall(rb"pts_time:([0-9.]+)", result.stderr):
        t = float(raw)
        if t - cut_points[-1] >= 0.8 and length - t >= 0.8:
            cut_points.append(t)
    cut_points.append(length)
    for first, last in zip(cut_points, cut_points[1:]):
        count = math.ceil((last - first) / window)
        for i in range(count):
            yield first + (last - first) * i / count, first + (last - first) * (i + 1) / count


def endpoint(base, route):
    base = base.rstrip("/")
    if not base.startswith(("http://", "https://")):
        raise ValueError("模型地址必须以 http:// 或 https:// 开头。")
    return base + "/" + route


def nearly_black(frame):
    pixels = ff("-i", frame, "-frames:v", 1, "-vf", "scale=16:16",
                "-pix_fmt", "gray", "-f", "rawvideo", "pipe:1").stdout
    return len(pixels) == 256 and sum(p < 24 for p in pixels) >= 250


def annotate(project, frames):
    prompt = """这些图片来自同一游戏片段。请描述实际可见的颜色、对象、场景、动作和界面。看不清的内容不要猜。返回 JSON：
{"visual_description":"用简体中文具体描述画面","screen_text":["逐字抄录画面中可见的文字，没有则留空"],"scene_type":"other","characters":[],"actions":[],"weapons":[],"environment":[],"tags":[],"quality_score":0.5,"confidence_score":0.5}
scene_type 可选 combat 战斗、cutscene 剧情、weapon 武器展示、equipment 装备、exploration 探索、menu 菜单、loading 加载、black 黑屏、other 其他。无菜单条目或加载文字时请勿判为 menu 或 loading，只有全黑画面用 black。"""
    content = [{"type": "text", "text": prompt}]
    for frame in frames:
        payload = base64.b64encode(frame.read_bytes()).decode("ascii")
        content.append({"type": "image_url", "image_url": {"url": "data:image/jpeg;base64," + payload}})
    key = os.environ.get("STUDIO_VISION_KEY")
    with httpx.Client(timeout=120, trust_env=False) as client:
        response = client.post(endpoint(project.vision_url, "chat/completions"),
                               headers={"Authorization": f"Bearer {key}"} if key else {},
                               json={"model": project.vision_model, "messages": [{"role": "user", "content": content}],
                                     "temperature": 0.1, "max_tokens": 768})
    if response.is_error:
        raise RuntimeError(f"视觉模型返回 HTTP {response.status_code}，请检查地址、模型名称和密钥。")
    answer = response.json()["choices"][0]["message"]["content"]
    start, end = answer.find("{"), answer.rfind("}")
    if start < 0 or end < start:
        raise ValueError("视觉模型没有返回 JSON 描述。")
    obj = json.loads(answer[start:end + 1])
    desc = obj.get("visual_description")
    if not isinstance(desc, str) or not desc.strip():
        raise ValueError("视觉模型没有返回有效的镜头描述。")
    scene = str(obj.get("scene_type", "other")).strip().lower()
    recognized = obj.get("screen_text", [])
    visible_text = (" ".join(str(t) for t in recognized) if isinstance(recognized, list) else str(recognized)).casefold()
    # Small vision models sometimes label colored static frames as blank or loading.
    # Require explicit evidence before dropping playable material from the index.
    unconfirmed_loading = scene == "loading" and not re.search(r"\bloading\b|加载中|载入中|読み込み中|ロード中", visible_text)
    unconfirmed_menu = scene == "menu" and not re.search(
        r"start game|new game|continue game|main menu|resume game|开始游戏|继续游戏|退出游戏|返回主菜单|ニューゲーム|ゲームを始める",
        visible_text)
    unconfirmed_black = scene == "black" and not all(nearly_black(frame) for frame in frames)
    if scene not in SCENES or unconfirmed_loading or unconfirmed_menu or unconfirmed_black:
        scene = "other"
    out = {"visual_description": desc, "scene_type": scene}
    for field in ("characters", "actions", "weapons", "environment", "tags"):
        value = obj.get(field, [])
        out[field] = [str(x) for x in value] if isinstance(value, list) else [str(value)]
    for field in ("quality_score", "confidence_score"):
        out[field] = max(0.0, min(1.0, float(obj.get(field, 0.5))))
    return out


def analyze(project, paths, home, report):
    cache = home / "cache"
    cache.mkdir(exist_ok=True)
    shots = []
    for file_index, path in enumerate(paths):
        stat = path.stat()
        signature = [str(path), stat.st_size, stat.st_mtime_ns, project.vision_url, project.vision_model,
                     project.window, project.frames, "vision-v4"]
        key = hashlib.sha256(json.dumps(signature).encode()).hexdigest()
        store = cache / key
        store.mkdir(exist_ok=True)
        report(f"读取素材 {file_index + 1}/{len(paths)} · {path.name}")
        manifest = store / "manifest.json"
        if manifest.exists():
            meta = json.loads(manifest.read_text("utf-8"))
        else:
            info = probe(path)
            video = next((s for s in info["streams"] if s["codec_type"] == "video" and not s.get("disposition", {}).get("attached_pic")), None)
            length = float(info["format"].get("duration", 0))
            if video is None or length <= 0:
                raise ValueError(f"素材缺少可读取的视频流或时长：{path.name}")
            meta = {"intervals": list(detect(path, length, project.window, video["index"])),
                    "audio": any(s["codec_type"] == "audio" for s in info["streams"]),
                    "video_index": video["index"], "width": video["width"],
                    "height": video["height"], "fps": video["avg_frame_rate"],
                    "codec": video["codec_name"]}
            save(manifest, meta)
        for i, (start, end) in enumerate(meta["intervals"]):
            record = store / f"{i}.json"
            if not record.exists():
                report(f"识别素材 {file_index + 1}/{len(paths)} · 镜头 {i + 1}/{len(meta['intervals'])}")
                frames = []
                for k in range(project.frames):
                    target = store / f"{i}-{k}.jpg"
                    if not target.exists():
                        t = start + (end - start) * (k + 1) / (project.frames + 1)
                        ff("-ss", f"{t:.5f}", "-i", path, "-map", f"0:{meta['video_index']}", "-frames:v", 1,
                           "-vf", "scale=640:640:force_original_aspect_ratio=decrease", "-q:v", 4, target)
                    frames.append(target)
                data = annotate(project, frames)
                save(record, data)
            else:
                data = json.loads(record.read_text("utf-8"))
            shots.append(dict(data, id=f"{key}-{i}", path=str(path), name=path.name, start=start, end=end,
                              audio=meta["audio"], video_index=meta["video_index"], width=meta["width"],
                              height=meta["height"], thumbnail=f"{key}/{i}-0.jpg"))
    return shots


def save(path, obj):
    temp = path.with_suffix(path.suffix + ".tmp")
    temp.write_text(json.dumps(obj, ensure_ascii=False, indent=2), encoding="utf-8")
    temp.replace(path)


def body_text(script):
    # Break at natural pauses while preserving wording and punctuation.
    out = []
    for line in script.splitlines():
        for part in re.findall(r"[^。！？!?；;，,、]+[。！？!?；;，,、]*|[。！？!?；;，,、]+", line.strip()):
            part = part.strip()
            if part:
                if out and len(out[-1]) + len(part) <= 22 and out[-1][-1] not in "。！？!?；;":
                    out[-1] += part
                else:
                    out.append(part)
    return out


def words(text):
    return [m.group() for m in re.finditer(r"[\u3040-\u30ff\u3400-\u9fff\uac00-\ud7af]|[a-z0-9]+", text.casefold())]


def recording_cues(project, phrases, voice, duration):
    if project.recording_srt:
        source = Path(project.recording_srt).expanduser().read_text("utf-8-sig")
        items = []
        for block in re.split(r"\r?\n[ \t]*\r?\n", source.strip()):
            m = re.search(r"(\d+:\d\d:\d\d[,.]\d{3})\s*-->\s*(\d+:\d\d:\d\d[,.]\d{3})[^\n]*\n(.+)", block, re.S)
            if m:
                items.append((parse_stamp(m[1]), parse_stamp(m[2]), " ".join(m[3].splitlines())))
        if not items or any(not 0 <= a < b <= duration + 0.05 for a, b, _ in items) or any(
            a < prev_end for (_, prev_end, _), (a, _, _) in zip(items, items[1:])
        ):
            raise ValueError("录音 SRT 为空、时间重叠或超出录音时长。")
        if words("".join(x[2] for x in items)) != words("".join(phrases)):
            raise ValueError("录音 SRT 与文案文字不同。请修正后重试，或将文案换成录音实际文本。")
        return [dict(start=a, end=min(b, duration), text=t) for a, b, t in items]
    try:
        from faster_whisper import WhisperModel
    except ImportError as exc:
        raise ValueError("使用本人录音时，请提供已对齐的 SRT，或安装 faster-whisper 开启自动对齐。") from exc
    segments, _ = WhisperModel(project.whisper_model, device="cpu", compute_type="int8").transcribe(
        str(voice), word_timestamps=True, vad_filter=True, language=None)
    recognized = [(k, float(w.start), float(w.end)) for seg in segments for w in (seg.words or []) for k in words(w.word)]
    tokens = [words(p) for p in phrases]
    source = [k for phrase in tokens for k in phrase]
    alignment = SequenceMatcher(None, source, [x[0] for x in recognized], autojunk=False)
    matched = {i + n: j + n for i, j, length in alignment.get_matching_blocks() for n in range(length)}
    if alignment.ratio() < 0.75:
        raise ValueError("录音与文案差异较大，无法可靠对齐。请修正文案或提供已对齐的 SRT。")
    cues, pos = [], 0
    for phrase, chunk in zip(phrases, tokens):
        timed = [recognized[matched[i]] for i in range(pos, pos + len(chunk)) if i in matched]
        pos += len(chunk)
        if not timed or len(timed) / len(chunk) < 0.5:
            raise ValueError(f"无法可靠对齐这一句：{phrase}")
        start = max(timed[0][1], cues[-1]["end"] if cues else 0.0)
        end = min(duration, timed[-1][2])
        if end <= start:
            raise ValueError(f"录音对齐发生重叠，请提供 SRT：{phrase}")
        cues.append(dict(start=start, end=end, text=phrase))
    return cues


def parse_stamp(value):
    h, m, s = value.replace(",", ".").split(":")
    return int(h) * 3600 + int(m) * 60 + float(s)


def stamp(t):
    ms = round(t * 1000)
    return f"{ms//3600000:02}:{ms//60000%60:02}:{ms//1000%60:02},{ms%1000:03}"


def write_srt(cues, output):
    output.write_text("\n\n".join(f"{i}\n{stamp(c['start'])} --> {stamp(c['end'])}\n{c['text']}"
                                      for i, c in enumerate(cues, 1)) + "\n", encoding="utf-8")


def narration(project, work, report):
    phrases = body_text(project.script)
    voice = work / "voice.wav"
    if not phrases:
        raise ValueError("解说文案为空。")
    if project.voice_mode == "recording":
        path = audio_path(project.recording)
        ff("-i", path, "-vn", "-af", "highpass=f=65,afftdn=nf=-30,loudnorm=I=-16:TP=-2:LRA=9",
           "-ar", 48000, "-ac", 1, voice)
        duration = float(probe(voice)["format"]["duration"])
        report("对齐录音与文案")
        return recording_cues(project, phrases, voice, duration), duration
    cues = []
    elapsed = 0
    with wave.open(str(voice), "wb") as output:
        output.setparams((1, 2, 48000, 0, "NONE", "not compressed"))
        for i, phrase in enumerate(phrases):
            report(f"生成配音 · {i + 1}/{len(phrases)}")
            pcm = work / "phrase.pcm"
            events = []
            if project.voice_mode == "edge":
                raw = work / "phrase.mp3"
                async def speak():
                    service = edge_tts.Communicate(phrase, project.edge_voice, rate=f"{project.rate:+d}%")
                    with raw.open("wb") as f:
                        async for event in service.stream():
                            if event["type"] == "audio":
                                f.write(event["data"])
                            elif event["type"] == "SentenceBoundary":
                                events.append(event)
                asyncio.run(asyncio.wait_for(speak(), 60))
            else:
                raw = work / "phrase.aiff"
                run(["say", "-v", project.local_voice, "-r", str(round(185 * (1 + project.rate / 100))),
                     "-o", str(raw), "--", phrase], timeout=60)
            ff("-i", raw, "-ar", 48000, "-ac", 1, "-f", "s16le", pcm)
            data = pcm.read_bytes()
            if not data:
                raise ValueError(f"配音没有生成音频：{phrase}")
            end = elapsed + len(data) // 2
            start_time, end_time = elapsed / 48000, end / 48000
            if events:
                first = min(x["offset"] for x in events) / 1e7
                last = max(x["offset"] + x["duration"] for x in events) / 1e7
                if 0 <= first < last and start_time + first < end_time:
                    start_time += first
                    end_time = min(end_time, elapsed / 48000 + last)
            cues.append(dict(start=start_time, end=end_time, text=phrase))
            output.writeframes(data)
            output.writeframes(b"\0" * 11520)
            elapsed = end + 5760
    return cues, elapsed / 48000


def audio_path(value):
    if not value.strip():
        raise ValueError("请填写音频文件路径。")
    p = Path(value).expanduser().resolve(strict=True)
    if not p.is_file() or p.suffix.lower() not in AUDIO:
        raise ValueError(f"不支持的音频文件：{p.name}")
    return p

CONCEPTS = {
    "combat": "战斗 格斗 敌人 攻击 连招 格挡 闪避 头目 首领 反击 boss combat fight",
    "cutscene": "剧情 故事 对话 过场 演出 角色 cutscene story",
    "weapon": "武器 刀剑 枪械 攻击 兵器 招式 weapon sword",
    "equipment": "装备 护甲 道具 背包 属性 升级 equipment armor inventory",
    "exploration": "探索 地图 场景 环境 行走 风景 跑图 exploration map",
}


def vector(text):
    raw = words(text)
    return Counter(raw + [a + b for a, b in zip(raw, raw[1:])])


def cosine(a, b):
    if not a or not b:
        return 0.0
    return sum(a[k] * b.get(k, 0) for k in a) / math.sqrt(sum(x*x for x in a.values()) * sum(x*x for x in b.values()))


def embedding_vectors(project, texts):
    key = os.environ.get("STUDIO_EMBEDDING_KEY") or (
        os.environ.get("STUDIO_VISION_KEY") if project.embedding_url.rstrip("/") == project.vision_url.rstrip("/") else None)
    with httpx.Client(timeout=90, trust_env=False) as client:
        for i in range(0, len(texts), 32):
            batch = texts[i:i + 32]
            response = client.post(endpoint(project.embedding_url, "embeddings"),
                                   headers={"Authorization": f"Bearer {key}"} if key else {},
                                   json={"model": project.embedding_model, "input": batch})
            if response.is_error:
                raise RuntimeError(f"向量模型返回 HTTP {response.status_code}。")
            records = sorted(response.json()["data"], key=lambda item: item["index"])
            if len(batch) != len(records):
                raise ValueError("向量模型返回的条数有误。")
            for item in records:
                yield dict(enumerate(item["embedding"]))


def shot_text(shot):
    return " ".join([shot["visual_description"], CONCEPTS.get(shot["scene_type"], "")] +
                    [t for k in ("characters", "actions", "weapons", "environment", "tags") for t in shot[k]])


def make_plan(project, shots, cues, duration, home, report):
    eligible = [s for s in shots if s["scene_type"] not in EXCLUDED]
    if not eligible:
        raise ValueError("所有镜头都被标记为菜单、加载或黑屏，请检查素材或视觉模型。")
    target = round(duration * FPS)
    excerpts = [c["text"] for c in cues]
    if project.embedding_model:
        report("建立语义向量索引")
        folder = home / "embeddings"
        folder.mkdir(exist_ok=True)

        def cached(texts):
            keys = [hashlib.sha256(json.dumps([project.embedding_url, project.embedding_model, t]).encode()).hexdigest() for t in texts]
            files = [folder / f"{key}.json" for key in keys]
            missing = {f: t for f, t in zip(files, texts) if not f.exists()}
            for f, value in zip(missing, embedding_vectors(project, list(missing.values()))):
                save(f, list(value.values()))
            return [dict(enumerate(json.loads(f.read_text("utf-8")))) for f in files]

        shot_vec = cached([shot_text(s) for s in eligible])
        cue_vec = cached(excerpts)
    else:
        shot_vec = [vector(shot_text(s)) for s in eligible]
        cue_vec = [vector(t) for t in excerpts]
    used = {}
    timeline = []
    mark = 0
    goal = PRESETS[project.preset][1] * FPS
    while mark < target:
        cue = 0
        for idx, c in enumerate(cues):
            if c["start"] * FPS <= mark + FPS / 3:
                cue = idx
            else:
                break
        desired = min(target - mark, goal)
        # Keep each edit centered on the active narration, without cutting on every subtitle.
        for c in cues[cue + 1:]:
            boundary = round(c["start"] * FPS) - mark
            if boundary >= desired * 0.65:
                if boundary <= desired * 1.25:
                    desired = min(boundary, target - mark)
                break
        candidates = []
        for index, s in enumerate(eligible):
            first = used.get(s["id"], 0)
            capacity = math.floor((s["end"] - s["start"]) * FPS + 1e-6) - first
            if capacity < min(desired, FPS):
                continue
            # Reuse unused ranges only when useful; no overlap with prior edits.
            semantic = cosine(cue_vec[cue], shot_vec[index])
            emphasis = {"precise": 0.86, "mix": 0.67, "cinema": 0.50}[project.match_mode]
            quality = (s["quality_score"] + s["confidence_score"]) / 2
            score = semantic * emphasis + quality * (1 - emphasis) * 0.65
            score += min(capacity / desired, 1.0) * 0.075
            if first:
                score -= 0.12
            if mark < 8 * FPS and s["scene_type"] == "combat":
                score += 0.04
            candidates.append((score, semantic, capacity, first, s))
        if not candidates:
            raise ValueError(f"可用镜头不足以覆盖 {duration:.1f} 秒配音。已规划 {mark / FPS:.1f} 秒，请增加素材或缩短文案。")
        candidates.sort(key=lambda x: x[0], reverse=True)
        _, semantic, capacity, first, shot = candidates[0]
        frames = min(capacity, desired)
        used[shot["id"]] = first + frames
        timeline.append(dict(shot_id=shot["id"], offset=first, frames=frames, at=mark,
                             text=excerpts[cue], similarity=round(semantic, 3),
                             review=semantic < (0.38 if project.embedding_model else 0.15) or shot["confidence_score"] < 0.5,
                             candidates=[x[4]["id"] for x in candidates[1:7]]))
        mark += frames
    return timeline


def replace_edits(plan, edits):
    shots = {s["id"]: s for s in plan["shots"]}
    timeline = [dict(row) for row in plan["timeline"]]
    occupied = {}
    for index, shot_id in edits.items():
        if not 0 <= index < len(timeline) or shot_id not in shots:
            raise ValueError("替换镜头不存在。")
    changes = {index: shot_id for index, shot_id in edits.items() if timeline[index]["shot_id"] != shot_id}
    for index, row in enumerate(timeline):
        if index not in changes:
            occupied.setdefault(row["shot_id"], []).append((row["offset"], row["offset"] + row["frames"]))
    for index, shot_id in sorted(changes.items()):
        row, s = timeline[index], shots[shot_id]
        spans = occupied.setdefault(shot_id, [])
        offset = 0
        for start, end in sorted(spans):
            if offset + row["frames"] <= start:
                break
            offset = max(offset, end)
        size = math.floor((s["end"] - s["start"]) * FPS + 1e-6)
        if s["scene_type"] in EXCLUDED or offset + row["frames"] > size:
            raise ValueError(f"替换镜头时长不足、不可用或与其他镜头重复：{s['name']} · {s['start']:.1f}s")
        spans.append((offset, offset + row["frames"]))
        row.update(shot_id=shot_id, offset=offset, review=True, similarity=None,
                   candidates=[row["shot_id"], *[key for key in row["candidates"] if key != shot_id]])
    return dict(plan, timeline=timeline)


def duck_commands(cues, duration):
    ranges = []
    for cue in cues:
        start = max(0, cue["start"] - 0.08)
        end = min(duration, cue["end"] + 0.13)
        if ranges and start <= ranges[-1][1]:
            ranges[-1][1] = max(ranges[-1][1], end)
        else:
            ranges.append([start, end])
    events = []
    for start, end in ranges:
        events.append(f"{start:.6f} volume@bed volume 0.45;")
        events.append(f"{end:.6f} volume@bed volume 1;")
    return "\n".join(events)


def render(project, plan, work, report):
    shots = {s["id"]: s for s in plan["shots"]}
    _, _, width, height = PRESETS[project.preset]
    files = []
    duration = sum(r["frames"] for r in plan["timeline"]) / FPS
    for i, row in enumerate(plan["timeline"]):
        report(f"渲染镜头 · {i + 1}/{len(plan['timeline'])}")
        shot = shots[row["shot_id"]]
        start = shot["start"] + row["offset"] / FPS
        length = row["frames"] / FPS
        file = f"clip-{i:05}.mkv"
        effect = (f"fps={FPS},scale={width}:{height}:force_original_aspect_ratio=decrease:"
                  f"force_divisible_by=2,pad={width}:{height}:(ow-iw)/2:(oh-ih)/2,setsar=1,"
                  "format=yuv420p,tpad=stop_mode=clone:stop_duration=1")
        if project.fades and i == 0:
            effect += ",fade=in:0:6"
        if project.fades and i == len(plan["timeline"]) - 1:
            effect += f",fade=out:{max(0, row['frames'] - 8)}:8"
        args = ["-ss", f"{start:.7f}", "-i", shot["path"]]
        if shot["audio"]:
            audio_args = ["-map", "0:a:0", "-af", "aresample=48000,apad"]
        else:
            args += ["-f", "lavfi", "-i", "anullsrc=r=48000:cl=stereo"]
            audio_args = ["-map", "1:a:0"]
        ff(*args, "-map", f"0:{shot['video_index']}", *audio_args, "-vf", effect,
           "-t", f"{length:.9f}", "-ac", 2, "-ar", 48000, "-c:a", "pcm_s16le",
           "-c:v", "libx264", "-preset", "ultrafast", "-crf", 17, file, cwd=work)
        files.append((file, length))
    (work / "concat.txt").write_text("".join(f"file '{f}'\nduration {length:.9f}\n" for f, length in files), encoding="ascii")
    report("混合配音、游戏原声和配乐，烧录字幕")
    args = ["-f", "concat", "-safe", "1", "-i", "concat.txt", "-i", "voice.wav"]
    limit = f"aformat=sample_rates=48000:channel_layouts=stereo,apad=whole_dur={duration:.8f},atrim=duration={duration:.8f}"
    filters = [f"[0:a]{limit},volume={project.game_volume / 100}[game]",
               f"[1:a]{limit}[voice]"]
    bed = "[game]"
    if project.music:
        ff("-stream_loop", "-1", "-i", audio_path(project.music), "-vn", "-t", f"{duration:.8f}",
           "-ar", 48000, "-ac", 2, "music-bed.wav", cwd=work, timeout=max(60, duration * 2))
        args += ["-i", "music-bed.wav"]
        filters += [f"[2:a]{limit},volume={project.music_volume / 100},"
                    f"afade=t=in:d=0.3,afade=t=out:st={max(0, duration-1):.6f}:d=1[music]",
                    "[game][music]amix=inputs=2:normalize=0:duration=first[bed]"]
        bed = "[bed]"
    (work / "duck.txt").write_text(duck_commands(plan["cues"], duration), encoding="ascii")
    filters += [f"{bed}asendcmd=f=duck.txt,volume@bed=1[ducked]",
                "[voice][ducked]amix=inputs=2:normalize=0:duration=first,alimiter=limit=0.95:level=false[mix]"]
    ff(*args, "-filter_complex_threads", 1, "-filter_complex", ";".join(filters), "-map", "[mix]",
       "-vn", "-t", f"{duration:.9f}", "-c:a", "pcm_s16le", "mix.wav", cwd=work,
       timeout=max(60, duration * 2))
    args = ["-f", "concat", "-safe", "1", "-i", "concat.txt", "-i", "mix.wav"]
    style = "FontName=PingFang SC" if os.sys.platform == "darwin" else "FontName=Microsoft YaHei"
    style += ",FontSize=22,Outline=2,Shadow=0,MarginV=28,Alignment=2"
    if project.burn_subtitles:
        args += ["-vf", f"subtitles=filename=subtitles.srt:force_style='{style}'"]
    encoding = (["-c:v", "h264_videotoolbox", "-b:v", "12M"] if project.hardware
                else ["-c:v", "libx264", "-preset", "veryfast", "-crf", "19"])
    ff(*args, "-map", "0:v:0", "-map", "1:a:0",
       "-t", f"{duration:.9f}", "-r", FPS, *encoding, "-pix_fmt", "yuv420p", "-c:a", "aac",
       "-b:a", "192k", "-movflags", "+faststart", "pending.mp4", cwd=work, timeout=max(90, duration * 8))
    result = probe(work / "pending.mp4")
    if not {"audio", "video"} <= {s["codec_type"] for s in result["streams"]}:
        raise RuntimeError("导出检查失败：成品缺少音频或视频轨。")
    (work / "pending.mp4").replace(work / "final.mp4")
    for name, _ in files:
        (work / name).unlink()
    for name in ("concat.txt", "phrase.mp3", "phrase.aiff", "phrase.pcm", "music-bed.wav", "duck.txt", "mix.wav"):
        (work / name).unlink(missing_ok=True)


def produce(project, home, work, report, previous=None, edits=None):
    work.mkdir(parents=True)
    if previous:
        plan = json.loads((previous / "timeline.json").read_text("utf-8"))
        plan = replace_edits(plan, edits or {})
        for name in ("voice.wav", "subtitles.srt"):
            shutil.copyfile(previous / name, work / name)
    else:
        paths = media_paths(project.media)
        cues, duration = narration(project, work, report)
        write_srt(cues, work / "subtitles.srt")
        shots = analyze(project, paths, home, report)
        report("按文案、画质和镜头覆盖规划剪辑")
        timeline = make_plan(project, shots, cues, duration, home, report)
        plan = dict(fps=FPS, duration=duration, cues=cues, shots=shots, timeline=timeline)
    save(work / "timeline.json", plan)
    render(project, plan, work, report)
