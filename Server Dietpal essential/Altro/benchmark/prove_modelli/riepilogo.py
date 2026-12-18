"""Tabelle riassuntive dei file in prove_modelli\\risultati\\ (in Markdown, da incollare nel resoconto).
Uso: python riepilogo.py [ETICHETTA ...]   (di base tutti i file)"""

import json
import sys
from pathlib import Path

CARTELLA = Path(__file__).resolve().parent / "risultati"
SIGLE = {"giusta": "G", "approssimata": "A", "sbagliata": "S"}

file = sorted(CARTELLA.glob("*.json"))
if len(sys.argv) > 1:
    file = [f for f in file if any(f.name.startswith(e) for e in sys.argv[1:])]
dati = [json.loads(f.read_text(encoding="utf-8")) for f in file]

print("| Prova | Modello | Giuste | Approssimate | Sbagliate | Nomi giusti | Senza cibo | s medi | s mediana | s max | GPU |")
print("|---|---|---|---|---|---|---|---|---|---|---|")
for d in sorted(dati, key=lambda d: (-d["riepilogo"]["giusta"], d["riepilogo"]["sbagliata"])):
    r = d["riepilogo"]
    print(f"| {r['etichetta']} | {r['modello']} | {r['giusta']} | {r['approssimata']} | {r['sbagliata']} | "
          f"{r['nomi_giusti']}/33 | {r['senza_cibo_ok']}/2 | {r['secondi_medi']} | {r['secondi_mediana']} | "
          f"{r['secondi_max']} | {r['gpu']} |")

print("\n| Foto | Cosa c'è | " + " | ".join(f"{d['riepilogo']['modello'].split(':')[0]} {d['riepilogo']['etichetta']}"
                                     for d in dati) + " |")
print("|---|---|" + "---|" * len(dati))
for i, r0 in enumerate(dati[0]["risultati"]):
    celle = []
    for d in dati:
        r = d["risultati"][i]
        celle.append(f"{SIGLE[r['esito']]} {r['totale_kcal']:.0f}")
    print(f"| {r0['foto']} | {r0['cosa']} | " + " | ".join(celle) + " |")
