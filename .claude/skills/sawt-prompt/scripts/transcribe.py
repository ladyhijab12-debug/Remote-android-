#!/usr/bin/env python3
"""
Transcribe a voice note to text with Atlas Cloud (xai/stt-v1).

Usage:
  python3 transcribe.py <audio_or_video_file> [--language ar|fr|en] [--out transcript.txt]

- Converts any input (ogg/opus/m4a/mp4/wav...) to mono 16 kHz mp3 with ffmpeg first,
  because WhatsApp/Telegram voice notes (opus) are not always accepted as-is.
- Prints the transcript to stdout (and writes it to --out if given).
- Engine 1: Atlas Cloud. Auth: ATLASCLOUD_API_KEY if set; otherwise a dummy key is
  sent and an authenticating proxy (if present) replaces it.
- Engine 2 (fallback, or --engine local): faster-whisper on this machine
  (pip install faster-whisper; downloads the model from huggingface.co once).
"""
import argparse
import json
import os
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.request

BASE = "https://api.atlascloud.ai/api/v1"
UA = "voice-to-prompt-skill/1.0"  # a real UA is required; urllib's default is blocked


class EngineError(RuntimeError):
    pass


def fail(msg):
    raise EngineError(msg)


def key() -> str:
    return os.environ.get("ATLASCLOUD_API_KEY") or "sk-dummy"


def to_mp3(src: str) -> str:
    dst = os.path.join(tempfile.mkdtemp(), "voice.mp3")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", src,
                    "-vn", "-ac", "1", "-ar", "16000", "-b:a", "64k", dst], check=True)
    return dst


def upload(path: str) -> str:
    out = subprocess.run(
        ["curl", "-s", "-X", "POST", f"{BASE}/model/uploadMedia",
         "-H", f"Authorization: Bearer {key()}", "-H", f"User-Agent: {UA}",
         "-F", f"file=@{path}"],
        capture_output=True, text=True, check=True).stdout
    try:
        data = (json.loads(out) or {}).get("data") or {}
    except ValueError:
        fail(f"upload failed: {out[:300]}")
    url = data.get("download_url") or data.get("url")
    if not url:
        fail(f"upload failed: {out[:300]}")
    return url


def call(path: str, payload: dict | None = None) -> dict:
    h = {"Authorization": f"Bearer {key()}", "User-Agent": UA}
    data = None
    if payload is not None:
        h["Content-Type"] = "application/json"
        data = json.dumps(payload).encode()
    req = urllib.request.Request(BASE + path, data=data, headers=h,
                                 method="POST" if data else "GET")
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            return json.load(r)
    except urllib.error.HTTPError as e:
        body = e.read().decode(errors="replace")
        try:
            return json.loads(body)
        except ValueError:
            fail(f"{path} -> HTTP {e.code}: {body[:300]}")


def transcribe(audio_url: str, language: str | None, timeout_s: int = 600) -> dict:
    body = {"model": "xai/stt-v1", "audio": audio_url}
    if language:
        body["language"] = language
    resp = call("/model/generateAudio", body)
    pid = ((resp or {}).get("data") or {}).get("id")
    if not pid:
        fail(f"submit failed: {json.dumps(resp)[:300]}")
    deadline = time.time() + timeout_s
    while time.time() < deadline:
        time.sleep(3)
        d = (call(f"/model/prediction/{pid}") or {}).get("data") or {}
        st = d.get("status")
        if st in ("completed", "succeeded"):
            res = d.get("stt_result")
            if not res:
                out = d.get("outputs") or []
                res = {"text": out[0] if out else ""}
            return res
        if st == "failed":
            fail(f"transcription failed: {json.dumps(d)[:300]}")
    fail("transcription timed out")


def transcribe_local(path: str, language: str | None, model: str = "small") -> dict:
    try:
        from faster_whisper import WhisperModel
    except ImportError:
        fail("faster-whisper not installed (pip install faster-whisper)")
    import numpy as np
    # Decode with ffmpeg ourselves: faster-whisper's PyAV decoder breaks on some av versions.
    pcm = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", path, "-f", "s16le",
                          "-ac", "1", "-ar", "16000", "-"], capture_output=True, check=True).stdout
    audio = np.frombuffer(pcm, np.int16).astype(np.float32) / 32768.0
    m = WhisperModel(model, device="auto", compute_type="int8")
    segs, info = m.transcribe(audio, language=language, vad_filter=True)
    text = " ".join(s.text.strip() for s in segs)
    return {"text": text, "language": info.language, "duration": round(info.duration, 1)}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("file")
    ap.add_argument("--language", default=None, help="ar, fr, en ... (omit to auto-detect)")
    ap.add_argument("--out", default=None)
    ap.add_argument("--engine", choices=["auto", "atlas", "local"], default="auto")
    ap.add_argument("--local-model", default="small", help="tiny/base/small/medium/large-v3")
    a = ap.parse_args()
    if not os.path.exists(a.file):
        sys.exit(f"file not found: {a.file}")
    try:
        mp3 = to_mp3(a.file)
    except subprocess.CalledProcessError:
        sys.exit("ffmpeg could not read this file - is it really audio/video?")
    res, errors = None, []
    if a.engine in ("auto", "atlas"):
        try:
            res = transcribe(upload(mp3), a.language)
        except EngineError as e:
            errors.append(f"atlas: {e}")
    if res is None and a.engine in ("auto", "local"):
        try:
            res = transcribe_local(mp3, a.language, a.local_model)
        except Exception as e:  # model download blocked, etc.
            errors.append(f"local: {e}")
    if res is None:
        sys.exit("all engines failed:\n  " + "\n  ".join(errors))
    text = (res.get("text") or "").strip()
    if a.out:
        with open(a.out, "w", encoding="utf-8") as f:
            f.write(text + "\n")
    print(f"[language={res.get('language', '?')} duration={res.get('duration', '?')}s]",
          file=sys.stderr)
    print(text)


if __name__ == "__main__":
    main()
