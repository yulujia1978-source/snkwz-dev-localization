"""Generate temporary video and audio fixtures and exercise the real local API."""
import argparse
import base64
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
from pathlib import Path
import subprocess
import tempfile
from threading import Thread
import time

from fastapi.testclient import TestClient
from pipeline import binary, ff, probe, write_srt


class VisionFixture(BaseHTTPRequestHandler):
    calls = 0

    def do_POST(self):
        assert self.path == "/v1/chat/completions"
        payload = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        frames = payload["messages"][0]["content"][1:]
        assert len(frames) == 2
        jpg = base64.b64decode(frames[0]["image_url"]["url"].split(",")[1])
        rgb = subprocess.check_output(
            [binary("ffmpeg"), "-hide_banner", "-loglevel", "error", "-i", "pipe:0",
             "-vf", "scale=1:1", "-pix_fmt", "rgb24", "-f", "rawvideo", "pipe:1"], input=jpg)
        index = rgb.index(max(rgb))
        scene, description = [("combat", "红色战斗画面"), ("equipment", "绿色装备画面"),
                              ("exploration", "蓝色地图探索画面")][index]
        answer = json.dumps(dict(scene_type=scene, visual_description=description, quality_score=0.9,
                                 confidence_score=0.95, tags=[description]), ensure_ascii=False)
        data = json.dumps({"choices": [{"message": {"content": answer}}]}).encode()
        VisionFixture.calls += 1
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, *args):
        pass


def test(folder, model_url, model_name, live, edge, embedding):
    os.environ["STUDIO_DATA"] = str(folder / "data")
    from server import app
    media = folder / "样本录像"
    media.mkdir()
    red = "color=red:s=320x180:d=5"
    blue = "color=blue:s=320x180:d=8"
    green = "color=green:s=320x180:d=8"
    if live:
        # Draw original game-like test scenes for the real model. Plain colors are
        # useful for deterministic protocol tests but contain no visual context.
        font = "drawtext=text="
        red = ("color=0x24121a:s=320x180:d=5,drawgrid=w=26:h=26:color=0x6a3947@0.6,"
               "drawbox=x=0:y=133:w=320:h=47:color=0x4b3c5c:t=fill,"
               "drawbox=x=93:y=94:w=21:h=40:color=orange:t=fill,"
               "drawbox=x=185:y=79:w=37:h=55:color=yellow:t=fill,"
               "drawbox=x=108:y=106:w=68:h=6:color=white:t=fill,"
               "drawbox=x=15:y=24:w=126:h=7:color=red:t=fill,"
               "drawbox=x=180:y=24:w=126:h=7:color=red:t=fill,"
               + font + "ARENA DUEL:x=112:y=7:fontcolor=white:fontsize=13")
        blue = ("color=0x397fa6:s=320x180:d=8,drawbox=x=0:y=98:w=320:h=82:color=0x427548:t=fill,"
                "drawbox=x=5:y=108:w=297:h=36:color=0x22689b:t=fill,"
                "drawbox=x=102:y=90:w=30:h=72:color=0x9d7e53:t=fill,"
                "drawbox=x=8:y=11:w=81:h=55:color=white@0.65:t=fill,"
                "drawbox=x=42:y=33:w=15:h=15:color=red:t=fill,"
                + font + "FOREST ROUTE:x=178:y=12:fontcolor=white:fontsize=13")
        green = ("color=0x25483c:s=320x180:d=8,drawgrid=w=58:h=54:color=0xa0b887,"
                 "drawbox=x=31:y=66:w=146:h=8:color=white:t=fill,"
                 + font + "GEAR TRAINING ROOM:x=54:y=18:fontcolor=white:fontsize=17")
    ff("-f", "lavfi", "-i", red,
       "-f", "lavfi", "-i", blue,
       "-f", "lavfi", "-i", "sine=frequency=440",
       "-filter_complex", "[0:v][1:v]concat=n=2:v=1:a=0[v]", "-map", "[v]", "-map", "2:a",
       "-t", 13, "-c:v", "libx264", "-c:a", "aac", media / "转场.mp4")
    ff("-f", "lavfi", "-i", green, "-c:v", "libx264", media / "备用.mp4")
    narration = folder / "录音.wav"
    music = folder / "配乐.wav"
    srt = folder / "录音.srt"
    # Fractional durations catch render drift between subtitle, picture, and voice.
    ff("-f", "lavfi", "-i", "sine=frequency=800:duration=5.47", narration)
    ff("-f", "lavfi", "-i", "sine=frequency=210:duration=1", music)
    lines = ("红色竞技场决斗。", "蓝色河流和森林路线。") if live else ("红色战斗画面。", "蓝色地图探索画面。")
    write_srt([dict(start=0.1, end=2.58, text=lines[0]),
               dict(start=2.7, end=5.22, text=lines[1])], srt)
    config = dict(name="导出测试", script="".join(lines), media=[str(media)],
                  vision_url=model_url, vision_model=model_name, voice_mode="recording",
                  recording=str(narration), recording_srt=str(srt), music=str(music), preset="action",
                  match_mode="precise", window=8,
                  embedding_url=model_url, embedding_model=embedding)

    with TestClient(app, base_url="http://localhost") as client:
        def request(method, path, body=None):
            response = client.request(method, path, json=body)
            assert response.is_success, (response.status_code, response.text)
            return response

        def finish(jid):
            stop = time.monotonic() + 360
            while time.monotonic() < stop:
                job = request("GET", f"/api/jobs/{jid}").json()
                if job["status"] == "failed":
                    raise AssertionError(request("GET", f"/api/jobs/{jid}/files/error.log").text)
                if job["status"] == "done":
                    return
                time.sleep(0.2)
            raise TimeoutError(job)

        assert "开始智能剪辑" in request("GET", "/").text
        pid = request("POST", "/api/projects", config).json()["id"]
        prefix = f"/api/projects/{pid}"
        jid = request("POST", prefix + "/run", {}).json()["id"]
        finish(jid)
        files = f"/api/jobs/{jid}/files/"
        plan = request("GET", files + "timeline.json").json()
        matches = {s["id"]: s for s in plan["shots"]}
        print("场景识别", [(s["name"], s["start"], s["scene_type"], s["visual_description"]) for s in matches.values()])
        print("匹配", [(r["text"], matches[r["shot_id"]]["visual_description"]) for r in plan["timeline"]])
        if not live:
            assert {s["scene_type"] for s in matches.values()} == {"combat", "exploration", "equipment"}, matches
            assert [matches[r["shot_id"]]["scene_type"] for r in plan["timeline"]] == ["combat", "exploration"], plan["timeline"]
        assert "00:00:02,700" in request("GET", files + "subtitles.srt").text
        video = folder / "output.mp4"
        video.write_bytes(request("GET", files + "final.mp4").content)
        meta = probe(video)
        assert {s["codec_name"] for s in meta["streams"]} == {"h264", "aac"}
        assert abs(float(meta["format"]["duration"]) - plan["duration"]) < 0.09, meta["format"]
        ff("-i", video, "-f", "null", "-")
        ranged = client.get(files + "final.mp4", headers={"Range": "bytes=0-23"})
        assert ranged.status_code == 206 and len(ranged.content) == 24
        calls = VisionFixture.calls
        if not live:
            green = next(s["id"] for s in matches.values() if s["scene_type"] == "equipment")
            revised = request("POST", prefix + "/recut", {"source": jid, "edits": {"1": green}}).json()["id"]
            finish(revised)
            revision = request("GET", f"/api/jobs/{revised}/files/timeline.json").json()
            assert revision["timeline"][1]["shot_id"] == green
            repeat = request("POST", prefix + "/run", {}).json()["id"]
            finish(repeat)
            assert VisionFixture.calls == calls
        if edge:
            request("PUT", prefix, dict(config, voice_mode="edge"))
            voiced = request("POST", prefix + "/run", {}).json()["id"]
            finish(voiced)
            assert len(request("GET", f"/api/jobs/{voiced}/files/voice.wav").content) > 48000
            if not live:
                assert VisionFixture.calls == calls
        print("通过：多素材导入、镜头检测与匹配、字幕、混音、MP4 解码、浏览器预览范围请求"
              + ("、镜头替换、分析缓存" if not live else "") + ("、实时 Edge TTS" if edge else ""))


if __name__ == "__main__":
    args = argparse.ArgumentParser()
    args.add_argument("--edge", action="store_true", help="额外测试真实联网 Edge TTS")
    args.add_argument("--vision-url", help="改用已运行的真实视觉模型接口")
    args.add_argument("--vision-model", default="qwen2.5vl:3b")
    args.add_argument("--embedding-model", default="", help="对真实接口同时测试向量检索")
    params = args.parse_args()
    fixture = ThreadingHTTPServer(("127.0.0.1", 0), VisionFixture)
    Thread(target=fixture.serve_forever, daemon=True).start()
    try:
        with tempfile.TemporaryDirectory(prefix="snkwz-smoke-") as tmp:
            test(Path(tmp), params.vision_url or f"http://127.0.0.1:{fixture.server_port}/v1",
                 params.vision_model if params.vision_url else "test-only", bool(params.vision_url),
                 params.edge, params.embedding_model)
    finally:
        fixture.shutdown()
