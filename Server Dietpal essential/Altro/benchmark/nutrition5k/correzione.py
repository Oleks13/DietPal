"""Prova la correzione nel codice (senza rifare le prove con il modello): se nella foto il modello trova almeno
N cibi diversi, i grammi (e quindi le calorie) di tutte le voci si moltiplicano per F.
Si calcola su risposte già salvate: Nutrition5k (taratura e verifica) e le 33 foto italiane.

Uso (dalla cartella api): .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\nutrition5k\\correzione.py ETICHETTA_N5K FILE_ITALIANE
  es. correzione.py v11 ..\\prove_modelli\\risultati\\P3_prompt_v11_qwen3.5-9b.json
Segno: + = il server stima più calorie del vero, - = meno.
"""
import json
import statistics as st
import sys
from pathlib import Path

CARTELLA = Path(__file__).resolve().parent
BENCH = CARTELLA.parent
etichetta, file_it = sys.argv[1], Path(sys.argv[2])
if not file_it.is_absolute():
    file_it = CARTELLA / file_it

sorgente = (BENCH / "prove_modelli" / "prova.py").read_text(encoding="utf-8").split("if __name__")[0]
spazio = {"__file__": str(BENCH / "prove_modelli" / "prova.py")}
exec(sorgente, spazio)  # giudica() e VERITA delle foto italiane


def kcal_voci(voci: list) -> list[float]:
    """kcal delle singole voci da una riga di prova_n5k ("nome Xg -> voce kcal")."""
    out = []
    for v in voci:
        try:
            out.append(float(v.rsplit(" ", 1)[1]))
        except (ValueError, IndexError):
            out.append(0.0)
    return out


def misure(righe: list[tuple[float, float]]) -> dict:
    """righe = (stima, vero). Errore con segno e assoluto in %."""
    segno = [(s - v) / v * 100 for s, v in righe]
    ass = [abs(x) for x in segno]
    return {"piatti": len(righe), "errore_medio_con_segno_pct": round(st.mean(segno), 1),
            "errore_mediano_con_segno_pct": round(st.median(segno), 1),
            "errore_assoluto_medio_pct": round(st.mean(ass), 1), "errore_assoluto_mediano_pct": round(st.median(ass), 1),
            "entro_25pct": sum(a <= 25 for a in ass), "entro_50pct": sum(a <= 50 for a in ass),
            "sopra_pct": round(100 * sum(x > 0 for x in segno) / len(segno)), "kcal_err_medio": round(st.mean(abs(s - v) for s, v in righe))}


def n5k(gruppo: str, soglia: int, fattore: float) -> list[tuple[float, float]]:
    d = json.loads((CARTELLA / "risultati" / f"{etichetta}_{gruppo}.json").read_text(encoding="utf-8"))
    righe = []
    for r in d["risultati"]:
        k = kcal_voci(r["voci"])
        f = fattore if len(k) >= soglia else 1.0
        righe.append((sum(k) * f, r["kcal_vere"]))
    return righe


def italiane(soglia: int, fattore: float) -> dict:
    conta = {"giusta": 0, "approssimata": 0, "sbagliata": 0}
    for r in json.loads(file_it.read_text(encoding="utf-8"))["risultati"]:
        if r["cartella"] == "senza_cibo":
            continue
        f = fattore if len(r["voci"]) >= soglia else 1.0
        tot = sum((v["kcal"] or 0) for v in r["voci"]) * f
        g = spazio["giudica"](r["cartella"], r["foto"], {"piatto": r["piatto"], "alimenti": r["voci"]}, tot)
        conta[g["esito"]] += 1
    return conta


if __name__ == "__main__":
    print("SENZA CORREZIONE")
    for g in ("taratura", "verifica"):
        print(g, misure(n5k(g, 99, 1.0)))
    print("tutte e 300", misure(n5k("taratura", 99, 1.0) + n5k("verifica", 99, 1.0)))
    print("italiane", italiane(99, 1.0))
    print("\nTARATURA: soglia (cibi nella foto) x fattore -> errore assoluto mediano / con segno medio / entro 25%")
    migliori = []
    for soglia in (1, 2, 3, 4):
        for fattore in (0.9, 0.8, 0.7, 0.6, 0.5):
            m = misure(n5k("taratura", soglia, fattore))
            migliori.append((m["errore_assoluto_mediano_pct"], soglia, fattore))
            print(f"  >= {soglia} cibi, x{fattore}: {m['errore_assoluto_mediano_pct']}% / {m['errore_medio_con_segno_pct']:+}% / "
                  f"{m['entro_25pct']} | italiane {italiane(soglia, fattore)}")
    print("\nmigliori in taratura:", sorted(migliori)[:5])
