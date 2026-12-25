"""API locale di DietPal.

Avvio (dalla cartella api):
    .venv\\Scripts\\python.exe -m uvicorn main:app --host 127.0.0.1 --port 8000

Endpoint (tutti con header X-API-Key, tranne /salute):
    GET    /salute                  stato di API, database, Ollama, chat aperte
    POST   /analizza                foto del pasto -> alimenti, grammi e valori nutritivi
    POST   /analizza?finto=1        come sopra ma con alimenti fissi, senza modello di visione
    GET    /alimenti/cerca?q=...    cerca un alimento nella banca dati (per le correzioni nell'app)
    POST   /chat                    apre la chat dei consigli con il diario recente (vedi chat.py)
    POST   /chat/{id}/messaggi      domanda -> risposta (?stream=1 a pezzi)
    DELETE /chat/{id}               chiude la chat e cancella il diario dal server
    GET    /docs                    pagina di prova (solo dal PC: da Internet non è visibile)

Il server non salva nulla dell'utente: il diario lo tiene l'app sul telefono.
Valori nutritivi: USDA FoodData Central e CREA Centro di ricerca Alimenti e Nutrizione.
"""

import asyncio
import base64
import io
import json
from contextlib import asynccontextmanager

import httpx
from fastapi import Depends, FastAPI, File, HTTPException, Query, Request, UploadFile
from fastapi.concurrency import run_in_threadpool
from PIL import Image, ImageOps, UnidentifiedImageError
from psycopg.rows import dict_row
from psycopg_pool import ConnectionPool
from slowapi.errors import RateLimitExceeded

import chat
# importati anche per gli script di benchmark (main.cerca_simili, main.SQL_CERCA, ...)
from banca_dati import SQL_CERCA, _voce, aggiungi_valori, carica_embedding, cerca_simili, scala  # noqa: F401
from comune import (CHAT_MODEL, DATABASE_URL, FONTI_DATI, OLLAMA_KEEP_ALIVE, OLLAMA_MODEL,  # noqa: F401
                    OLLAMA_URL, OPZIONI_MODELLO, PRECARICA_MODELLO, TIENI_SVEGLIO, JSONUtf8, aggiorna_sveglia,
                    chiave_valida, limiter, stato_app, verifica_chiave)

FOTO_LATO_MAX = 768
MAX_FOTO_BYTES = 8 * 1024 * 1024
# oltre questi pixel la foto si rifiuta (es. PNG "trappola" da pochi KB ma di 20.000 x 20.000 pixel);
# le fotocamere dei telefoni arrivano di solito a 108 megapixel
MAX_PIXEL = 110_000_000
TIPI_IMMAGINE = {"image/jpeg", "image/jpg", "image/png", "image/webp", "application/octet-stream"}

# ---------------------------------------------------------------- protezione delle richieste

PERCORSI_DOCS = {"/docs", "/redoc", "/openapi.json", "/docs/oauth2-redirect"}
PERCORSI_LIBERI = {"/salute"} | PERCORSI_DOCS
LIMITE_CORPO = {"/analizza": MAX_FOTO_BYTES + 1024 * 1024}  # foto + campi del modulo
LIMITE_CORPO_ALTRI = 2 * 1024 * 1024                       # es. diario della chat


class Protezione:
    """Controlli fatti PRIMA di leggere il corpo della richiesta (importante con l'API esposta via ngrok):
    - chiave X-API-Key obbligatoria (tranne /salute e la documentazione);
    - corpo con Content-Length dichiarato e non troppo grande;
    - documentazione (/docs) visibile solo dal PC, non da Internet."""

    def __init__(self, app):
        self.app = app

    async def __call__(self, scope, receive, send):
        if scope["type"] != "http":
            return await self.app(scope, receive, send)
        percorso = scope["path"]
        intestazioni = {k.decode("latin-1").lower(): v.decode("latin-1") for k, v in scope["headers"]}
        da_internet = "x-forwarded-for" in intestazioni or "x-forwarded-host" in intestazioni
        if percorso in PERCORSI_DOCS and da_internet:
            return await JSONUtf8({"detail": "Not Found"}, status_code=404)(scope, receive, send)
        if percorso not in PERCORSI_LIBERI and not chiave_valida(intestazioni.get("x-api-key")):
            return await JSONUtf8({"detail": "Chiave API mancante o errata"}, status_code=401)(scope, receive, send)
        if scope["method"] in ("POST", "PUT", "PATCH"):
            lunghezza = intestazioni.get("content-length")
            if lunghezza is None:
                # senza Content-Length il corpo c'è solo se arriva "a pezzi" (chunked): lo rifiutiamo,
                # perché non si può sapere in anticipo quanto è grande
                if "transfer-encoding" in intestazioni:
                    return await JSONUtf8({"detail": "Serve l'header Content-Length"},
                                          status_code=411)(scope, receive, send)
            elif not lunghezza.isdigit():
                return await JSONUtf8({"detail": "Content-Length non valido"}, status_code=400)(scope, receive, send)
            elif int(lunghezza) > LIMITE_CORPO.get(percorso, LIMITE_CORPO_ALTRI):
                return await JSONUtf8({"detail": "Richiesta troppo grande"}, status_code=413)(scope, receive, send)
        return await self.app(scope, receive, send)


# ---------------------------------------------------------------- avvio e manutenzione

async def manutenzione():
    """Ogni minuto: chiude le chat abbandonate e, se richiesto, tiene sveglio il PC finché è in carica."""
    while True:
        await chat.rimuovi_scadute()
        stato_app["sveglio"] = aggiorna_sveglia(TIENI_SVEGLIO)
        await asyncio.sleep(60)


@asynccontextmanager
async def lifespan(_app: FastAPI):
    # Il pool si apre senza aspettare il database: se non è ancora pronto, riprova da solo in background.
    # (Con open(wait=True) e database spento, psycopg_pool chiude il pool per sempre e la ricerca
    # alimenti resta rotta fino al riavvio dell'API.) check: scarta le connessioni morte, per esempio
    # dopo un riavvio del container del database.
    stato_app["pool"] = ConnectionPool(DATABASE_URL, min_size=1, max_size=4, open=False,
                                       kwargs={"row_factory": dict_row},
                                       check=ConnectionPool.check_connection)
    stato_app["pool"].open()
    stato_app["embedding"] = await run_in_threadpool(carica_embedding)
    # Di norma il modello di visione si carica alla prima foto e si scarica dopo OLLAMA_KEEP_ALIVE
    # di inattività. Con PRECARICA_MODELLO=1 lo carica subito (prima foto più veloce, GPU occupata).
    if PRECARICA_MODELLO:
        try:
            async with httpx.AsyncClient(timeout=120) as client:
                await client.post(f"{OLLAMA_URL}/api/generate", json={
                    "model": OLLAMA_MODEL, "keep_alive": OLLAMA_KEEP_ALIVE, "options": OPZIONI_MODELLO})
        except httpx.HTTPError:
            pass
    compito = asyncio.create_task(manutenzione())
    yield
    compito.cancel()
    await chat.chiudi_tutte()
    aggiorna_sveglia(False)
    stato_app["pool"].close()


async def troppe_richieste(_request: Request, exc: RateLimitExceeded) -> JSONUtf8:
    """429 con il campo "detail", come tutti gli altri errori (slowapi di suo risponde con "error")."""
    return JSONUtf8({"detail": f"Troppe richieste (limite: {exc.detail}). Riprova tra un minuto."},
                    status_code=429)


app = FastAPI(title="DietPal API", version="0.5.0", lifespan=lifespan, default_response_class=JSONUtf8)
app.state.limiter = limiter
app.add_exception_handler(RateLimitExceeded, troppe_richieste)
app.add_middleware(Protezione)
app.include_router(chat.router)

# ---------------------------------------------------------------- riconoscimento delle foto

# Nota: gli esempi nel prompt sono volutamente su cibi diversi da quelli di prova, perché il
# modello tende a ripeterli. Un prompt troppo "prudente" lo porta a rispondere "nessun cibo"
# (es. con una teglia intera): prima di cambiarlo, riprova tutte le foto in benchmark\.
# Versione 4 (benchmark del 04/12/2026 su 16 foto): i piatti composti sono una sola voce, così le
# calorie non vengono contate due volte (es. "pizza" + "mozzarella" + "salsa"), e gli ingredienti di
# scena intorno al piatto sono ignorati.
# Versione 5 (15/12/2026, 33 foto di benchmark\ e Foto benchmark\, testo anche in benchmark\prompt_v5.txt):
# - campo 'osservazioni' scritto PRIMA del nome: il modello descrive ingredienti e condimento e solo dopo
#   sceglie il nome, così riconosce più spesso la ricetta (carbonara, ramen, pasta alla panna...);
# - nome della ricetta invece dell'elenco degli ingredienti, con i condimenti tipici della pasta;
# - 'nome_en' nello stile USDA ("cibo principale, dettagli"): la ricerca in banca dati sbaglia molto meno
#   (es. "Snails, French-style" trova le lumache, "Snails in garlic sauce" trovava "Garlic sauce");
# - peso della sola parte che si mangia, peso = pezzi x peso di un pezzo, più pesi tipici.
# Gli esempi non usano cibi delle foto di prova perché il modello li copia ("zucchini, grilled" in un
# prompt di prova ha fatto diventare zucchine la zucca). Costo: circa 6 s a foto invece di 3.
# Versione 6 (16/12/2026, insieme al passaggio a qwen3.5:9b; testo anche in benchmark\prompt_v6.txt): come la v5
# senza i nomi di piatti delle foto di prova, più la grandezza della porzione rispetto a piatto e posate nelle
# osservazioni e pesi tipici di torta intera e condimenti. Confronto dei modelli in prove_modelli\.
# Versione 7 (17/12/2026; testo anche in Altro\benchmark\prompt_v7.txt): la v6 con osservazioni di al massimo 35
# parole. Stessa precisione (33 foto italiane: 21 giuste contro 22; Nutrition5k: errore mediano 61% contro 57%)
# ma circa 1 s in meno a foto. Le versioni che stimano i grammi dal volume del piatto vanno meglio su Nutrition5k
# (piatti misti americani) ma peggio sui piatti italiani interi: vedi Altro\benchmark\nutrition5k\RESOCONTO_COMPLETO.md.
# Versione 8 (17/12/2026; testo anche in Altro\benchmark\prompt_v8.txt, era v7_veloce2 nelle prove): prompt corto,
# grammi stimati da quanta parte del piatto occupa il cibo, frutta e verdura con i nomi singoli. Scelta su
# Nutrition5k (150 piatti mai usati, con la correzione dei piatti misti): riconoscimento F1 71,8 (v7: 69,9),
# errore medio sulle calorie +7% (v7: +48%), 4,1 s a foto. Sulle 33 foto italiane 28 nomi giusti su 33 (v7: 30).
PROMPT = (
    "Sei un nutrizionista italiano. Registra nel diario il cibo della porzione nella foto.\n"
    "- 'osservazioni': al massimo 25 parole: i cibi che vedi e, per ciascuno, quanta parte del piatto "
    "occupa (un quarto, metà, tutto) o quanti pezzi sono.\n"
    "- 'piatto': breve descrizione in italiano.\n"
    "- 'alimenti': una voce per ogni cibo distinto (carne, contorno, frutta, pane...). Una ricetta o un "
    "piatto composto (pizza, lasagna, zuppa, panino, pasta condita, piatto unico) è UNA voce con il suo "
    "nome, non l'elenco degli ingredienti. Ignora cibi di scena, in altri piatti o tagliati dal bordo "
    "della foto, e i condimenti che non si vedono. Più pezzi uguali: una voce con il numero di pezzi nel "
    "nome. Per frutta e verdura scrivi il nome di ogni frutto o ortaggio (es. 'fragole', 'zucchine'), non"
    " 'frutta mista' o 'verdure miste'.\n"
    "- Per ogni voce: 'nome' in italiano (il nome della ricetta se la riconosci); 'nome_en' in inglese "
    "stile USDA, prima il cibo principale e poi i dettagli (es. 'Chicken breast, grilled'); 'confidenza' "
    "da 0 a 1; 'grammi' = peso della parte che si mangia, cotto, stimato dal volume che vedi: in un "
    "piatto piano di circa 26 cm un cibo in strato basso su un quarto del piatto pesa 50-100 g, su metà "
    "piatto 120-200 g, su tutto il piatto 250-400 g, di più solo se il mucchio è alto; nel dubbio scegli "
    "il valore più basso; insalata a foglia 30-80 g a mucchio; frutta a pezzi 80-120 g a manciata; carne "
    "o pesce grande come il palmo 100-150 g; pizza intera 300-450 g; fetta di torta 80-150 g; biscotto "
    "10-25 g; frutto medio 120-180 g.\n"
    "Se nella foto non c'è cibo: piatto vuoto e alimenti vuoto."
)

# 'osservazioni' viene per prima apposta (il modello scrive i campi in ordine); non va all'app.
SCHEMA = {
    "type": "object",
    "properties": {
        "osservazioni": {"type": "string"},
        "piatto": {"type": "string"},
        "alimenti": {
            "type": "array",
            "items": {
                "type": "object",
                "properties": {
                    "nome": {"type": "string"},
                    "nome_en": {"type": "string"},
                    "grammi": {"type": "number"},
                    "confidenza": {"type": "number"},
                },
                "required": ["nome", "nome_en", "grammi", "confidenza"],
            },
        },
    },
    "required": ["osservazioni", "piatto", "alimenti"],
}

ALIMENTI_FINTI = {
    "piatto": "pasta al pomodoro con insalata",
    "alimenti": [
        {"nome": "pasta al pomodoro", "nome_en": "pasta with tomato sauce", "grammi": 250, "confidenza": 0.9},
        {"nome": "insalata verde", "nome_en": "lettuce, raw", "grammi": 80, "confidenza": 0.8},
        {"nome": "olio d'oliva", "nome_en": "olive oil", "grammi": 10, "confidenza": 0.7},
    ],
}


# Correzione dei grammi nei piatti misti (17/12/2026, benchmark Nutrition5k con piatti pesati): quando il modello
# trova almeno 2 cibi diversi nella foto sovrastima i grammi; moltiplicarli per 0,8 porta l'errore mediano sulle
# calorie dal 61% al 48% (150 piatti mai usati per scegliere i valori) senza cambiare le 33 foto italiane, che
# sono quasi sempre un solo piatto. Vedi Altro\benchmark\nutrition5k\RESOCONTO_COMPLETO.md.
PIATTO_MISTO_VOCI = 2
PIATTO_MISTO_FATTORE = 0.8


def correggi_grammi(alimenti: list[dict]) -> list[dict]:
    """Applica la correzione dei piatti misti alle voci del modello (prima della ricerca in banca dati)."""
    if len(alimenti) < PIATTO_MISTO_VOCI:
        return alimenti
    out = []
    for a in alimenti:
        try:
            grammi = float(a.get("grammi") or 0)
        except (TypeError, ValueError):
            grammi = 0.0
        out.append({**a, "grammi": round(grammi * PIATTO_MISTO_FATTORE)})
    return out


def per_l_app(alimenti: list[dict]) -> list[dict]:
    """Voci per la risposta di /analizza: con i valori per 100 g (per ricalcolare se l'utente cambia
    i grammi). Anche le alternative hanno i valori già calcolati sugli stessi grammi, così l'app li può
    mostrare senza fare conti. Le fonti dei dati non vengono mandate."""
    return [{
        "nome": a["nome"],
        "nome_en": a["nome_en"],
        "grammi": a["grammi"],
        "confidenza": a["confidenza"],
        "alimento": a["alimento"],
        "valori": a["valori"],
        "alternative": [{**alt, "valori": scala(alt["per_100g"], a["grammi"])} for alt in a["alternative"]],
    } for a in alimenti]


def riduci_foto(dati: bytes) -> str:
    """Ruota secondo EXIF, riduce al lato massimo e ricodifica in JPEG (base64).
    Lavoro pesante per il processore: va chiamata in un thread (run_in_threadpool), non nel ciclo dell'API."""
    try:
        img = Image.open(io.BytesIO(dati))  # legge solo l'intestazione: dimensioni note, pixel non ancora caricati
        if img.width * img.height > MAX_PIXEL:
            raise HTTPException(status_code=413, detail="Immagine troppo grande (troppi pixel)")
        img = ImageOps.exif_transpose(img).convert("RGB")
    except Image.DecompressionBombError as e:
        raise HTTPException(status_code=413, detail="Immagine troppo grande (troppi pixel)") from e
    except (UnidentifiedImageError, OSError) as e:
        raise HTTPException(status_code=415, detail="Immagine non leggibile: usa JPEG, PNG o WebP") from e
    img.thumbnail((FOTO_LATO_MAX, FOTO_LATO_MAX))
    buf = io.BytesIO()
    img.save(buf, "JPEG", quality=85)
    return base64.b64encode(buf.getvalue()).decode()


async def riconosci(dati: bytes) -> tuple[dict, float]:
    foto = await run_in_threadpool(riduci_foto, dati)
    richiesta = {
        "model": OLLAMA_MODEL,
        "stream": False,
        "think": False,
        "format": SCHEMA,
        "keep_alive": OLLAMA_KEEP_ALIVE,
        "options": OPZIONI_MODELLO,
        "messages": [{"role": "user", "content": PROMPT, "images": [foto]}],
    }
    # Due tentativi: a volte il caricamento del modello sulla GPU fallisce (errore CUDA) e il
    # secondo tentativo va a buon fine.
    ultimo_errore = None
    async with httpx.AsyncClient(timeout=httpx.Timeout(180, connect=10)) as client:
        for _ in range(2):
            try:
                r = await client.post(f"{OLLAMA_URL}/api/chat", json=richiesta)
                r.raise_for_status()
                break
            except httpx.HTTPError as e:
                ultimo_errore = e
        else:
            raise HTTPException(status_code=503, detail=f"Modello di visione non disponibile: {ultimo_errore}")
    corpo = r.json()
    try:
        risultato = json.loads(corpo["message"]["content"])
    except (KeyError, json.JSONDecodeError) as e:
        raise HTTPException(status_code=502, detail="Risposta del modello non valida, riprova") from e
    return risultato, round(corpo.get("total_duration", 0) / 1e9, 1)


# ---------------------------------------------------------------- endpoint

def conta_alimenti() -> int:
    # usa il pool dell'API (non una connessione a parte): così /salute mostra lo stato che vedono gli endpoint
    with stato_app["pool"].connection(timeout=3) as conn:
        return conn.execute("SELECT count(*) AS n FROM alimenti").fetchone()["n"]


@app.get("/salute")
async def salute():
    stato = {"api": "ok", "database": "ko", "alimenti": 0, "ricerca": "ko", "ollama": "ko",
             "in_memoria": [], "chat_aperte": len(chat.sessioni), "pc_sveglio": stato_app.get("sveglio", False)}
    try:
        stato["alimenti"] = await run_in_threadpool(conta_alimenti)
        stato["database"] = "ok"
    except Exception:
        pass
    if stato_app["embedding"] is not None:
        stato["ricerca"] = "ok"
    try:
        async with httpx.AsyncClient(timeout=3) as client:
            modelli = [m["name"] for m in (await client.get(f"{OLLAMA_URL}/api/tags")).json().get("models", [])]
            stato["in_memoria"] = [m["name"] for m in (await client.get(f"{OLLAMA_URL}/api/ps")).json().get("models", [])]
        mancanti = [m for m in (OLLAMA_MODEL, CHAT_MODEL) if m not in modelli]
        stato["ollama"] = "ok" if not mancanti else "manca " + ", ".join(mancanti)
    except Exception:
        pass
    return stato


@app.post("/analizza", dependencies=[Depends(verifica_chiave)])
@limiter.limit("10/minute")
async def analizza(
    request: Request,
    foto: UploadFile | None = File(None, description="foto del pasto (JPEG, PNG o WebP, max 8 MB)"),
    finto: int = Query(0, description="1 = alimenti fissi di esempio, senza modello di visione"),
):
    if finto:
        risultato, secondi = ALIMENTI_FINTI, 0.0
    else:
        if foto is None:
            raise HTTPException(status_code=400, detail="Manca la foto (campo 'foto')")
        if foto.content_type and foto.content_type.lower() not in TIPI_IMMAGINE:
            raise HTTPException(status_code=415, detail="Formato non supportato: usa JPEG, PNG o WebP")
        dati = await foto.read(MAX_FOTO_BYTES + 1)
        if len(dati) > MAX_FOTO_BYTES:
            raise HTTPException(status_code=413, detail="Foto troppo grande (max 8 MB)")
        risultato, secondi = await riconosci(dati)

    voci = risultato.get("alimenti", []) if finto else correggi_grammi(risultato.get("alimenti", []))
    alimenti, totale, avvisi = await run_in_threadpool(aggiungi_valori, voci)
    return {
        "finto": bool(finto),
        "modello": None if finto else OLLAMA_MODEL,
        "secondi": secondi,
        # senza cibo il modello a volte scrive "piatto vuoto": il contratto con l'app vuole ""
        "piatto": risultato.get("piatto", "") if alimenti else "",
        "alimenti": per_l_app(alimenti),
        "totale": totale,
        "avvisi": avvisi,
    }


@app.get("/alimenti/cerca", dependencies=[Depends(verifica_chiave)])
@limiter.limit("30/minute")
async def cerca_alimento(
    request: Request,
    q: str = Query(..., min_length=2, max_length=100, description="nome dell'alimento, in italiano o inglese"),
    n: int = Query(10, ge=1, le=30, description="quanti risultati"),
):
    risultati = await run_in_threadpool(cerca_simili, [q], n)
    return {"q": q, "risultati": risultati[0], "fonti_dati": FONTI_DATI}
