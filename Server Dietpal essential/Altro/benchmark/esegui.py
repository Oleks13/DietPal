"""Benchmark del riconoscimento: passa tutte le foto di benchmark\\ al modello di visione
(senza banca dati) e salva tempi e risultati in benchmark\\risultati\\.

Uso (dalla cartella api):
    .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\esegui.py                # prompt attuale di main.py
    .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\esegui.py --prompt FILE  # prova un prompt alternativo (file di testo)
    .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\esegui.py --modello qwen2.5vl:7b

Alla fine il modello viene scaricato dalla VRAM.
"""

import argparse
import json
import os
import sys
import time
from datetime import datetime
from pathlib import Path

BENCH = Path(__file__).resolve().parent   # Altro\benchmark
RADICE = BENCH.parents[1]                  # cartella del server
sys.path.insert(0, str(RADICE / "api"))
os.environ.setdefault("HF_HUB_OFFLINE", "1")

import httpx  # noqa: E402

import main  # noqa: E402

ESTENSIONI = {".jpg", ".jpeg", ".png", ".webp"}


def esegui(prompt: str, modello: str, foto: list[Path]) -> list[dict]:
    risultati = []
    for f in foto:
        req = {
            "model": modello, "stream": False, "think": False, "format": main.SCHEMA,
            "keep_alive": "2m", "options": main.OPZIONI_MODELLO,
            "messages": [{"role": "user", "content": prompt, "images": [main.riduci_foto(f.read_bytes())]}],
        }
        t = time.time()
        r = httpx.post(f"{main.OLLAMA_URL}/api/chat", json=req, timeout=600).json()
        if "error" in r:  # caricamento sulla GPU fallito: un secondo tentativo
            r = httpx.post(f"{main.OLLAMA_URL}/api/chat", json=req, timeout=600).json()
        secondi = round(time.time() - t, 1)
        try:
            out = json.loads(r["message"]["content"])
        except (KeyError, json.JSONDecodeError):
            out = {"piatto": "ERRORE", "alimenti": [], "grezzo": str(r)[:300]}
        risultati.append({"foto": f.name, "secondi": secondi, **out})
        voci = ", ".join(f"{a['nome']} {a['grammi']:g}g" for a in out.get("alimenti", []))
        print(f"{f.name:28} {secondi:5}s  {out.get('piatto', '')[:50]:50} | {voci}", flush=True)
    return risultati


def scarica_modello(modello: str):
    try:
        httpx.post(f"{main.OLLAMA_URL}/api/generate", json={"model": modello, "keep_alive": 0}, timeout=30)
    except httpx.HTTPError:
        pass


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--prompt", help="file di testo con un prompt alternativo")
    ap.add_argument("--modello", default=main.OLLAMA_MODEL)
    ap.add_argument("--etichetta", default="")
    args = ap.parse_args()

    prompt = Path(args.prompt).read_text(encoding="utf-8") if args.prompt else main.PROMPT
    foto = sorted(p for p in (BENCH).iterdir() if p.suffix.lower() in ESTENSIONI)
    print(f"{len(foto)} foto, modello {args.modello}\n", flush=True)
    try:
        risultati = esegui(prompt, args.modello, foto)
    finally:
        scarica_modello(args.modello)

    cartella = BENCH / "risultati"
    cartella.mkdir(exist_ok=True)
    nome = datetime.now().strftime("%Y-%m-%d_%H%M") + (f"_{args.etichetta}" if args.etichetta else "")
    (cartella / f"{nome}.json").write_text(
        json.dumps({"modello": args.modello, "prompt": prompt, "risultati": risultati}, ensure_ascii=False, indent=1),
        encoding="utf-8")
    tempi = [r["secondi"] for r in risultati]
    print(f"\nMedia {sum(tempi) / len(tempi):.1f} s a foto (la prima include il caricamento del modello). "
          f"Salvato in benchmark\\risultati\\{nome}.json")
