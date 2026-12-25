"""Ricalcola un file di risultati di prova_n5k.py con la ricerca attuale (stesse risposte del modello,
nuovo abbinamento alla banca dati). Utile dopo una modifica di api\\ricerca.py.
Uso (dalla cartella api): .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\nutrition5k\\riabbina_n5k.py risultati\\NOME.json"""
import json
import sys
from pathlib import Path

CARTELLA = Path(__file__).resolve().parent
sys.argv, file = sys.argv[:1], sys.argv[1]
import prova_n5k as pn  # noqa: E402  (stesso modulo del benchmark)
from psycopg.rows import dict_row  # noqa: E402
from psycopg_pool import ConnectionPool  # noqa: E402

pn.main.stato_app["embedding"] = pn.main.carica_embedding()
pn.main.stato_app["pool"] = ConnectionPool(pn.main.DATABASE_URL, min_size=1, max_size=2, kwargs={"row_factory": dict_row})
f = Path(file) if Path(file).is_absolute() else CARTELLA / file
d = json.loads(f.read_text(encoding="utf-8"))
for r in d["risultati"]:
    alimenti, totale, _ = pn.main.aggiungi_valori(r["risposta"].get("alimenti", []))
    r["kcal"] = totale["kcal"]
    r["err_kcal_pct"] = abs(r["kcal"] - r["kcal_vere"]) / r["kcal_vere"] * 100
    r["voci"] = [f"{a['nome']} {a['grammi']:g}g -> {(a['alimento'] or {}).get('nome')} {(a['valori'] or {}).get('kcal')}"
                 for a in alimenti]
riep = {**{k: v for k, v in d["riepilogo"].items() if k in ("etichetta", "modello", "gruppo", "lato", "prompt_file")},
        **pn.riepiloga(d["risultati"]),
        "per_tipo_di_foto": {t: pn.riepiloga([r for r in d["risultati"] if r["foto"] == t]) for t in ("alto", "inclinata")}}
d["riepilogo"] = riep
f.write_text(json.dumps(d, ensure_ascii=False, indent=1), encoding="utf-8")
print(json.dumps({k: riep[k] for k in ("kcal_err_pct_mediana", "kcal_entro_25pct", "kcal_entro_50pct", "kcal_bias_pct")}))
