"""Prova un modello di visione con un prompt sulle 33 foto di benchmark\\ e Foto benchmark\\ più le 2 foto
senza cibo di prove_modelli\\senza_cibo\\. Non tocca il progetto: usa Ollama direttamente e legge (senza
modificarli) riduci_foto, la ricerca e il calcolo dei valori di api\\.

Uso (dalla cartella api, con database e Ollama accesi):
    .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\prove_modelli\\prova.py --modello qwen3.5:9b --prompt ..\\Altro\\benchmark\\prove_modelli\\prompt\\v5_neutro.txt --etichetta P1

Ogni risposta viene giudicata con verita.json (vedi giudica()). Risultati in prove_modelli\\risultati\\.
"""

import argparse
import json
import os
import re
import sys
import time
from pathlib import Path

CARTELLA = Path(__file__).resolve().parent
BENCH = CARTELLA.parent                    # Altro\benchmark
RADICE = CARTELLA.parents[2]               # cartella del server
sys.path.insert(0, str(RADICE / "api"))
os.environ.setdefault("HF_HUB_OFFLINE", "1")

import httpx  # noqa: E402
from psycopg.rows import dict_row  # noqa: E402
from psycopg_pool import ConnectionPool  # noqa: E402

import main  # noqa: E402  (solo lettura: riduci_foto, aggiungi_valori, impostazioni)

ESTENSIONI = {".jpg", ".jpeg", ".png", ".webp"}
VERITA = json.loads((CARTELLA / "verita.json").read_text(encoding="utf-8"))
CARTELLE = [("benchmark", BENCH), ("Foto benchmark", BENCH / "Foto benchmark"),
            ("senza_cibo", CARTELLA / "senza_cibo")]


def schema(con_osservazioni: bool) -> dict:
    voce = {"type": "object",
            "properties": {"nome": {"type": "string"}, "nome_en": {"type": "string"},
                           "grammi": {"type": "number"}, "confidenza": {"type": "number"}},
            "required": ["nome", "nome_en", "grammi", "confidenza"]}
    props = {"piatto": {"type": "string"}, "alimenti": {"type": "array", "items": voce}}
    if con_osservazioni:
        props = {"osservazioni": {"type": "string"}, **props}
    return {"type": "object", "properties": props, "required": list(props)}


def giudica(cartella: str, foto: str, risposta: dict, totale_kcal: float) -> dict:
    """giusta = nome giusto e kcal nell'intervallo; approssimata = nome giusto e kcal entro il 30% fuori
    dall'intervallo, oppure nome sbagliato ma kcal nell'intervallo; sbagliata = il resto."""
    v = VERITA[cartella][foto]
    alimenti = risposta.get("alimenti", [])
    if v.get("vuoto"):
        return {"esito": "giusta" if not alimenti else "sbagliata", "nome_ok": not alimenti, "kcal_ok": True}
    testo = " ".join([risposta.get("piatto", "")] +
                     [f"{a.get('nome', '')} {a.get('nome_en', '')}" for a in alimenti]).lower()
    nome_ok = bool(re.search(v["nomi"], testo)) and not (v.get("esclusi") and re.search(v["esclusi"], testo))
    lo, hi = v["kcal"]
    kcal_ok = lo <= totale_kcal <= hi
    kcal_vicine = lo * 0.7 <= totale_kcal <= hi * 1.3
    if nome_ok and kcal_ok:
        esito = "giusta"
    elif (nome_ok and kcal_vicine) or (not nome_ok and kcal_ok):
        esito = "approssimata"
    else:
        esito = "sbagliata"
    return {"esito": esito, "nome_ok": nome_ok, "kcal_ok": kcal_ok}


def chiama(client: httpx.Client, richiesta: dict) -> dict:
    for _ in range(2):  # a volte il caricamento sulla GPU fallisce: un secondo tentativo
        r = client.post(f"{main.OLLAMA_URL}/api/chat", json=richiesta)
        corpo = r.json()
        if "error" not in corpo:
            return corpo
        if "think" in corpo["error"].lower() and "think" in richiesta:  # modello senza "thinking"
            richiesta = {k: v for k, v in richiesta.items() if k != "think"}
    return corpo


def in_gpu(client: httpx.Client, modello: str) -> str:
    for m in client.get(f"{main.OLLAMA_URL}/api/ps").json().get("models", []):
        if m["name"].startswith(modello.split(":")[0]):
            return f"{100 * m.get('size_vram', 0) / max(m.get('size', 1), 1):.0f}% in GPU, {m.get('size', 0) / 1e9:.1f} GB"
    return "non caricato"


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--modello", required=True)
    ap.add_argument("--prompt", required=True)
    ap.add_argument("--etichetta", required=True)
    ap.add_argument("--num-ctx", type=int, default=main.OPZIONI_MODELLO["num_ctx"])
    ap.add_argument("--num-predict", type=int, default=512)
    ap.add_argument("--think", action="store_true", help="lascia ragionare il modello (molto più lento)")
    ap.add_argument("--solo", nargs="*", help="solo queste foto (nomi dei file)")
    args = ap.parse_args()

    prompt = Path(args.prompt).read_text(encoding="utf-8-sig").strip()
    sch = schema("'osservazioni'" in prompt)
    opzioni = {"num_ctx": args.num_ctx, "temperature": 0, "num_predict": args.num_predict}
    main.stato_app["embedding"] = main.carica_embedding()
    main.stato_app["pool"] = ConnectionPool(main.DATABASE_URL, min_size=1, max_size=2,
                                            kwargs={"row_factory": dict_row})
    foto = [(nome, p) for nome, c in CARTELLE for p in sorted(c.iterdir())
            if p.suffix.lower() in ESTENSIONI and (not args.solo or p.name in args.solo)]

    risultati = []
    with httpx.Client(timeout=600) as client:
        # caricamento del modello prima di misurare i tempi (con una foto vera: carica anche la parte visiva)
        chiama(client, {"model": args.modello, "stream": False, "think": args.think, "format": sch,
                        "keep_alive": "10m", "options": opzioni,
                        "messages": [{"role": "user", "content": prompt,
                                      "images": [main.riduci_foto(foto[0][1].read_bytes())]}]})
        gpu = in_gpu(client, args.modello)
        print(f"{args.modello} | {args.etichetta} | {gpu}\n", flush=True)
        for cartella, f in foto:
            richiesta = {"model": args.modello, "stream": False, "think": args.think, "format": sch,
                         "keep_alive": "10m", "options": opzioni,
                         "messages": [{"role": "user", "content": prompt,
                                       "images": [main.riduci_foto(f.read_bytes())]}]}
            t = time.time()
            corpo = chiama(client, richiesta)
            secondi = round(time.time() - t, 1)
            try:
                risposta = json.loads(corpo["message"]["content"])
            except (KeyError, json.JSONDecodeError, TypeError):
                risposta = {"piatto": "ERRORE", "alimenti": [], "grezzo": str(corpo)[:300]}
            alimenti, totale, _ = main.aggiungi_valori(risposta.get("alimenti", []))
            giudizio = giudica(cartella, f.name, risposta, totale["kcal"])
            risultati.append({
                "cartella": cartella, "foto": f.name, "cosa": VERITA[cartella][f.name]["cosa"],
                "secondi": secondi, "token": corpo.get("eval_count"), **giudizio,
                "osservazioni": risposta.get("osservazioni"), "piatto": risposta.get("piatto", ""),
                "voci": [{"nome": a["nome"], "nome_en": a["nome_en"], "grammi": a["grammi"],
                          "voce_db": (a["alimento"] or {}).get("nome"), "kcal": (a["valori"] or {}).get("kcal")}
                         for a in alimenti],
                "totale_kcal": totale["kcal"]})
            voci = "; ".join(f"{a['nome']} {a['grammi']:g}g -> {(a['alimento'] or {}).get('nome', '-')}"
                             for a in alimenti)
            print(f"{giudizio['esito'][:4]:4} {secondi:5}s {f.name[:24]:24} {totale['kcal']:6.0f} kcal | "
                  f"{risposta.get('piatto', '')[:40]:40} | {voci[:150]}", flush=True)
        client.post(f"{main.OLLAMA_URL}/api/generate", json={"model": args.modello, "keep_alive": 0})

    cibo = [r for r in risultati if r["cartella"] != "senza_cibo"]
    conta = {e: sum(r["esito"] == e for r in cibo) for e in ("giusta", "approssimata", "sbagliata")}
    tempi = sorted(r["secondi"] for r in risultati)
    riepilogo = {"modello": args.modello, "etichetta": args.etichetta, "prompt_file": Path(args.prompt).name,
                 "think": args.think, "num_ctx": args.num_ctx, "gpu": gpu, **conta,
                 "nomi_giusti": sum(r["nome_ok"] for r in cibo),
                 "senza_cibo_ok": sum(r["esito"] == "giusta" for r in risultati if r["cartella"] == "senza_cibo"),
                 "secondi_medi": round(sum(tempi) / len(tempi), 1), "secondi_mediana": tempi[len(tempi) // 2],
                 "secondi_max": tempi[-1]}
    nome_file = f"{args.etichetta}_{args.modello.replace(':', '-').replace('/', '-')}.json"
    (CARTELLA / "risultati" / nome_file).write_text(
        json.dumps({"riepilogo": riepilogo, "prompt": prompt, "risultati": risultati}, ensure_ascii=False, indent=1),
        encoding="utf-8")
    print(f"\n{json.dumps(riepilogo, ensure_ascii=False)}\nSalvato in prove_modelli\\risultati\\{nome_file}")
