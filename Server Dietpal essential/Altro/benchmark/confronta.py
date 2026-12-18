"""Benchmark: stessa foto con diverse dimensioni e num_ctx, chiamando Ollama direttamente.

Uso (dalla cartella api):
    .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\confronta.py ..\\Altro\\benchmark\\foto.jpg [modello]
"""

import base64
import io
import json
import sys
import time

import httpx
from PIL import Image

sys.path.insert(0, str(__import__("pathlib").Path(__file__).resolve().parents[2] / "api"))
from main import PROMPT, SCHEMA  # noqa: E402

foto = sys.argv[1]
modello = sys.argv[2] if len(sys.argv) > 2 else "qwen3-vl:8b-instruct"
CONFIG = [(None, 6144), (1024, 4096), (768, 4096), (512, 4096)]


def prepara(lato_max):
    img = Image.open(foto).convert("RGB")
    if lato_max:
        img.thumbnail((lato_max, lato_max))
    buf = io.BytesIO()
    img.save(buf, "JPEG", quality=85)
    return img.size, base64.b64encode(buf.getvalue()).decode()


for lato, ctx in CONFIG:
    dim, b64 = prepara(lato)
    req = {
        "model": modello, "stream": False, "think": False, "format": SCHEMA, "keep_alive": "10m",
        "options": {"num_ctx": ctx, "temperature": 0},
        "messages": [{"role": "user", "content": PROMPT, "images": [b64]}],
    }
    t = time.time()
    # prima chiamata per caricare il modello con questo num_ctx, poi quella misurata
    httpx.post("http://localhost:11434/api/chat", json=req, timeout=600)
    t = time.time()
    r = httpx.post("http://localhost:11434/api/chat", json=req, timeout=600).json()
    sec = time.time() - t
    tok_in = r.get("prompt_eval_count")
    print(f"{dim[0]}x{dim[1]} ctx={ctx}: {sec:.1f} s, token input={tok_in} -> "
          f"{json.loads(r['message']['content'])['alimenti']}", flush=True)
