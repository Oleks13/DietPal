"""Ricerca nella banca dati alimenti (USDA + CREA) e calcolo dei valori nutritivi."""

import psycopg
from fastapi import HTTPException

from comune import EMBEDDING_MODEL, NUTRIENTI, RADICE, stato_app
from ricerca import espandi, modelli_parole, riordina

ALTERNATIVE = 3  # voci restituite per ogni alimento: la migliore + 2 alternative per le correzioni nell'app
CANDIDATI = 40   # voci prese dal database e poi riordinate (vedi ricerca.py)


def carica_embedding():
    from sentence_transformers import SentenceTransformer

    return SentenceTransformer(EMBEDDING_MODEL, cache_folder=str(RADICE / "modelli"),
                               model_kwargs={"use_kernels": False})


# Candidati = i più vicini per significato (pgvector) + quelli che contengono le parole della richiesta.
# Poi ricerca.riordina sceglie i migliori.
SQL_CERCA = f"""
WITH per_vettore AS (
    SELECT id FROM alimenti ORDER BY embedding <=> %(v)s::vector LIMIT %(n)s
), per_parole AS (
    -- prima le voci che contengono più parole della richiesta, a parità le più corte (più generiche)
    SELECT a.id FROM alimenti a,
         LATERAL (SELECT count(*) AS c FROM unnest(%(parole)s::text[]) AS p
                  WHERE (a.nome || ' ' || coalesce(a.nome_en, '')) ILIKE p) m
    WHERE m.c > 0
    ORDER BY m.c DESC, length(a.nome) LIMIT %(n)s * 2
)
SELECT fonte, codice, nome, nome_en, categoria, {", ".join(NUTRIENTI)},
       1 - (embedding <=> %(v)s::vector) AS somiglianza
FROM alimenti
WHERE id IN (SELECT id FROM per_vettore UNION SELECT id FROM per_parole)
"""


def _voce(riga: dict) -> dict:
    return {
        "fonte": riga["fonte"],
        "codice": riga["codice"],
        "nome": riga["nome"],
        "nome_en": riga["nome_en"],
        "categoria": riga["categoria"],
        "somiglianza": round(float(riga["somiglianza"]), 3),
        "per_100g": {k: (round(riga[k], 2) if riga[k] is not None else None) for k in NUTRIENTI},
    }


def cerca_simili(testi: list[str], n: int) -> list[list[dict]]:
    """Per ogni testo restituisce le n voci più adatte della tabella alimenti."""
    if not testi:
        return []
    modello = stato_app["embedding"]
    if modello is None or stato_app["pool"] is None:
        raise HTTPException(status_code=503, detail="Banca dati alimenti non pronta")
    # il vettore si calcola sul testo originale (CREA resta trovato come prima); per le richieste solo in
    # italiano la traduzione inglese (ricerca.espandi) serve alla ricerca per parole e al punteggio
    vettori = modello.encode([f"query: {t}" for t in testi], normalize_embeddings=True)
    testi = [espandi(t) for t in testi]
    risultati = []
    try:
        with stato_app["pool"].connection(timeout=5) as conn:
            for testo, v in zip(testi, vettori):
                vettore = "[" + ",".join(f"{x:.6f}" for x in v) + "]"
                righe = conn.execute(
                    SQL_CERCA, {"v": vettore, "n": CANDIDATI, "parole": modelli_parole(testo)}
                ).fetchall()
                risultati.append(riordina(testo, [_voce(r) for r in righe], n))
    except Exception as e:  # database spento, pool non pronto, timeout...
        raise HTTPException(status_code=503, detail=f"Database non disponibile: {e}") from e
    return risultati


def scala(per_100g: dict, grammi: float) -> dict:
    return {k: (round(v * grammi / 100, 1) if v is not None else None) for k, v in per_100g.items()}


def aggiungi_valori(alimenti: list[dict]) -> tuple[list[dict], dict, list[str]]:
    """Abbina ogni alimento riconosciuto alla banca dati e calcola i valori per i grammi stimati.
    Se il database non risponde restituisce comunque gli alimenti, senza valori, con un avviso."""
    testi = [f"{a.get('nome_en', '')} ({a.get('nome', '')})" for a in alimenti]
    avvisi = []
    try:
        simili = cerca_simili(testi, ALTERNATIVE)
    except HTTPException as e:
        simili = [[] for _ in testi]
        avvisi.append(f"Valori nutritivi non disponibili: {e.detail}")
    totale = {k: 0.0 for k in NUTRIENTI}
    uscita = []
    for a, candidati in zip(alimenti, simili):
        try:
            grammi = max(float(a.get("grammi") or 0), 0.0)
        except (TypeError, ValueError):
            grammi = 0.0
        migliore = candidati[0] if candidati else None
        valori = scala(migliore["per_100g"], grammi) if migliore else None
        if valori:
            for k, v in valori.items():
                if v is not None:
                    totale[k] += v
        uscita.append({
            "nome": a.get("nome", ""),
            "nome_en": a.get("nome_en", ""),
            "grammi": grammi,
            "confidenza": a.get("confidenza"),
            "alimento": migliore,           # voce della banca dati usata per i calcoli
            "valori": valori,               # valori per i grammi stimati
            "alternative": candidati[1:],   # altre voci simili, se l'utente vuole correggere
        })
    return uscita, {k: round(v, 1) for k, v in totale.items()}, avvisi
