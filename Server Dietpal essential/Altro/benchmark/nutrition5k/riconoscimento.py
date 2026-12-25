"""Misure del riconoscimento dei cibi su file di prova_n5k.py:
- trovati (recall): quota in peso degli ingredienti veri da almeno 10 g nominati nella risposta;
- giusti (precisione): quota dei cibi nominati dal modello che sono davvero nel piatto (qualsiasi peso);
- F1: media armonica delle due.
Il confronto è per radici di parole, con i sinonimi di prova_n5k.SINONIMI (inglese e italiano).
Uso (dalla cartella api): .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\nutrition5k\\riconoscimento.py risultati\\A.json [risultati\\B.json ...]
"""
import json
import statistics as st
import sys
from pathlib import Path

CARTELLA = Path(__file__).resolve().parent
file = sys.argv[1:]
sys.argv = sys.argv[:1]
import prova_n5k as pn  # noqa: E402

PIATTI = {p["id"]: p for p in json.loads((CARTELLA / "dati" / "piatti.json").read_text(encoding="utf-8"))}
GENERICHE = {"raw", "cook", "cooked", "fresh", "mix", "mixed", "with", "and", "con", "piatt", "porzion", "fett", "pezz"}


def corrisponde(testo_voce: str, ingr: str) -> bool:
    t = testo_voce.lower()
    r_t = pn.radici(t) - GENERICHE
    r_i = pn.radici(ingr) - GENERICHE
    if r_t & r_i:
        return True
    return any(p in pn.SINONIMI and any(s in t for s in pn.SINONIMI[p]) for p in r_i)


def misura(r: dict) -> tuple[float, float]:
    piatto = PIATTI[r["id"]]
    voci = [f"{a.get('nome', '')} {a.get('nome_en', '')}" for a in r["risposta"].get("alimenti", [])]
    ingr = [x["nome"] for x in piatto["ingredienti"]]
    precisione = (sum(any(corrisponde(v, i) for i in ingr) for v in voci) / len(voci)) if voci else 0.0
    return r["riconoscimento"], precisione


if __name__ == "__main__":
    for f in file:
        p = Path(f) if Path(f).is_absolute() else CARTELLA / f
        d = json.loads(p.read_text(encoding="utf-8"))
        rec, pre = zip(*(misura(r) for r in d["risultati"]))
        R, P = st.mean(rec), st.mean(pre)
        f1 = 2 * R * P / (R + P) if R + P else 0
        voci = st.mean(len(r["risposta"].get("alimenti", [])) for r in d["risultati"])
        print(f"{p.stem:28} trovati {100 * R:5.1f}%  giusti {100 * P:5.1f}%  F1 {100 * f1:5.1f}  voci/foto {voci:.1f}  "
              f"secondi {d['riepilogo']['secondi_medi']}")
