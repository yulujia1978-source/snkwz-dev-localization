from contextlib import asynccontextmanager, contextmanager
import json
import os
from pathlib import Path
import re
import sqlite3
from threading import Event, Thread
import time
import traceback
from typing import Literal
from uuid import uuid4

from fastapi import FastAPI, HTTPException, Request
from fastapi.responses import FileResponse, JSONResponse
from pydantic import BaseModel, Field
from starlette.middleware.trustedhost import TrustedHostMiddleware

from pipeline import ROOT, PRESETS, binary, produce, replace_edits

DATA = Path(os.environ.get("STUDIO_DATA", ROOT / "data")).expanduser().resolve()
DB = DATA / "studio.sqlite3"
WAKE = Event()
STOP = Event()


class Project(BaseModel):
    name: str = Field(min_length=1, max_length=150)
    media: list[str] = Field(default_factory=list, max_length=1000)
    script: str = Field(default="", max_length=50000)
    preset: Literal["review", "action", "story", "short"] = "review"
    match_mode: Literal["precise", "mix", "cinema"] = "mix"
    vision_url: str = "http://127.0.0.1:11434/v1"
    vision_model: str = "qwen2.5vl:3b"
    embedding_url: str = "http://127.0.0.1:11434/v1"
    embedding_model: str = ""
    window: int = Field(default=8, ge=3, le=30)
    frames: int = Field(default=2, ge=1, le=5)
    voice_mode: Literal["edge", "recording", "local"] = "edge"
    edge_voice: str = "zh-CN-YunyangNeural"
    local_voice: str = "Tingting"
    rate: int = Field(default=0, ge=-40, le=50)
    recording: str = ""
    recording_srt: str = ""
    whisper_model: str = "small"
    music: str = ""
    game_volume: int = Field(default=25, ge=0, le=100)
    music_volume: int = Field(default=12, ge=0, le=100)
    burn_subtitles: bool = True
    fades: bool = True
    hardware: bool = False


class Recut(BaseModel):
    source: str
    edits: dict[int, str]


@contextmanager
def db():
    con = sqlite3.connect(DB, timeout=15)
    con.row_factory = sqlite3.Row
    try:
        with con:
            yield con
    finally:
        con.close()


def init():
    DATA.mkdir(parents=True, exist_ok=True)
    with db() as con:
        con.execute("PRAGMA journal_mode=WAL")
        con.executescript("""
            CREATE TABLE IF NOT EXISTS projects (
                id TEXT PRIMARY KEY, config TEXT NOT NULL, updated REAL NOT NULL
            );
            CREATE TABLE IF NOT EXISTS jobs (
                id TEXT PRIMARY KEY, project TEXT NOT NULL, config TEXT NOT NULL,
                status TEXT NOT NULL, message TEXT NOT NULL, created REAL NOT NULL,
                source TEXT, edits TEXT
            );
        """)
        con.execute("UPDATE jobs SET status='failed', message=? WHERE status='running'",
                    ("上次运行被中断。可重新提交，已保存的镜头分析会复用。",))


def project_dir(pid):
    return DATA / pid


def valid_id(i):
    if not re.fullmatch("[0-9a-f]{32}", i):
        raise HTTPException(404, "记录不存在")
    return i


def job_dir(row):
    return project_dir(row["project"]) / "jobs" / row["id"]


def report(jid, message, status=None):
    with db() as con:
        if status:
            con.execute("UPDATE jobs SET status=?,message=? WHERE id=?", (status, message, jid))
        else:
            con.execute("UPDATE jobs SET message=? WHERE id=?", (message, jid))


def worker():
    while not STOP.is_set():
        with db() as con:
            con.execute("BEGIN IMMEDIATE")
            job = con.execute("SELECT * FROM jobs WHERE status='queued' ORDER BY created LIMIT 1").fetchone()
            if job:
                con.execute("UPDATE jobs SET status='running',message=? WHERE id=?", ("启动制作", job["id"]))
        if not job:
            WAKE.wait(1)
            WAKE.clear()
            continue
        home = project_dir(job["project"])
        work = job_dir(job)
        try:
            source = work.parent / job["source"] if job["source"] else None
            produce(Project.model_validate_json(job["config"]), home, work,
                    lambda message: report(job["id"], message), source,
                    {int(k): v for k, v in (json.loads(job["edits"] or "{}") or {}).items()})
            report(job["id"], "制作完成", "done")
        except Exception as exc:
            work.mkdir(parents=True, exist_ok=True)
            (work / "error.log").write_text(traceback.format_exc(), "utf-8")
            report(job["id"], str(exc)[:3400] or type(exc).__name__, "failed")


@asynccontextmanager
async def lifespan(app):
    init()
    STOP.clear()
    thread = Thread(target=worker, daemon=True)
    thread.start()
    yield
    STOP.set()
    WAKE.set()


app = FastAPI(title="SNKWZ AI Studio", lifespan=lifespan)
app.add_middleware(TrustedHostMiddleware, allowed_hosts=["localhost", "127.0.0.1", "[::1]"])


@app.middleware("http")
async def local_writes(request: Request, call_next):
    if request.method in {"POST", "PUT", "DELETE"}:
        origin = request.headers.get("origin")
        host = request.headers.get("host")
        if (origin and origin != f"http://{host}") or request.headers.get("sec-fetch-site") == "cross-site":
            return JSONResponse({"detail": "仅接受来自本地工作台的请求。"}, status_code=403)
        if not request.headers.get("content-type", "").startswith("application/json"):
            return JSONResponse({"detail": "需要 JSON 请求。"}, status_code=415)
    return await call_next(request)


def read_project(con, pid):
    row = con.execute("SELECT * FROM projects WHERE id=?", (valid_id(pid),)).fetchone()
    if not row:
        raise HTTPException(404, "项目不存在")
    return row


def read_job(con, jid):
    row = con.execute("SELECT * FROM jobs WHERE id=?", (valid_id(jid),)).fetchone()
    if not row:
        raise HTTPException(404, "任务不存在")
    return row


@app.get("/")
def index():
    return FileResponse(ROOT / "web/index.html")


@app.get("/assets/{name}")
def static(name: Literal["studio.js", "style.css"]):
    return FileResponse(ROOT / "web" / name, media_type="text/javascript" if name.endswith(".js") else "text/css")


@app.get("/api/system")
def system():
    tools = {}
    for name in ("ffmpeg", "ffprobe"):
        try:
            tools[name] = binary(name)
        except ValueError:
            tools[name] = None
    return {"tools": tools, "presets": PRESETS, "vision_key": bool(os.environ.get("STUDIO_VISION_KEY")),
            "local_voice": os.sys.platform == "darwin",
            "default_embedding": os.environ.get("STUDIO_DEFAULT_EMBEDDING", "")}


@app.get("/api/projects")
def projects():
    with db() as con:
        rows = con.execute("SELECT * FROM projects ORDER BY updated DESC").fetchall()
        return [{"id": r["id"], "name": json.loads(r["config"])["name"]} for r in rows]


@app.post("/api/projects")
def create(project: Project):
    pid = uuid4().hex
    with db() as con:
        con.execute("INSERT INTO projects VALUES (?,?,?)", (pid, project.model_dump_json(), time.time()))
    return {"id": pid}


@app.get("/api/projects/{pid}")
def detail(pid: str):
    with db() as con:
        p = read_project(con, pid)
        jobs = con.execute("SELECT id,status,message,created FROM jobs WHERE project=? ORDER BY created DESC", (pid,)).fetchall()
        return {"config": json.loads(p["config"]), "jobs": [dict(job) for job in jobs]}


@app.put("/api/projects/{pid}")
def update(pid: str, project: Project):
    with db() as con:
        read_project(con, pid)
        con.execute("UPDATE projects SET config=?,updated=? WHERE id=?", (project.model_dump_json(), time.time(), pid))
    return {"id": pid}


def enqueue(con, pid, config, source=None, edits=None):
    if con.execute("SELECT id FROM jobs WHERE project=? AND status IN ('queued','running')", (pid,)).fetchone():
        raise HTTPException(409, "该项目已有排队或运行的任务")
    jid = uuid4().hex
    con.execute("INSERT INTO jobs VALUES (?,?,?,?,?,?,?,?)",
                (jid, pid, config, "queued", "等待制作", time.time(), source, json.dumps(edits or {})))
    return {"id": jid}


@app.post("/api/projects/{pid}/run")
def launch(pid: str):
    with db() as con:
        con.execute("BEGIN IMMEDIATE")
        row = read_project(con, pid)
        p = Project.model_validate_json(row["config"])
        if not p.script.strip() or not p.media or not p.vision_model.strip():
            raise HTTPException(400, "请填写素材路径、解说文案、视觉模型名称。")
        try:
            binary("ffmpeg")
            binary("ffprobe")
        except ValueError as exc:
            raise HTTPException(400, str(exc)) from exc
        result = enqueue(con, pid, row["config"])
    WAKE.set()
    return result


@app.post("/api/projects/{pid}/recut")
def recut(pid: str, request: Recut):
    with db() as con:
        con.execute("BEGIN IMMEDIATE")
        read_project(con, pid)
        old = read_job(con, request.source)
        if old["project"] != pid or old["status"] != "done":
            raise HTTPException(400, "只能从本项目已完成的任务替换镜头。")
        try:
            plan = json.loads((job_dir(old) / "timeline.json").read_text("utf-8"))
            replace_edits(plan, request.edits)
        except ValueError as exc:
            raise HTTPException(400, str(exc)) from exc
        result = enqueue(con, pid, old["config"], old["id"], request.edits)
    WAKE.set()
    return result


@app.get("/api/jobs/{jid}")
def job(jid: str):
    with db() as con:
        row = read_job(con, jid)
        return {k: row[k] for k in ("id", "project", "status", "message", "created")}


@app.get("/api/jobs/{jid}/files/{name}")
def artifact(jid: str, name: Literal["final.mp4", "timeline.json", "subtitles.srt", "voice.wav", "error.log"]):
    with db() as con:
        row = read_job(con, jid)
    path = job_dir(row) / name
    if not path.is_file() or (name != "error.log" and row["status"] != "done"):
        raise HTTPException(404, "文件尚不可用")
    return FileResponse(path)


@app.get("/api/projects/{pid}/thumbs/{key}/{image}")
def thumbnail(pid: str, key: str, image: str):
    if not re.fullmatch("[0-9a-f]{64}", key) or not re.fullmatch(r"[0-9]+-[0-4]\.jpg", image):
        raise HTTPException(404)
    path = project_dir(valid_id(pid)) / "cache" / key / image
    if not path.is_file():
        raise HTTPException(404)
    return FileResponse(path, media_type="image/jpeg")
