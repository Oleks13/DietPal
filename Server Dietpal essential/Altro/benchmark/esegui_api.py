"""Benchmark attraverso l'API vera: manda le foto di una o più cartelle a POST /analizza (come farebbe
l'app) e salva le risposte complete in benchmark\\risultati\\.

Uso (dalla cartella api, con il server acceso):
    .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\esegui_api.py                          # benchmark\\ e Foto benchmark\\
    .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\esegui_api.py --cartella "..\\Altro\\benchmark\\Foto benchmark" --etichetta v5

/analizza accetta al massimo 10 foto al minuto: lo script ne manda una ogni 6,5 secondi.
"""

import argparse
import json
import os
import sys
import time
from datetime import datetime
from pathlib import Path

import httpx
from dotenv import load_dotenv

BENCH = Path(__file__).resolve().parent   # Altro\benchmark
RADICE = BENCH.parents[1]                  # cartella del server
load_dotenv(RADICE / ".env")
ESTENSIONI = {".jpg", ".jpeg", ".png", ".webp"}
TIPI = {".jpg": "image/jpeg", ".jpeg": "image/jpeg", ".png": "image/png", ".webp": "image/webp"}
PAUSA = 6.5  # secondi tra una foto e l'altra (limite dell'API: 10 al minuto)


def analizza(client: httpx.Client, url: str, foto: Path) -> dict:
    for _ in range(3):
        r = client.post(f"{url}/analizza", headers={"X-API-Key": os.environ["API_KEY"]},
                        files={"foto": (foto.name, foto.read_bytes(), TIPI[foto.suffix.lower()])})
        if r.status_code == 429:
            time.sleep(30)
            continue
        if r.status_code != 200:
            return {"errore": f"{r.status_code} {r.text[:200]}"}
        return r.json()
    return {"errore": "429 ripetuto"}


def riga(nome: str, risposta: dict) -> str:
    if "errore" in risposta:
        return f"== {nome}: ERRORE {risposta['errore']}"
    righe = [f"== {nome} ({risposta['secondi']} s): {risposta['piatto']}  -> {risposta['totale']['kcal']:.0f} kcal"]
    for a in risposta["alimenti"]:
        m = a["alimento"] or {}
        kcal = (a["valori"] or {}).get("kcal") or 0
        righe.append(f"   {a['nome'][:40]:40} {a['grammi']:6.0f} g | [{m.get('fonte', '-')}] "
                     f"{(m.get('nome') or '-')[:55]:55} -> {kcal:.0f} kcal")
    return "\n".join(righe)


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--cartella", action="append",
                    help="cartella di foto (si può ripetere); di base benchmark\\ e Foto benchmark\\")
    ap.add_argument("--url", default="http://127.0.0.1:8000")
    ap.add_argument("--etichetta", default="api")
    args = ap.parse_args()

    cartelle = [Path(c).resolve() for c in args.cartella] if args.cartella else \
        [BENCH, BENCH / "Foto benchmark"]
    foto = [p for c in cartelle for p in sorted(c.iterdir()) if p.suffix.lower() in ESTENSIONI]
    print(f"{len(foto)} foto\n", flush=True)
    risultati = []
    with httpx.Client(timeout=300) as client:
        for i, f in enumerate(foto):
            inizio = time.time()
            risposta = analizza(client, args.url, f)
            risultati.append({"cartella": f.parent.name, "foto": f.name, **risposta})
            print(riga(f"{f.parent.name}\\{f.name}", risposta), flush=True)
            if i < len(foto) - 1:
                time.sleep(max(0.0, PAUSA - (time.time() - inizio)))

    cartella = BENCH / "risultati"
    cartella.mkdir(exist_ok=True)
    nome = datetime.now().strftime("%Y-%m-%d_%H%M") + f"_{args.etichetta}"
    (cartella / f"{nome}.json").write_text(json.dumps(risultati, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"\nSalvato in benchmark\\risultati\\{nome}.json")
