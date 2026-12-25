"""Confronta due file di benchmark\\risultati (creati da esegui.py): tempo e kcal totali per foto.

Uso (dalla cartella api, con il database acceso):
    .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\confronta_modelli.py risultati\\A.json risultati\\B.json
"""

import json
import os
import sys
from pathlib import Path

BENCH = Path(__file__).resolve().parent   # Altro\benchmark
RADICE = BENCH.parents[1]                  # cartella del server
sys.path.insert(0, str(RADICE / "api"))
os.environ.setdefault("HF_HUB_OFFLINE", "1")

from psycopg.rows import dict_row  # noqa: E402
from psycopg_pool import ConnectionPool  # noqa: E402

import main  # noqa: E402

main.stato_app["embedding"] = main.carica_embedding()
main.stato_app["pool"] = ConnectionPool(main.DATABASE_URL, min_size=1, max_size=2, kwargs={"row_factory": dict_row})
file = [BENCH / f if not Path(f).is_absolute() else Path(f) for f in sys.argv[1:3]]
dati = [json.loads(f.read_text(encoding="utf-8")) for f in file]
per_foto = [{r["foto"]: r for r in d["risultati"]} for d in dati]
print(f"{'foto':28} | {dati[0]['modello']:>28} | {dati[1]['modello']:>28}")
tempi = [[], []]
for foto in per_foto[0]:
    celle = []
    for i in (0, 1):
        r = per_foto[i].get(foto)
        if not r:
            celle.append("-")
            continue
        _, totale, _ = main.aggiungi_valori(r.get("alimenti", []))
        grammi = sum(float(a.get("grammi") or 0) for a in r.get("alimenti", []))
        tempi[i].append(r["secondi"])
        celle.append(f"{r['secondi']:5.1f} s {grammi:5.0f} g {totale['kcal']:5.0f} kcal")
    print(f"{foto[:28]:28} | {celle[0]:>28} | {celle[1]:>28}")
for i in (0, 1):
    t = sorted(tempi[i][1:])  # senza la prima foto (caricamento del modello)
    print(f"{dati[i]['modello']}: mediana {t[len(t) // 2]:.1f} s a foto (esclusa la prima)")
