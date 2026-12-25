"""Scarica le tabelle di composizione CREA (alimentinutrizione.it) e le salva in dati/grezzi/crea/crea.csv.

Fonte: CREA Centro di ricerca Alimenti e Nutrizione, Tabelle di composizione degli alimenti
(aggiornamento 2019), https://www.alimentinutrizione.it - va citata nell'app.

Il sito non offre un download: lo script legge una pagina per alimento, con una pausa di 1 s
tra le richieste, e tiene una copia delle pagine in dati/grezzi/crea/html (rilanciandolo
riscarica solo quelle mancanti).

Uso (dalla cartella api):
    .venv\\Scripts\\python.exe "..\\Altro\\codici passati\\dati\\scarica_crea.py"
"""

import csv
import html
import re
import sys
import time
from pathlib import Path

import httpx

BASE = "https://www.alimentinutrizione.it/tabelle-nutrizionali/"
CARTELLA = Path(__file__).resolve().parent / "grezzi" / "crea"
CARTELLA_HTML = CARTELLA / "html"
USER_AGENT = "DietPal-progetto-universitario/0.1"
PAUSA_S = 1.0

# nome della riga nella tabella CREA -> colonna del CSV
NUTRIENTI = {
    "Energia (kcal)": "kcal",
    "Proteine (g)": "proteine",
    "Lipidi (g)": "grassi",
    "Carboidrati disponibili (g)": "carboidrati",
    "Zuccheri solubili (g)": "zuccheri",
    "Fibra totale (g)": "fibre",
    "Alcool (g)": "alcool",
    "Sodio (mg)": "sodio_mg",
}
COLONNE = ["codice", "nome", "nome_en", "categoria", "parte_edibile_pct", "porzione_g", *NUTRIENTI.values()]


def scarica(client: httpx.Client, url: str, dest: Path) -> str:
    if dest.exists() and dest.stat().st_size > 5000:
        return dest.read_text(encoding="utf-8")
    for tentativo in range(3):
        try:
            r = client.get(url)
            r.raise_for_status()
            dest.write_text(r.text, encoding="utf-8")
            time.sleep(PAUSA_S)
            return r.text
        except httpx.HTTPError as e:
            print(f"  errore {url} ({e}), riprovo...", flush=True)
            time.sleep(5 * (tentativo + 1))
    raise RuntimeError(f"Impossibile scaricare {url}")


def cella_info(pagina: str, etichetta: str) -> str:
    m = re.search(rf"<td>{re.escape(etichetta)}</td><td>([^<]*)</td>", pagina)
    return html.unescape(m.group(1)).strip() if m else ""


def numero(testo: str):
    t = html.unescape(testo).replace("\xa0", "").strip().lower()
    if t in ("", "-", "n.d.", "nd"):
        return None
    if t.startswith("tr"):  # tracce
        return 0.0
    try:
        return float(t.replace(",", "."))
    except ValueError:
        return None


def analizza_pagina(codice: str, pagina: str) -> dict:
    titolo = re.search(r'<h1 class="article-title"[^>]*>\s*([^<]+?)\s*<', pagina)
    riga = {
        "codice": codice,
        "nome": html.unescape(titolo.group(1)).strip() if titolo else "",
        "nome_en": cella_info(pagina, "English Name"),
        "categoria": cella_info(pagina, "Categoria"),
        "parte_edibile_pct": numero(cella_info(pagina, "Parte Edibile").replace("%", "")),
        "porzione_g": numero(cella_info(pagina, "Porzione").replace("g", "")),
    }
    for nome_riga, valore in re.findall(
        # il valore può essere seguito da un'icona <i ...> ("revisionato"): prendi solo il testo iniziale
        # sezioni: corponutriente (macronutrienti), corpominerali (sodio), corpovitamine
        r'<tr class="corpo(?:nutriente|minerali)"><td width="250">([^<]+)</td><td>[^<]*</td><td>([^<]*)', pagina
    ):
        colonna = NUTRIENTI.get(html.unescape(nome_riga).strip())
        if colonna:
            riga[colonna] = numero(valore)
    return riga


def main():
    CARTELLA_HTML.mkdir(parents=True, exist_ok=True)
    with httpx.Client(headers={"User-Agent": USER_AGENT}, timeout=30, follow_redirects=True) as client:
        elenco = scarica(client, BASE + "ricerca-per-alimento", CARTELLA_HTML / "_elenco.html")
        codici = sorted(set(re.findall(r"tabelle-nutrizionali/([A-Z0-9]{6})", elenco)))
        print(f"{len(codici)} alimenti nell'elenco CREA", flush=True)
        righe = []
        for i, codice in enumerate(codici, 1):
            pagina = scarica(client, BASE + codice, CARTELLA_HTML / f"{codice}.html")
            righe.append(analizza_pagina(codice, pagina))
            if i % 50 == 0:
                print(f"  {i}/{len(codici)}", flush=True)

    with open(CARTELLA / "crea.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=COLONNE)
        w.writeheader()
        w.writerows(righe)
    senza_kcal = sum(1 for r in righe if r.get("kcal") is None)
    print(f"Salvato {CARTELLA / 'crea.csv'}: {len(righe)} alimenti ({senza_kcal} senza kcal)")


if __name__ == "__main__":
    sys.exit(main())
