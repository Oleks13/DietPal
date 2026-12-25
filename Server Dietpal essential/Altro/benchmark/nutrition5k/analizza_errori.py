"""Riassunto di un file di risultati di prova_n5k.py: misure per tipo di foto, piatti peggiori e voci
della banca dati scelte più spesso. Uso: python analizza_errori.py risultati\\NOME.json [n_peggiori]"""
import json
import sys
from collections import Counter
from pathlib import Path

f = Path(sys.argv[1])
if not f.is_absolute():
    f = Path(__file__).resolve().parent / f
d = json.loads(f.read_text(encoding="utf-8"))
r = d["riepilogo"]
print({k: v for k, v in r.items() if k != "per_tipo_di_foto"})
for tipo, x in r.get("per_tipo_di_foto", {}).items():
    print(tipo, {k: x[k] for k in ("piatti", "kcal_err_pct_mediana", "kcal_entro_25pct", "kcal_bias_pct",
                                    "grammi_err_pct_mediana", "grammi_bias_pct", "riconoscimento_pct", "secondi_medi")})
n = int(sys.argv[2]) if len(sys.argv) > 2 else 12
peggiori = sorted(d["risultati"], key=lambda x: -x["err_kcal_pct"])[:n]
for x in peggiori:
    print(f"\n{x['id']} [{x['foto']}] vero {x['kcal_vere']:.0f} kcal / {x['grammi_veri']:.0f} g -> stima {x['kcal']:.0f} / {x['grammi']:.0f} g")
    print("  veri:", x["ingredienti_veri"][:200])
    print("  stima:", "; ".join(x["voci"])[:300])
voci = Counter(v.split(" -> ")[1].rsplit(" ", 1)[0] for x in d["risultati"] for v in x["voci"])
print("\nvoci più usate:", voci.most_common(15))
