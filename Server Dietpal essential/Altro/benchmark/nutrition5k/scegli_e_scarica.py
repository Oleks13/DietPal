"""Sceglie fino a 300 piatti di Nutrition5k (Google, licenza CC BY 4.0) con la massima varietà e ne scarica la
foto dall'alto (realsense_overhead/rgb.png). Metadati in dati\\, foto in dati\\foto\\, elenco in dati\\piatti.json.

Varietà: si prendono a turno i piatti che aggiungono più ingredienti non ancora visti, alternando le fasce
di calorie (5 fasce) e scartando i piatti quasi vuoti (< 30 g) o con un solo ingrediente minuscolo.
I piatti scelti sono divisi a metà: "taratura" (per migliorare i prompt) e "verifica" (per il confronto finale).

Uso: python scegli_e_scarica.py [N]   (N di base 300)
"""

import csv
import json
import random
import sys
import time
from pathlib import Path

import httpx

CARTELLA = Path(__file__).resolve().parent / "dati"
URL = "https://storage.googleapis.com/nutrition5k_dataset/nutrition5k_dataset"
N = int(sys.argv[1]) if len(sys.argv) > 1 else 300


def leggi_metadati() -> dict:
    piatti = {}
    for nome in ("dish_metadata_cafe1.csv", "dish_metadata_cafe2.csv"):
        for riga in csv.reader(open(CARTELLA / nome, encoding="utf-8")):
            if not riga or not riga[0].startswith("dish_"):
                continue
            ingr = []
            for i in range(6, len(riga) - 6, 7):
                ingr.append({"id": riga[i], "nome": riga[i + 1], "grammi": float(riga[i + 2]),
                             "kcal": float(riga[i + 3]), "grassi": float(riga[i + 4]),
                             "carboidrati": float(riga[i + 5]), "proteine": float(riga[i + 6])})
            piatti[riga[0]] = {"id": riga[0], "kcal": float(riga[1]), "grammi": float(riga[2]),
                               "grassi": float(riga[3]), "carboidrati": float(riga[4]), "proteine": float(riga[5]),
                               "ingredienti": ingr}
    return piatti


def con_foto_dall_alto() -> set[str]:
    """Piatti che hanno davvero la cartella realsense_overhead (gli id delle "split" rgb non bastano)."""
    ids, pagina = set(), None
    api = "https://storage.googleapis.com/storage/v1/b/nutrition5k_dataset/o"
    with httpx.Client(timeout=60) as c:
        while True:
            par = {"prefix": "nutrition5k_dataset/imagery/realsense_overhead/", "delimiter": "/", "maxResults": 1000}
            if pagina:
                par["pageToken"] = pagina
            r = c.get(api, params=par).json()
            ids |= {p.rstrip("/").split("/")[-1] for p in r.get("prefixes", [])}
            pagina = r.get("nextPageToken")
            if not pagina:
                return ids


def scegli(piatti: dict, ids: set[str], n: int) -> list[dict]:
    random.seed(19)
    validi = [p for i, p in piatti.items() if i in ids and p["grammi"] >= 30 and p["kcal"] >= 20
              and any(x["grammi"] >= 10 for x in p["ingredienti"])]
    validi.sort(key=lambda p: p["kcal"])
    fasce = [validi[k * len(validi) // 5:(k + 1) * len(validi) // 5] for k in range(5)]
    visti: set[str] = set()
    scelti, usati = [], set()
    while len(scelti) < n:
        progresso = False
        for fascia in fasce:
            if len(scelti) >= n:
                break
            # piatto della fascia che aggiunge più ingredienti nuovi (contando quelli con almeno 5 g)
            migliori = sorted((p for p in fascia if p["id"] not in usati),
                              key=lambda p: (-len({x["nome"] for x in p["ingredienti"] if x["grammi"] >= 5} - visti),
                                             random.random()))
            if not migliori:
                continue
            p = migliori[0]
            scelti.append(p)
            usati.add(p["id"])
            visti |= {x["nome"] for x in p["ingredienti"]}
            progresso = True
        if not progresso:
            break
    for k, p in enumerate(scelti):
        p["gruppo"] = "taratura" if k % 2 == 0 else "verifica"
    return scelti


if __name__ == "__main__":
    piatti = leggi_metadati()
    ids = con_foto_dall_alto()
    scelti = scegli(piatti, ids, N)
    (CARTELLA / "foto").mkdir(exist_ok=True)
    ok = []
    with httpx.Client(timeout=60) as c:
        for k, p in enumerate(scelti):
            dest = CARTELLA / "foto" / f"{p['id']}.png"
            if not dest.exists():
                r = c.get(f"{URL}/imagery/realsense_overhead/{p['id']}/rgb.png")
                if r.status_code != 200:
                    print("manca", p["id"], r.status_code)
                    continue
                dest.write_bytes(r.content)
                time.sleep(0.1)
            ok.append(p)
            if k % 50 == 0:
                print(k, flush=True)
    (CARTELLA / "piatti.json").write_text(json.dumps(ok, ensure_ascii=False, indent=1), encoding="utf-8")
    ingr = {x["nome"] for p in ok for x in p["ingredienti"]}
    kc = sorted(p["kcal"] for p in ok)
    print(f"{len(ok)} piatti, {len(ingr)} ingredienti diversi (su {len({x['nome'] for p in piatti.values() for x in p['ingredienti']})}), "
          f"kcal da {kc[0]:.0f} a {kc[-1]:.0f}, mediana {kc[len(kc)//2]:.0f}")
