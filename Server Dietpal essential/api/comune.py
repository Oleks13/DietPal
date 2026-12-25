"""Impostazioni (lette da .env) e pezzi condivisi dell'API DietPal."""

import ctypes
import os
import secrets
import sys
from pathlib import Path

import httpx
from dotenv import load_dotenv
from fastapi import Depends, HTTPException, Request
from fastapi.responses import JSONResponse
from fastapi.security import APIKeyHeader
from slowapi import Limiter
from slowapi.util import get_remote_address

RADICE = Path(__file__).resolve().parent.parent
load_dotenv(RADICE / ".env")
os.environ.setdefault("HF_HUB_DISABLE_TELEMETRY", "1")
os.environ.setdefault("HF_HUB_DISABLE_SYMLINKS_WARNING", "1")
os.environ.setdefault("HF_HUB_OFFLINE", "1")  # il modello di ricerca è già in modelli\: non cercarlo su Internet

API_KEY = os.environ["API_KEY"]
DATABASE_URL = os.environ["DATABASE_URL"]
OLLAMA_URL = os.getenv("OLLAMA_URL", "http://127.0.0.1:11434")

# --- riconoscimento delle foto
# modello: qwen3.5:9b dal 16/12/2026 (prima qwen3-vl:8b-instruct), sia per le foto sia per la chat; serve "think": false
OLLAMA_MODEL = os.getenv("OLLAMA_MODEL", "qwen3.5:9b")
OLLAMA_NUM_CTX = int(os.getenv("OLLAMA_NUM_CTX", "3072"))
OLLAMA_KEEP_ALIVE = os.getenv("OLLAMA_KEEP_ALIVE", "5m")  # dopo l'ultima foto il modello esce dalla GPU
PRECARICA_MODELLO = os.getenv("PRECARICA_MODELLO", "0") == "1"
OPZIONI_MODELLO = {"num_ctx": OLLAMA_NUM_CTX, "temperature": 0, "num_predict": 512}

# --- chat dei consigli alimentari
CHAT_MODEL = os.getenv("CHAT_MODEL") or "qwen3.5:9b"
CHAT_NUM_CTX_MIN = int(os.getenv("CHAT_NUM_CTX_MIN", "6144"))
CHAT_NUM_CTX_MAX = int(os.getenv("CHAT_NUM_CTX_MAX", "12288"))  # qwen3-vl: a 16384 genera solo 10 token/s
CHAT_SCADENZA_MIN = int(os.getenv("CHAT_SCADENZA_MIN", "20"))  # chat chiusa d'ufficio dopo N minuti senza messaggi
CHAT_MAX_SESSIONI = int(os.getenv("CHAT_MAX_SESSIONI", "10"))

# --- ricerca nella banca dati
EMBEDDING_MODEL = os.getenv("EMBEDDING_MODEL", "intfloat/multilingual-e5-small")
NUTRIENTI = ["kcal", "proteine", "carboidrati", "grassi", "fibre", "zuccheri", "sodio_mg"]
FONTI_DATI = "USDA FoodData Central; CREA Centro di ricerca Alimenti e Nutrizione"

# --- PC sveglio mentre l'API è accesa e collegata alla corrente
TIENI_SVEGLIO = os.getenv("TIENI_SVEGLIO", "1") == "1"

stato_app: dict = {"embedding": None, "pool": None}


class JSONUtf8(JSONResponse):
    """JSON con charset esplicito: alcuni client (es. PowerShell 5) altrimenti sbagliano le lettere accentate."""

    media_type = "application/json; charset=utf-8"


def chiave_limite(request: Request) -> str:
    # Il limite di richieste vale per chiave; senza chiave per indirizzo IP (dietro ngrok uvicorn usa
    # X-Forwarded-For, quindi è l'IP vero del telefono e non 127.0.0.1).
    return request.headers.get("X-API-Key") or get_remote_address(request)


limiter = Limiter(key_func=chiave_limite)
api_key_header = APIKeyHeader(name="X-API-Key", auto_error=False)


def chiave_valida(chiave: str | None) -> bool:
    if not chiave:
        return False
    # confronto a tempo costante; encode() evita errori con caratteri non ASCII
    return secrets.compare_digest(chiave.encode("utf-8", "replace"), API_KEY.encode("utf-8"))


def verifica_chiave(chiave: str | None = Depends(api_key_header)) -> None:
    if not chiave_valida(chiave):
        raise HTTPException(status_code=401, detail="Chiave API mancante o errata")


async def scarica_modello(modello: str) -> None:
    """Toglie subito il modello dalla memoria (GPU e RAM): keep_alive = 0."""
    try:
        async with httpx.AsyncClient(timeout=30) as client:
            await client.post(f"{OLLAMA_URL}/api/generate", json={"model": modello, "keep_alive": 0})
    except httpx.HTTPError:
        pass


# ---------------------------------------------------------------- sospensione di Windows

class _StatoAlimentazione(ctypes.Structure):
    _fields_ = [("ACLineStatus", ctypes.c_ubyte), ("BatteryFlag", ctypes.c_ubyte),
                ("BatteryLifePercent", ctypes.c_ubyte), ("SystemStatusFlag", ctypes.c_ubyte),
                ("BatteryLifeTime", ctypes.c_ulong), ("BatteryFullLifeTime", ctypes.c_ulong)]


_ES_CONTINUOUS = 0x80000000
_ES_SYSTEM_REQUIRED = 0x00000001


def collegato_alla_corrente() -> bool | None:
    if sys.platform != "win32":
        return None
    s = _StatoAlimentazione()
    if not ctypes.windll.kernel32.GetSystemPowerStatus(ctypes.byref(s)):
        return None
    return {0: False, 1: True}.get(s.ACLineStatus)


def aggiorna_sveglia(attiva: bool) -> bool:
    """Chiede a Windows di non andare in sospensione (lo schermo può spegnersi comunque).
    Va chiamata sempre dallo stesso thread: vale finché quel thread è vivo o finché non la si toglie.
    Restituisce True se il PC viene tenuto sveglio."""
    if sys.platform != "win32":
        return False
    sveglio = attiva and collegato_alla_corrente() is not False  # a batteria: comportamento normale
    stato = _ES_CONTINUOUS | (_ES_SYSTEM_REQUIRED if sveglio else 0)
    ctypes.windll.kernel32.SetThreadExecutionState(ctypes.c_uint(stato))
    return sveglio
