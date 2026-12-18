"""Giudica un file di esegui_api.py con le risposte attese di prove_modelli\\verita.json (stesse regole del
confronto dei modelli). Uso: python giudica_api.py risultati\\NOME.json"""
import json
import sys
from pathlib import Path

BENCH = Path(__file__).resolve().parent
sorgente = (BENCH / "prove_modelli" / "prova.py").read_text(encoding="utf-8").split("if __name__")[0]
spazio = {"__file__": str(BENCH / "prove_modelli" / "prova.py")}
exec(sorgente, spazio)  # solo per avere giudica() e VERITA senza caricare il modello
f = Path(sys.argv[1]) if Path(sys.argv[1]).is_absolute() else BENCH / sys.argv[1]
conta = {"giusta": 0, "approssimata": 0, "sbagliata": 0}
senza = 0
for r in json.loads(f.read_text(encoding="utf-8")):
    g = spazio["giudica"](r["cartella"], r["foto"], r, r["totale"]["kcal"])
    if r["cartella"] == "senza_cibo":
        senza += g["esito"] == "giusta"
        continue
    conta[g["esito"]] += 1
    if g["esito"] != "giusta":
        print(g["esito"][:4], r["foto"], round(r["totale"]["kcal"]), "|", r["piatto"][:60])
tempi = [r["secondi"] for r in json.loads(f.read_text(encoding="utf-8"))]
print(conta, "senza cibo giusti:", senza, "secondi medi:", round(sum(tempi) / len(tempi), 1))
