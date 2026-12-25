"""Tabella di confronto dei prompt su Nutrition5k: riconoscimento (trovati, giusti, F1) e calorie con la
correzione del server (2+ cibi -> grammi x 0,8), con segno (+ sovrastima, - sottostima).
Uso (dalla cartella api): .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\nutrition5k\\confronto.py taratura|verifica ETICHETTA ..."""
import json
import statistics as st
import sys
from pathlib import Path

CARTELLA = Path(__file__).resolve().parent
gruppo, etichette = sys.argv[1], sys.argv[2:]
sys.argv = sys.argv[:1]
import riconoscimento as rc  # noqa: E402

print("| Prompt | Trovati | Giusti | F1 | Voci/foto | Err. con segno medio | Err. con segno mediano | Err. assoluto mediano | Entro 25% | Entro 50% | Secondi |")
print("|---|---|---|---|---|---|---|---|---|---|---|")
for e in etichette:
    d = json.loads((CARTELLA / "risultati" / f"{e}_{gruppo}.json").read_text(encoding="utf-8"))
    rec, pre = zip(*(rc.misura(r) for r in d["risultati"]))
    R, P = st.mean(rec), st.mean(pre)
    segno = []
    for r in d["risultati"]:
        kc = [float(v.rsplit(" ", 1)[1]) if v.rsplit(" ", 1)[1] not in ("None", "") else 0.0 for v in r["voci"]]
        f = 0.8 if len(kc) >= 2 else 1.0
        segno.append((sum(kc) * f - r["kcal_vere"]) / r["kcal_vere"] * 100)
    ass = [abs(x) for x in segno]
    voci = st.mean(len(r["risposta"].get("alimenti", [])) for r in d["risultati"])
    print(f"| {e} | {100*R:.1f}% | {100*P:.1f}% | {200*R*P/(R+P):.1f} | {voci:.1f} | {st.mean(segno):+.0f}% | "
          f"{st.median(segno):+.0f}% | {st.median(ass):.0f}% | {sum(a <= 25 for a in ass)} | {sum(a <= 50 for a in ass)} | "
          f"{d['riepilogo']['secondi_medi']} |")
