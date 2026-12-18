"""Unisce USDA FoodData Central e CREA in un'unica tabella `alimenti` (valori per 100 g)
e calcola i vettori per la ricerca per significato (pgvector).

Fonti (in dati/grezzi/, escluse da Git):
  usda/foundation.zip   USDA Foundation Foods         (fdc.nal.usda.gov, pubblico dominio)
  usda/sr_legacy.zip    USDA SR Legacy
  usda/fndds.zip        USDA FNDDS (Survey)
  crea/crea.csv         CREA Alimenti e Nutrizione   (creato da dati/scarica_crea.py; citare la fonte)

Uso (dalla cartella api, con il database acceso):
    .venv\\Scripts\\python.exe "..\\Altro\\codici passati\\dati\\pulisci_e_carica.py"

La tabella `alimenti` viene ricreata da zero ogni volta: è solo un riferimento, il diario sta nell'app.
Produce anche dati/grezzi/alimenti_uniti.csv (stessi dati, senza vettori) per controllarli a mano.
"""

import csv
import io
import os
import sys
import time
import zipfile
from pathlib import Path

import psycopg
from dotenv import load_dotenv

RADICE = Path(__file__).resolve().parents[3]  # cartella del server (questo file è in Altro\codici passati\dati)
GREZZI = Path(__file__).resolve().parent / "grezzi"
load_dotenv(RADICE / ".env")

MODELLO_EMBEDDING = os.getenv("EMBEDDING_MODEL", "intfloat/multilingual-e5-small")
DIM_EMBEDDING = 384

NUTRIENTI = ["kcal", "proteine", "carboidrati", "grassi", "fibre", "zuccheri", "sodio_mg", "alcool"]

# Foundation e SR Legacy usano gli id FDC; FNDDS usa i vecchi numeri dei nutrienti
PER_ID = {
    1008: "kcal", 2048: "kcal_atwater_specifico", 2047: "kcal_atwater_generale",
    1003: "proteine", 1004: "grassi", 1005: "carboidrati", 1050: "carboidrati_somma",
    1079: "fibre", 2000: "zuccheri", 1063: "zuccheri_nlea", 1093: "sodio_mg", 1018: "alcool",
}
PER_NUMERO = {
    208: "kcal", 203: "proteine", 204: "grassi", 205: "carboidrati",
    291: "fibre", 269: "zuccheri", 307: "sodio_mg", 221: "alcool",
}
DATASET_USDA = [
    # fonte,            file,             data_type principale,  codifica nutrienti
    ("usda_foundation", "foundation.zip", "foundation_food", PER_ID),
    ("usda_sr", "sr_legacy.zip", "sr_legacy_food", PER_ID),
    ("usda_fndds", "fndds.zip", "survey_fndds_food", PER_NUMERO),
]

SCHEMA = f"""
DROP TABLE IF EXISTS alimenti;
CREATE TABLE alimenti (
    id          SERIAL PRIMARY KEY,
    fonte       TEXT NOT NULL,      -- crea, usda_foundation, usda_sr, usda_fndds
    codice      TEXT NOT NULL,      -- codice nella fonte (CREA) o fdc_id (USDA)
    nome        TEXT NOT NULL,      -- italiano per CREA, inglese per USDA
    nome_en     TEXT,
    categoria   TEXT,
    -- valori per 100 g di parte edibile
    kcal        REAL,
    proteine    REAL,
    carboidrati REAL,
    grassi      REAL,
    fibre       REAL,
    zuccheri    REAL,
    sodio_mg    REAL,
    alcool      REAL,
    embedding   vector({DIM_EMBEDDING}),
    UNIQUE (fonte, codice)
);
"""


def num(v):
    if v is None:
        return None
    v = str(v).strip()
    if v == "":
        return None
    try:
        return float(v)
    except ValueError:
        return None


def completa(r: dict) -> dict:
    """Sceglie il valore migliore tra le varianti USDA e calcola l'energia se manca."""
    if r.get("kcal") is None:
        r["kcal"] = r.get("kcal_atwater_specifico") or r.get("kcal_atwater_generale")
    if r.get("carboidrati") is None:
        r["carboidrati"] = r.get("carboidrati_somma")
    if r.get("zuccheri") is None:
        r["zuccheri"] = r.get("zuccheri_nlea")
    if r.get("kcal") is None and r.get("proteine") is not None and r.get("grassi") is not None:
        r["kcal"] = round(4 * (r.get("proteine") or 0) + 4 * (r.get("carboidrati") or 0)
                          + 9 * (r.get("grassi") or 0) + 7 * (r.get("alcool") or 0), 1)
    return r


def leggi_usda(fonte: str, file: str, data_type: str, codifica: dict) -> list[dict]:
    z = zipfile.ZipFile(GREZZI / "usda" / file)

    def leggi(nome):
        percorso = next(n for n in z.namelist() if n.endswith("/" + nome))
        return csv.DictReader(io.TextIOWrapper(z.open(percorso), encoding="utf-8"))

    # categorie: food_category.csv (Foundation/SR) oppure wweia_food_category.csv (FNDDS)
    categorie = {}
    nomi = z.namelist()
    if any(n.endswith("/food_category.csv") for n in nomi):
        categorie = {r["id"]: r["description"] for r in leggi("food_category.csv")}
    elif any(n.endswith("/wweia_food_category.csv") for n in nomi):
        categorie = {r["wweia_food_category"]: r["wweia_food_category_description"]
                     for r in leggi("wweia_food_category.csv")}

    alimenti = {}
    for r in leggi("food.csv"):
        if r["data_type"] == data_type:
            alimenti[r["fdc_id"]] = {
                "fonte": fonte, "codice": r["fdc_id"], "nome": r["description"].strip(),
                "nome_en": r["description"].strip(),
                "categoria": categorie.get(r["food_category_id"], ""),
            }
    for r in leggi("food_nutrient.csv"):
        a = alimenti.get(r["fdc_id"])
        if a is None:
            continue
        chiave = codifica.get(int(float(r["nutrient_id"])))
        if chiave and a.get(chiave) is None:
            a[chiave] = num(r["amount"])
    return [completa(a) for a in alimenti.values()]


def leggi_crea() -> list[dict]:
    percorso = GREZZI / "crea" / "crea.csv"
    if not percorso.exists():
        print("  (crea.csv non trovato: lancia prima dati/scarica_crea.py)")
        return []
    righe = []
    with open(percorso, encoding="utf-8") as f:
        for r in csv.DictReader(f):
            a = {"fonte": "crea", "codice": r["codice"], "nome": r["nome"], "nome_en": r["nome_en"],
                 "categoria": r["categoria"]}
            for k in NUTRIENTI:
                a[k] = num(r.get(k))
            righe.append(completa(a))
    return righe


def testo_ricerca(a: dict) -> str:
    # e5 vuole il prefisso "passage: " per i documenti e "query: " per le domande
    if a["fonte"] == "crea" and a["nome_en"]:
        return f"passage: {a['nome']} ({a['nome_en']})"
    return f"passage: {a['nome']}"


def main():
    t0 = time.time()
    alimenti = []
    for fonte, file, tipo, codifica in DATASET_USDA:
        righe = leggi_usda(fonte, file, tipo, codifica)
        print(f"{fonte:16} {len(righe):6} alimenti", flush=True)
        alimenti += righe
    crea = leggi_crea()
    print(f"{'crea':16} {len(crea):6} alimenti", flush=True)
    alimenti += crea

    # scarta voci senza energia o senza nome
    prima = len(alimenti)
    alimenti = [a for a in alimenti if a.get("kcal") is not None and a["nome"]]
    print(f"Totale: {len(alimenti)} alimenti ({prima - len(alimenti)} scartati senza kcal)", flush=True)

    with open(GREZZI / "alimenti_uniti.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=["fonte", "codice", "nome", "nome_en", "categoria", *NUTRIENTI],
                           extrasaction="ignore")
        w.writeheader()
        w.writerows(alimenti)

    print(f"Calcolo i vettori con {MODELLO_EMBEDDING} (qualche minuto sul processore)...", flush=True)
    from sentence_transformers import SentenceTransformer

    modello = SentenceTransformer(MODELLO_EMBEDDING, cache_folder=str(RADICE / "modelli"),
                                  model_kwargs={"use_kernels": False})
    vettori = modello.encode([testo_ricerca(a) for a in alimenti], batch_size=128,
                             normalize_embeddings=True, show_progress_bar=True)

    print("Carico nel database...", flush=True)
    colonne = ["fonte", "codice", "nome", "nome_en", "categoria", *NUTRIENTI, "embedding"]
    with psycopg.connect(os.environ["DATABASE_URL"]) as conn:
        conn.execute("CREATE EXTENSION IF NOT EXISTS vector")
        conn.execute(SCHEMA)
        with conn.cursor().copy(f"COPY alimenti ({', '.join(colonne)}) FROM STDIN") as copy:
            for a, v in zip(alimenti, vettori):
                vettore = "[" + ",".join(f"{x:.6f}" for x in v) + "]"
                copy.write_row([a["fonte"], a["codice"], a["nome"], a.get("nome_en"), a.get("categoria"),
                                *[a.get(k) for k in NUTRIENTI], vettore])
        conn.execute("CREATE INDEX alimenti_embedding_idx ON alimenti USING hnsw (embedding vector_cosine_ops)")
        conn.execute("ANALYZE alimenti")
        per_fonte = conn.execute("SELECT fonte, count(*) FROM alimenti GROUP BY fonte ORDER BY fonte").fetchall()
        dimensione = conn.execute("SELECT pg_size_pretty(pg_total_relation_size('alimenti'))").fetchone()[0]

    print("Fatto in", round(time.time() - t0), "s:", dict(per_fonte), "- dimensione tabella:", dimensione)


if __name__ == "__main__":
    sys.exit(main())
