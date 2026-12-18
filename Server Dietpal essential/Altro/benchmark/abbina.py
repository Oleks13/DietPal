"""Seconda metà del benchmark: prende un file di benchmark\\risultati\\ (creato da esegui.py) e mostra
per ogni voce l'alimento della banca dati scelto dall'API e le calorie risultanti.

Uso (dalla cartella api, con il database acceso):
    .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\abbina.py                 # ultimo file di risultati
    .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\abbina.py risultati\\NOME.json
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

if __name__ == "__main__":
    cartella = BENCH / "risultati"
    file = Path(sys.argv[1]) if len(sys.argv) > 1 else max(cartella.glob("*.json"), key=lambda p: p.stat().st_mtime)
    if not file.is_absolute():
        file = BENCH / file
    dati = json.loads(file.read_text(encoding="utf-8"))
    main.stato_app["embedding"] = main.carica_embedding()
    main.stato_app["pool"] = ConnectionPool(main.DATABASE_URL, min_size=1, max_size=2, kwargs={"row_factory": dict_row})
    print(f"File: {file.name}\n")
    for r in dati["risultati"]:
        alimenti, totale, _avvisi = main.aggiungi_valori(r.get("alimenti", []))
        print(f"== {r['foto']}: {r.get('piatto', '')}  -> {totale['kcal']:.0f} kcal totali")
        for a in alimenti:
            m = a["alimento"]
            print(f"   {a['nome'][:38]:38} {a['grammi']:6.0f} g | [{m['fonte']}] {m['nome'][:50]:50} "
                  f"{m['per_100g']['kcal']} kcal/100g -> {a['valori']['kcal']:.0f} kcal")
