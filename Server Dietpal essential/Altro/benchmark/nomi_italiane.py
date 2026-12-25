"""Quanti nomi di piatto giusti sulle 33 foto italiane (solo il nome, non le calorie), per file di
prove_modelli\\prova.py o di esegui_api.py. Uso: python nomi_italiane.py FILE [FILE ...]"""
import json
import sys
from pathlib import Path

BENCH = Path(__file__).resolve().parent
sorgente = (BENCH / "prove_modelli" / "prova.py").read_text(encoding="utf-8").split('\nif __name__ == "__main__":')[0]
spazio = {"__file__": str(BENCH / "prove_modelli" / "prova.py")}
exec(sorgente, spazio)
for nome in sys.argv[1:]:
    f = Path(nome) if Path(nome).is_absolute() else BENCH / nome
    d = json.loads(f.read_text(encoding="utf-8"))
    righe = d["risultati"] if isinstance(d, dict) else d
    giusti, sbagliati = 0, []
    for r in righe:
        if r["cartella"] == "senza_cibo":
            continue
        risposta = {"piatto": r.get("piatto", ""), "alimenti": r.get("voci") or r.get("alimenti") or []}
        g = spazio["giudica"](r["cartella"], r["foto"], risposta, 0)
        giusti += g["nome_ok"]
        if not g["nome_ok"]:
            sbagliati.append(r["foto"])
    print(f"{f.name:40} nomi giusti {giusti}/33   sbagliati: {', '.join(sbagliati)}")
