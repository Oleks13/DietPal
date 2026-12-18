"""Benchmark con Nutrition5k: foto dall'alto di piatti con peso e calorie MISURATI (bilancia), come li
riconosce il server (Ollama + ricerca nella banca dati). Non modifica il server: legge api\\ in sola lettura.

Uso (dalla cartella api, con database e Ollama accesi):
    .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\nutrition5k\\prova_n5k.py --etichetta v6 [--gruppo taratura|verifica|tutti]
        [--prompt FILE] [--modello qwen3.5:9b] [--lato 768] [--num-predict 512] [--max N]

Misure (sui piatti del gruppo):
- errore kcal: |stima - vero| in kcal e in % del vero (media e mediana); "entro 25%" = piatti con errore <= 25%;
- errore grammi: lo stesso sul peso totale del piatto;
- riconoscimento: quota (pesata sui grammi) degli ingredienti veri da almeno 10 g nominati nella risposta
  (confronto per radici di parole, con qualche sinonimo inglese/italiano);
- secondi a foto (il modello è già caricato).
Risultati in nutrition5k\\risultati\\.
"""

import argparse
import json
import os
import re
import statistics as st
import sys
import time
from pathlib import Path

CARTELLA = Path(__file__).resolve().parent
RADICE = CARTELLA.parents[2]
sys.path.insert(0, str(RADICE / "api"))
os.environ.setdefault("HF_HUB_OFFLINE", "1")

import httpx  # noqa: E402
from psycopg.rows import dict_row  # noqa: E402
from psycopg_pool import ConnectionPool  # noqa: E402

import main  # noqa: E402  (solo lettura)
from ricerca import radice  # noqa: E402

# sinonimi per il riconoscimento: parole di Nutrition5k -> parole che il modello può usare
SINONIMI = {
    "egg": {"egg", "uov", "omelet", "frittat"}, "chicken": {"chicken", "poll"}, "beef": {"beef", "manz", "steak", "burger"},
    "pork": {"pork", "maial", "bacon", "ham", "sausag"}, "fish": {"fish", "pesc", "salmon", "cod", "tuna", "tilapia"},
    "potato": {"potato", "patat", "fri"}, "rice": {"rice", "ris"}, "pasta": {"pasta", "noodl", "spaghett", "penn"},
    "bread": {"bread", "pan", "toast", "bun"}, "lettuc": {"lettuc", "salad", "insalat", "green"},
    "green": {"green", "salad", "insalat", "lettuc", "spinach", "kale"}, "berri": {"berri", "frutti di bosc", "fragol", "lampon", "mirtill", "strawberri", "blueberri", "raspberri"},
    "tomato": {"tomato", "pomodor"}, "carrot": {"carrot", "carot"}, "broccoli": {"broccol"}, "cucumber": {"cucumber", "cetriol"},
    "chees": {"chees", "formagg", "mozzarell", "parmesan", "feta", "cheddar"}, "yogurt": {"yogurt"}, "melon": {"melon", "anguri", "watermelon", "cantaloup"},
    "grape": {"grape", "uva"}, "appl": {"appl", "mel"}, "banana": {"banan"}, "oatmeal": {"oat", "aven", "porridg"},
    "bean": {"bean", "fagiol", "legum"}, "corn": {"corn", "mais"}, "squash": {"squash", "zucc", "pumpkin"},
    "pepper": {"pepper", "peperon"}, "onion": {"onion", "cipoll"}, "mushroom": {"mushroom", "fung"},
}


def radici(testo: str) -> set[str]:
    return {radice(p) for p in re.findall(r"[a-zàèéìòóù]+", (testo or "").lower()) if len(p) > 2}


def riconoscimento(piatto: dict, risposta: dict) -> float:
    detto = " ".join([risposta.get("piatto", ""), risposta.get("osservazioni") or ""] +
                     [f"{a.get('nome', '')} {a.get('nome_en', '')}" for a in risposta.get("alimenti", [])]).lower()
    r_detto = radici(detto)
    tot = trovati = 0.0
    for ingr in piatto["ingredienti"]:
        if ingr["grammi"] < 10:
            continue
        tot += ingr["grammi"]
        parole = radici(ingr["nome"]) - {"raw", "cook", "cooked", "fresh", "mix", "mixed"}
        ok = bool(parole & r_detto)
        for p in parole:
            if not ok and p in SINONIMI and any(s in detto for s in SINONIMI[p]):
                ok = True
        trovati += ingr["grammi"] if ok else 0
    return trovati / tot if tot else 1.0


def schema(con_osservazioni: bool) -> dict:
    voce = {"type": "object",
            "properties": {"nome": {"type": "string"}, "nome_en": {"type": "string"},
                           "grammi": {"type": "number"}, "confidenza": {"type": "number"}},
            "required": ["nome", "nome_en", "grammi", "confidenza"]}
    props = {"piatto": {"type": "string"}, "alimenti": {"type": "array", "items": voce}}
    if con_osservazioni:
        props = {"osservazioni": {"type": "string"}, **props}
    return {"type": "object", "properties": props, "required": list(props)}


def riepiloga(risultati: list[dict]) -> dict:
    ek = [r["err_kcal_pct"] for r in risultati]
    eg = [r["err_grammi_pct"] for r in risultati]
    return {
        "piatti": len(risultati),
        "kcal_err_medio": round(st.mean(abs(r["kcal"] - r["kcal_vere"]) for r in risultati)),
        "kcal_err_pct_medio": round(st.mean(ek), 1), "kcal_err_pct_mediana": round(st.median(ek), 1),
        "kcal_entro_25pct": sum(e <= 25 for e in ek), "kcal_entro_50pct": sum(e <= 50 for e in ek),
        "kcal_bias_pct": round(st.mean((r["kcal"] - r["kcal_vere"]) / r["kcal_vere"] * 100 for r in risultati), 1),
        "grammi_err_pct_medio": round(st.mean(eg), 1), "grammi_err_pct_mediana": round(st.median(eg), 1),
        "grammi_bias_pct": round(st.mean((r["grammi"] - r["grammi_veri"]) / r["grammi_veri"] * 100 for r in risultati), 1),
        "riconoscimento_pct": round(100 * st.mean(r["riconoscimento"] for r in risultati), 1),
        "secondi_medi": round(st.mean(r["secondi"] for r in risultati), 2),
        "secondi_max": max(r["secondi"] for r in risultati),
        "token_medi": round(st.mean(r["token"] or 0 for r in risultati)),
    }


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--etichetta", required=True)
    ap.add_argument("--prompt", help="file di testo; di base il prompt del server (main.PROMPT)")
    ap.add_argument("--modello", default=main.OLLAMA_MODEL)
    ap.add_argument("--gruppo", default="taratura", choices=["taratura", "verifica", "tutti"])
    ap.add_argument("--lato", type=int, default=main.FOTO_LATO_MAX)
    ap.add_argument("--num-ctx", type=int, default=main.OPZIONI_MODELLO["num_ctx"])
    ap.add_argument("--num-predict", type=int, default=512)
    ap.add_argument("--max", type=int, default=0)
    ap.add_argument("--senza-correzione", action="store_true", help="non applicare main.correggi_grammi")
    args = ap.parse_args()

    prompt = Path(args.prompt).read_text(encoding="utf-8-sig").strip() if args.prompt else main.PROMPT
    sch = schema("'osservazioni'" in prompt)
    main.FOTO_LATO_MAX = args.lato
    opzioni = {"num_ctx": args.num_ctx, "temperature": 0, "num_predict": args.num_predict}
    main.stato_app["embedding"] = main.carica_embedding()
    main.stato_app["pool"] = ConnectionPool(main.DATABASE_URL, min_size=1, max_size=2,
                                            kwargs={"row_factory": dict_row})
    piatti = json.loads((CARTELLA / "dati" / "piatti.json").read_text(encoding="utf-8"))
    if args.gruppo != "tutti":
        piatti = [p for p in piatti if p["gruppo"] == args.gruppo]
    if args.max:
        piatti = piatti[:args.max]

    def file_foto(p):
        estensione = "jpg" if p.get("foto") == "inclinata" else "png"
        return CARTELLA / "dati" / "foto" / f"{p['id']}.{estensione}"

    def richiesta(p):
        return {"model": args.modello, "stream": False, "think": False, "format": sch, "keep_alive": "10m",
                "options": opzioni, "messages": [{"role": "user", "content": prompt, "images": [
                    main.riduci_foto(file_foto(p).read_bytes())]}]}

    risultati = []
    with httpx.Client(timeout=600) as client:
        client.post(f"{main.OLLAMA_URL}/api/chat", json=richiesta(piatti[0]))  # caricamento del modello
        for i, p in enumerate(piatti):
            t = time.time()
            corpo = client.post(f"{main.OLLAMA_URL}/api/chat", json=richiesta(p)).json()
            sec = round(time.time() - t, 2)
            try:
                risposta = json.loads(corpo["message"]["content"])
            except (KeyError, json.JSONDecodeError, TypeError):
                risposta = {"piatto": "ERRORE", "alimenti": []}
            voci_modello = risposta.get("alimenti", [])
            if hasattr(main, "correggi_grammi") and not args.senza_correzione:
                voci_modello = main.correggi_grammi(voci_modello)  # come fa /analizza
            alimenti, totale, _ = main.aggiungi_valori(voci_modello)
            grammi = sum(a["grammi"] for a in alimenti)
            r = {"id": p["id"], "foto": p.get("foto", "alto"), "kcal_vere": p["kcal"], "grammi_veri": p["grammi"], "kcal": totale["kcal"],
                 "grammi": grammi, "err_kcal_pct": abs(totale["kcal"] - p["kcal"]) / p["kcal"] * 100,
                 "err_grammi_pct": abs(grammi - p["grammi"]) / p["grammi"] * 100,
                 "riconoscimento": riconoscimento(p, risposta), "secondi": sec, "token": corpo.get("eval_count"),
                 "ingredienti_veri": ", ".join(f"{x['nome']} {x['grammi']:.0f}g" for x in p["ingredienti"] if x["grammi"] >= 5),
                 "risposta": risposta,
                 "voci": [f"{a['nome']} {a['grammi']:g}g -> {(a['alimento'] or {}).get('nome')} {(a['valori'] or {}).get('kcal')}"
                          for a in alimenti]}
            risultati.append(r)
            if i % 25 == 0:
                print(f"{i}/{len(piatti)} {sec}s vero {p['kcal']:.0f} kcal/{p['grammi']:.0f} g, stima {totale['kcal']:.0f}/{grammi:.0f}",
                      flush=True)
        client.post(f"{main.OLLAMA_URL}/api/generate", json={"model": args.modello, "keep_alive": 0})

    riep = {"etichetta": args.etichetta, "modello": args.modello, "gruppo": args.gruppo, "lato": args.lato,
            "prompt_file": args.prompt or "server", **riepiloga(risultati),
            "per_tipo_di_foto": {tipo: riepiloga([r for r in risultati if r["foto"] == tipo])
                                 for tipo in ("alto", "inclinata") if any(r["foto"] == tipo for r in risultati)}}
    (CARTELLA / "risultati").mkdir(exist_ok=True)
    nome = f"{args.etichetta}_{args.gruppo}.json"
    (CARTELLA / "risultati" / nome).write_text(json.dumps({"riepilogo": riep, "prompt": prompt, "risultati": risultati},
                                                          ensure_ascii=False, indent=1), encoding="utf-8")
    print(json.dumps(riep, ensure_ascii=False))
