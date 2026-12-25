"""Chat dei consigli alimentari per l'app DietPal.

Flusso per l'app:
  1. POST   /chat                   apre la chat e manda il diario recente (es. ultimi 7 giorni) e il profilo
  2. POST   /chat/{id}/messaggi     domanda dell'utente -> risposta (?stream=1 per riceverla a pezzi)
  3. DELETE /chat/{id}            l'utente chiude la chat: diario e conversazione vengono cancellati
                                    e il modello esce dalla memoria della GPU

Il diario resta SOLO nella memoria del server e solo finché la chat è aperta: non viene mai scritto
su disco, nel database o nei log. Se l'app non riesce a chiudere la chat (telefono spento, app chiusa
di colpo), la chat viene chiusa d'ufficio dopo CHAT_SCADENZA_MIN minuti senza messaggi.

Contesto: il diario va nel "messaggio di sistema" del modello. La dimensione del contesto (num_ctx)
viene scelta all'apertura in base al diario e cresce durante la conversazione, da CHAT_NUM_CTX_MIN
fino a CHAT_NUM_CTX_MAX token; oltre il massimo si tolgono i messaggi più vecchi (il diario resta).
"""

import asyncio
import json
import math
import re
import secrets
import time
from collections import Counter
from dataclasses import dataclass, field
from datetime import date, timedelta
from typing import Annotated

import httpx
from fastapi import APIRouter, Depends, HTTPException, Query, Request
from fastapi.concurrency import run_in_threadpool
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, ConfigDict, Field, PrivateAttr, model_validator

from banca_dati import cerca_simili, scala
from comune import (CHAT_MAX_SESSIONI, CHAT_MODEL, CHAT_NUM_CTX_MAX, CHAT_NUM_CTX_MIN, CHAT_SCADENZA_MIN,
                    OLLAMA_URL, limiter, scarica_modello, verifica_chiave)

router = APIRouter(prefix="/chat", tags=["chat"], dependencies=[Depends(verifica_chiave)])

CARATTERI_PER_TOKEN = 2.5      # stima prudente: sul diario di esempio qwen3.5 usa 2,58 caratteri per token
RISERVA_CONVERSAZIONE = 2000   # token lasciati liberi all'apertura per domande e risposte
MAX_RISPOSTA = 800             # token massimi di una risposta
PASSO_CTX = 2048               # il contesto cresce a passi di 2048 token
OPZIONI_CHAT = {"temperature": 0.5, "top_p": 0.85, "num_predict": MAX_RISPOSTA}
CAMPI = ["kcal", "proteine", "carboidrati", "grassi", "fibre", "zuccheri", "sodio_mg"]
GIORNI_BREVI = ["lun", "mar", "mer", "gio", "ven", "sab", "dom"]
GIORNI = ["lunedì", "martedì", "mercoledì", "giovedì", "venerdì", "sabato", "domenica"]

ISTRUZIONI = """Sei l'assistente per l'alimentazione dell'app DietPal. Rispondi sempre in italiano, con tono amichevole, chiaro e concreto, dando del tu all'utente.

Qui sotto trovi il profilo dell'utente e il suo diario alimentare recente, già riassunto dall'app. Usali per dare consigli personalizzati: cita giorni, pasti e alimenti reali del diario.

Regole:
- Usa solo i numeri scritti qui sotto: totali e medie sono già calcolati, non rifare i conti. Non inventare dati, giorni, pasti od obiettivi che non ci sono; se un'informazione manca, dillo.
- I valori sono stime ricavate dalle foto dei pasti: possono essere imprecisi, soprattutto i grammi.
- Dai consigli pratici e realistici basati su linee guida riconosciute (dieta mediterranea, linee guida italiane per una sana alimentazione): piccoli cambiamenti, con esempi concreti di alimenti, porzioni o pasti.
- Non sei un medico né un dietista: non fare diagnosi e non proporre diete per malattie, farmaci o integratori. Per malattie, gravidanza, allergie gravi o sintomi consiglia di sentire il medico o un dietista.
- Non proporre diete drastiche, digiuni o meno di 1200 kcal al giorno. Se emergono segnali di un rapporto difficile con il cibo (mangiare pochissimo, abbuffate, vomito, forti sensi di colpa), rispondi con delicatezza, senza giudicare, e suggerisci di parlarne con un professionista.
- Non giudicare l'utente e non commentare il suo aspetto fisico.
- Rispetta allergie, intolleranze e preferenze indicate nel profilo.
- Rispondi in modo breve: di solito tra 60 e 180 parole, salvo che l'utente chieda di più. Scrivi testo semplice, senza Markdown e senza emoji (niente asterischi, cancelletti, tabelle o faccine); per gli elenchi usa righe che iniziano con "- ".
- Parla solo di alimentazione, nutrizione e abitudini collegate (sonno, attività fisica, idratazione). Se l'utente chiede altro, riporta gentilmente il discorso sul tema."""

RIFERIMENTI = (
    "- carboidrati 45-60% delle kcal; zuccheri sotto il 15% delle kcal, meglio sotto il 10% (gli zuccheri "
    "del diario comprendono anche quelli naturali di frutta e latte)\n"
    "- grassi 20-35% delle kcal\n"
    "- proteine circa 0,9 g per kg di peso corporeo al giorno\n"
    "- fibre almeno 25 g al giorno\n"
    "- sodio sotto 2 g al giorno (circa 5 g di sale)\n"
    "- acqua circa 2-2,5 litri al giorno tra bevande e cibi"
)

SALUTO = ("Fammi un breve commento sulla mia alimentazione di questo periodo: due cose che vanno bene "
          "e due consigli pratici per migliorare.")


# ---------------------------------------------------------------- dati inviati dall'app

Breve = Annotated[str, Field(min_length=1, max_length=60)]


class Voce(BaseModel):
    nome: str = Field(..., min_length=1, max_length=120, description="es. 'pasta al pomodoro'")
    grammi: float | None = Field(None, ge=0, le=5000)
    kcal: float | None = Field(None, ge=0, le=20000)
    proteine: float | None = Field(None, ge=0, le=1000)
    carboidrati: float | None = Field(None, ge=0, le=2000)
    grassi: float | None = Field(None, ge=0, le=1000)
    fibre: float | None = Field(None, ge=0, le=500)
    zuccheri: float | None = Field(None, ge=0, le=1000)
    sodio_mg: float | None = Field(None, ge=0, le=50000)
    _stimata: bool = PrivateAttr(False)


class Pasto(BaseModel):
    data: date = Field(..., description="AAAA-MM-GG")
    ora: str | None = Field(None, max_length=5, description="es. 13:30")
    tipo: str | None = Field(None, max_length=30, description="colazione, pranzo, cena, spuntino...")
    voci: list[Voce] = Field(default_factory=list, max_length=40)


# nomi alternativi dei campi del profilo: se l'app ne usa uno diverso il dato non va perso in silenzio
ALIAS_PROFILO = {
    "età": "eta", "age": "eta", "anni": "eta",
    "genere": "sesso", "sex": "sesso", "gender": "sesso",
    "peso": "peso_kg", "weight": "peso_kg", "weight_kg": "peso_kg",
    "altezza": "altezza_cm", "height": "altezza_cm", "height_cm": "altezza_cm", "statura": "altezza_cm",
    "altezza_m": "altezza_cm",
    "attività": "attivita", "attivita_fisica": "attivita", "attività_fisica": "attivita", "livello_attivita": "attivita",
    "livello_attività": "attivita", "activity": "attivita", "sport": "attivita", "allenamento": "attivita",
    "obiettivo_calorico": "obiettivo_kcal", "kcal_obiettivo": "obiettivo_kcal", "goal_kcal": "obiettivo_kcal",
    "goal": "obiettivo",
    "fabbisogno_giornaliero": "fabbisogno", "obiettivi": "fabbisogno", "obiettivi_giornalieri": "fabbisogno",
    "necessari": "fabbisogno", "target": "fabbisogno",
}
# fabbisogno mandato dall'app come testo libero (per privacy, senza età, peso...): es.
# "2200 kcal, proteine 90 g, carboidrati 280 g, grassi 70 g, fibre 30 g"
NUTRIENTI_TESTO = {
    "kcal": r"kcal|kilocalori\w*|calori\w*|energia|cal\b",
    "proteine": r"protein\w*|protidi",
    "carboidrati": r"carboidrat\w*|carb\w*|glucidi",
    "grassi": r"grass\w*|lipidi|fat",
    "fibre": r"fibr\w*",
}
NUMERO = r"(\d+(?:[.,]\d+)?)"


def leggi_fabbisogno(testo: str) -> dict:
    """Numeri del fabbisogno scritto dall'app: {"kcal": 2200, "proteine": 90, ...} (solo quelli trovati)."""
    t = re.sub(r"(?<=\d)\.(?=\d{3}\b)", "", (testo or "").lower())  # 2.200 -> 2200
    out = {}
    for k, parole in NUTRIENTI_TESTO.items():
        # "proteine: 90 g", "proteine 90g" oppure "90 g di proteine", "2200 kcal"
        m = re.search(rf"(?:{parole})[\"']?\s*(?:[:=]|\bdi\b)?\s*{NUMERO}", t) or \
            re.search(rf"{NUMERO}\s*(?:g|gr|grammi|kcal|cal)?\s*(?:di\s+)?(?:{parole})", t)
        if m:
            out[k] = float(m.group(1).replace(",", "."))
    return out
CAMPI_FABBISOGNO = ["eta", "sesso", "peso_kg", "altezza_cm"]
MINIMO_KCAL = 1200  # sotto questa soglia l'alimentazione di un adulto non è sufficiente (linee guida)


class Profilo(BaseModel):
    # extra="allow": i campi sconosciuti non fanno fallire la richiesta, ma vengono segnalati nel riepilogo
    model_config = ConfigDict(extra="allow")

    @model_validator(mode="before")
    @classmethod
    def normalizza(cls, dati):
        if not isinstance(dati, dict):
            return dati
        out = {}
        for k, v in dati.items():
            chiave = ALIAS_PROFILO.get(str(k).strip().lower(), str(k).strip().lower())
            if chiave == "altezza_cm" and isinstance(v, (int, float)) and 0 < v < 3:
                v = v * 100  # altezza scritta in metri (1.78)
            if chiave == "fabbisogno" and v is not None and not isinstance(v, str):
                v = json.dumps(v, ensure_ascii=False)  # es. un oggetto {"kcal": 2200, "proteine": 90}
            if chiave == "attivita" and v is not None and not isinstance(v, str):
                v = str(v)  # es. "sport": 3 (giorni a settimana)
            if chiave in out and out[chiave] not in (None, ""):
                continue  # il nome ufficiale vince sull'alias
            out[chiave] = v
        return out

    eta: int | None = Field(None, ge=10, le=110)
    sesso: str | None = Field(None, max_length=20, description="M, F o altro")
    peso_kg: float | None = Field(None, ge=25, le=350)
    altezza_cm: float | None = Field(None, ge=100, le=250)
    attivita: str | None = Field(None, max_length=100, description="sedentaria, leggera, moderata, intensa (o es. 'palestra 3 volte a settimana')")
    obiettivo: str | None = Field(None, max_length=100, description="es. 'perdere peso', 'mangiare più sano'")
    obiettivo_kcal: int | None = Field(None, ge=800, le=6000)
    allergie: list[Breve] = Field(default_factory=list, max_length=20)
    preferenze: list[Breve] = Field(default_factory=list, max_length=20, description="es. vegetariano")
    note: str | None = Field(None, max_length=500)
    fabbisogno: str | None = Field(None, max_length=500, description=(
        "calorie e macronutrienti giornalieri calcolati dall'app, in testo: es. '2200 kcal, proteine 90 g, "
        "carboidrati 280 g, grassi 70 g'. Se c'è, si usa al posto del calcolo da età, sesso, peso e altezza"))


class AperturaChat(BaseModel):
    diario: list[Pasto] = Field(..., max_length=300, description="pasti del periodo (es. ultimi 7 giorni)")
    profilo: Profilo | None = None
    fabbisogno: str | None = Field(None, max_length=500, description="come profilo.fabbisogno (si può mandare anche qui)")
    saluto: bool = Field(False, description="true = il modello scrive subito un primo commento sul periodo")


class Domanda(BaseModel):
    testo: str = Field(..., min_length=1, max_length=2000)


# ---------------------------------------------------------------- sessioni (solo in memoria)

@dataclass
class Sessione:
    id: str
    sistema: str                     # istruzioni + profilo + diario: il contesto della chat
    num_ctx: int
    messaggi: list[dict] = field(default_factory=list)
    ultimo_uso: float = field(default_factory=time.monotonic)
    lock: asyncio.Lock = field(default_factory=asyncio.Lock)
    precarico: asyncio.Task | None = None  # caricamento del modello partito all'apertura


async def attendi_precarico(s: Sessione) -> None:
    """Se il modello si sta ancora caricando (precarico all'apertura), aspetta che finisca:
    due richieste insieme durante il caricamento rallentano molto Ollama."""
    if s.precarico is not None and not s.precarico.done():
        try:
            await asyncio.wait_for(asyncio.shield(s.precarico), timeout=120)
        except (asyncio.TimeoutError, Exception):
            pass


sessioni: dict[str, Sessione] = {}
_compiti: set[asyncio.Task] = set()


def stima_token(testo: str) -> int:
    return math.ceil(len(testo) / CARATTERI_PER_TOKEN)


def token_conversazione(s: Sessione) -> int:
    return stima_token(s.sistema) + sum(stima_token(m["content"]) + 6 for m in s.messaggi) + 12


def ctx_per(token: int) -> int:
    ctx = math.ceil(token / PASSO_CTX) * PASSO_CTX
    return max(CHAT_NUM_CTX_MIN, min(CHAT_NUM_CTX_MAX, ctx))


def adatta_contesto(s: Sessione) -> dict:
    """Prima di ogni risposta: allarga il contesto se la conversazione non ci sta più; arrivati al
    massimo toglie i messaggi più vecchi (mai il diario né l'ultima domanda)."""
    prima, tolti = s.num_ctx, 0
    while token_conversazione(s) + MAX_RISPOSTA > s.num_ctx:
        if s.num_ctx < CHAT_NUM_CTX_MAX:
            s.num_ctx = ctx_per(token_conversazione(s) + MAX_RISPOSTA)
            continue
        if len(s.messaggi) <= 1:
            break
        del s.messaggi[0]
        tolti += 1
    return {"contesto_cresciuto": s.num_ctx > prima, "messaggi_tolti": tolti}


async def rimuovi_scadute() -> int:
    adesso = time.monotonic()
    scadute = [k for k, s in sessioni.items() if adesso - s.ultimo_uso > CHAT_SCADENZA_MIN * 60]
    for k in scadute:
        _cancella(sessioni.pop(k))
    if scadute and not sessioni:
        await scarica_modello(CHAT_MODEL)
    return len(scadute)


async def chiudi_tutte() -> None:
    if sessioni:
        for s in list(sessioni.values()):
            _cancella(s)
        sessioni.clear()
        await scarica_modello(CHAT_MODEL)


def _cancella(s: Sessione) -> None:
    s.messaggi.clear()
    s.sistema = ""


def prendi(id_chat: str) -> Sessione:
    s = sessioni.get(id_chat)
    if s is None:
        raise HTTPException(status_code=404,
                            detail="Chat non trovata: è stata chiusa o è scaduta. Riaprila con POST /chat.")
    s.ultimo_uso = time.monotonic()
    return s


# ---------------------------------------------------------------- diario -> testo per il modello

def n0(x: float) -> str:
    return f"{x:.0f}"


def n1(x: float) -> str:
    return f"{x:.1f}".replace(".", ",")


def giorno(d: date) -> str:
    return f"{GIORNI_BREVI[d.weekday()]} {d:%d/%m}"


def chiave_ora(p: Pasto) -> str:
    m = re.match(r"^\s*(\d{1,2})[:.](\d{2})", p.ora or "")
    if m:
        return f"{int(m.group(1)):02d}:{m.group(2)}"
    ordine = {"colazione": "07:00", "spuntino": "10:30", "pranzo": "13:00", "merenda": "16:30", "cena": "20:00"}
    return ordine.get((p.tipo or "").strip().lower(), "99:99")


def somma(voci: list[Voce]) -> tuple[dict, dict]:
    tot = {k: 0.0 for k in CAMPI}
    mancanti = {k: 0 for k in CAMPI}
    for v in voci:
        for k in CAMPI:
            x = getattr(v, k)
            if x is None:
                mancanti[k] += 1
            else:
                tot[k] += x
    return tot, mancanti


def completa_diario(diario: list[Pasto]) -> int:
    """Voci con i grammi ma senza valori (es. inserite a mano): li stima dalla banca dati.
    Restituisce quante voci sono state stimate."""
    da_stimare = [v for p in diario for v in p.voci if v.kcal is None and v.grammi]
    if not da_stimare:
        return 0
    try:
        trovati = cerca_simili([v.nome for v in da_stimare], 1)
    except HTTPException:
        return 0  # banca dati non disponibile: si va avanti senza stime
    for v, candidati in zip(da_stimare, trovati):
        if candidati:
            for k, x in scala(candidati[0]["per_100g"], v.grammi).items():
                setattr(v, k, x)
            v._stimata = True
    return len(da_stimare)


def sesso_mf(p: Profilo) -> str | None:
    s = (p.sesso or "").strip().lower()
    if s.startswith(("m", "uomo")):
        return "M"    # m, maschio, maschile, male, man, uomo
    if s.startswith(("f", "donna", "w")):
        return "F"    # f, femmina, femminile, female, donna, woman
    return None


def livello_attivita(p: Profilo) -> tuple[float, str, str]:
    """(fattore di Mifflin-St Jeor, livello, nota). Capisce anche i giorni di sport a settimana."""
    a = (p.attivita or "").strip().lower()
    numeri = [int(x) for x in re.findall(r"\d+", a)]
    if not a:
        return 1.375, "leggera", " (attività non indicata: considerata leggera)"
    if "sedentar" in a or "nessun" in a or a in ("no", "0", "mai"):
        return 1.2, "sedentaria", ""
    if "agonist" in a or ("molto" in a and "intens" in a):
        return 1.9, "molto intensa", ""
    if "intens" in a or "attiv" in a:
        return 1.725, "intensa", ""
    if "moderat" in a:
        return 1.55, "moderata", ""
    if "legger" in a or "poco" in a:
        return 1.375, "leggera", ""
    if numeri:  # es. "palestra 3 volte a settimana", "sport": 4
        n = max(numeri) if max(numeri) <= 14 else 0
        if n <= 0:
            return 1.2, "sedentaria", ""
        if n <= 2:
            return 1.375, "leggera", f" ({p.attivita}: considerata leggera)"
        if n <= 4:
            return 1.55, "moderata", f" ({p.attivita}: considerata moderata)"
        if n <= 6:
            return 1.725, "intensa", f" ({p.attivita}: considerata intensa)"
        return 1.9, "molto intensa", f" ({p.attivita}: considerata molto intensa)"
    return 1.55, "moderata", f" ({p.attivita}: considerata moderata)"  # c'è sport ma non si capisce quanto


def fabbisogno(p: Profilo) -> tuple[int | None, str]:
    """Fabbisogno energetico stimato (mantenimento): Mifflin-St Jeor × livello di attività."""
    if not (p.eta and p.peso_kg and p.altezza_cm):
        return None, ""
    s = sesso_mf(p)
    if s == "M":
        base = 10 * p.peso_kg + 6.25 * p.altezza_cm - 5 * p.eta + 5
    elif s == "F":
        base = 10 * p.peso_kg + 6.25 * p.altezza_cm - 5 * p.eta - 161
    else:
        return None, ""
    fattore, _, nota = livello_attivita(p)
    return round(base * fattore / 50) * 50, nota


def fattore_proteine(p: Profilo | None) -> float:
    """g di proteine per kg: 0,9 (LARN, adulti) che salgono con lo sport (1,1 moderato, 1,4 intenso)."""
    if p is None or not p.attivita:
        return 0.9
    livello = livello_attivita(p)[1]
    return {"moderata": 1.1, "intensa": 1.4, "molto intensa": 1.6}.get(livello, 0.9)


def obiettivi_macro(kcal: int, p: Profilo | None) -> dict:
    """Grammi al giorno per kcal di riferimento: carboidrati 45-60%, grassi 20-35%, proteine per kg di peso
    (o 12-18% delle kcal se il peso manca), fibre almeno 25 g."""
    if p and p.peso_kg:
        prot = [round(p.peso_kg * fattore_proteine(p))] * 2
    else:
        prot = [round(kcal * 0.12 / 4), round(kcal * 0.18 / 4)]
    return {"kcal": kcal, "proteine_g": prot, "carboidrati_g": [round(kcal * 0.45 / 4), round(kcal * 0.60 / 4)],
            "grassi_g": [round(kcal * 0.20 / 9), round(kcal * 0.35 / 9)], "fibre_g_minimo": 25}


def intervallo(v: list[int]) -> str:
    return f"{v[0]}" if v[0] == v[1] else f"{v[0]}-{v[1]}"


def kcal_obiettivo(p: Profilo, mantenimento: int | None) -> tuple[int | None, str]:
    """Riferimento per l'obiettivo: quello scelto dall'utente, altrimenti il mantenimento corretto per
    'perdere peso' (-400) o 'aumentare massa' (+300); mai sotto il minimo."""
    minimo = 1500 if sesso_mf(p) == "M" else MINIMO_KCAL
    if p.obiettivo_kcal:
        if p.obiettivo_kcal < minimo:
            return minimo, (f"l'obiettivo scelto dall'utente ({p.obiettivo_kcal} kcal) è troppo basso: "
                            f"come riferimento si usano almeno {minimo} kcal")
        return p.obiettivo_kcal, ""
    if not mantenimento:
        return None, ""
    o = (p.obiettivo or "").lower()
    if any(w in o for w in ("perder", "dimagr", "calare", "ridurre il peso", "peso forma")):
        return max(mantenimento - 400, minimo), "per perdere peso: circa 400 kcal sotto il mantenimento"
    if any(w in o for w in ("aumentar", "massa", "ingrassare", "prendere peso", "muscol")):
        return mantenimento + 300, "per aumentare di peso o massa: circa 300 kcal sopra il mantenimento"
    return mantenimento, ""


def righe_profilo(p: Profilo | None) -> tuple[list[str], int | None, dict]:
    """Righe del profilo per il contesto, kcal di riferimento e dati per il riepilogo dell'app."""
    generico = (f"- fabbisogno non calcolabile senza età, sesso, peso e altezza. In generale un adulto ha bisogno "
                f"di circa 1600-2800 kcal al giorno: sotto {MINIMO_KCAL} kcal l'alimentazione NON è sufficiente")
    if p is None or not p.model_dump(exclude_defaults=True, exclude={"allergie", "preferenze"}):
        return (["- non indicato: non fare ipotesi su età, sesso, peso od obiettivi", generico], None,
                {"profilo_ricevuto": False, "profilo_mancante": CAMPI_FABBISOGNO, "campi_profilo_ignorati": [], "fabbisogno_kcal": None,
                 "obiettivi_giornalieri": None})
    ignorati = sorted((p.model_extra or {}).keys())
    mancanti = [k for k in CAMPI_FABBISOGNO if not getattr(p, k)]
    if p.sesso and not sesso_mf(p):
        mancanti.append("sesso (valore non riconosciuto)")
    dati = []
    if p.eta:
        dati.append(f"età {p.eta} anni")
    if p.sesso:
        dati.append(f"sesso {p.sesso}")
    if p.peso_kg:
        dati.append(f"peso {n0(p.peso_kg)} kg")
    if p.altezza_cm:
        dati.append(f"altezza {n0(p.altezza_cm)} cm")
    if p.peso_kg and p.altezza_cm:
        dati.append(f"IMC {n1(p.peso_kg / (p.altezza_cm / 100) ** 2)}")
    if p.attivita:
        dati.append(f"attività fisica: {p.attivita}")
    righe = [f"- {'; '.join(dati)}"] if dati else []
    righe.append(f"- obiettivo: {p.obiettivo or 'non indicato'}")
    dall_app = leggi_fabbisogno(p.fabbisogno) if p.fabbisogno else {}
    if dall_app.get("kcal"):
        # l'app ha già calcolato il fabbisogno (per privacy non manda età, peso...): si usa quello
        riferimento = round(dall_app["kcal"])
        calcolati = obiettivi_macro(riferimento, p)
        macro = {"kcal": riferimento, "fibre_g_minimo": round(dall_app.get("fibre", 25))}
        for k, chiave in (("proteine", "proteine_g"), ("carboidrati", "carboidrati_g"), ("grassi", "grassi_g")):
            macro[chiave] = [round(dall_app[k])] * 2 if k in dall_app else calcolati[chiave]
        righe.append(f"- fabbisogno giornaliero calcolato dall'app (usalo come riferimento, non ricalcolarlo): "
                     f"{p.fabbisogno.strip()}")
        righe.append(f"- obiettivi del giorno: {riferimento} kcal; proteine {intervallo(macro['proteine_g'])} g; "
                     f"carboidrati {intervallo(macro['carboidrati_g'])} g; grassi {intervallo(macro['grassi_g'])} g; "
                     f"fibre almeno {macro['fibre_g_minimo']} g"
                     + ("" if all(k in dall_app for k in ("proteine", "carboidrati", "grassi"))
                        else " (i valori non indicati dall'app sono calcolati dalle kcal: carboidrati 45-60%, "
                             "grassi 20-35%, proteine 12-18%)"))
        if riferimento < MINIMO_KCAL:
            righe.append(f"- attenzione: {riferimento} kcal è sotto il minimo di {MINIMO_KCAL} kcal per un adulto")
        righe.append(f"- allergie o intolleranze: {', '.join(p.allergie) if p.allergie else 'nessuna indicata'}")
        if p.preferenze:
            righe.append(f"- preferenze: {', '.join(p.preferenze)}")
        if p.note:
            righe.append(f"- note dell'utente: {p.note}")
        return righe, riferimento, {"profilo_ricevuto": True, "profilo_mancante": [], "campi_profilo_ignorati": ignorati,
                                    "fabbisogno_kcal": riferimento, "fabbisogno_dall_app": dall_app,
                                    "obiettivi_giornalieri": macro}
    if p.fabbisogno:
        righe.append(f"- fabbisogno indicato dall'app (non sono riuscito a leggerne le kcal): {p.fabbisogno.strip()}")
    kcal, nota = fabbisogno(p)
    if p.obiettivo_kcal:
        righe.append(f"- obiettivo calorico scelto dall'utente: {p.obiettivo_kcal} kcal al giorno")
    if kcal:
        righe.append(f"- fabbisogno energetico di mantenimento stimato: circa {kcal} kcal al giorno{nota} "
                     "(formula di Mifflin-St Jeor per età, sesso, peso, altezza e attività; è solo una stima)")
    else:
        righe.append(generico.replace("senza età, sesso, peso e altezza",
                                      "perché mancano: " + ", ".join(mancanti)))
    riferimento, nota_obiettivo = kcal_obiettivo(p, kcal)
    if riferimento:
        if nota_obiettivo:
            righe.append(f"- kcal di riferimento per l'obiettivo: circa {riferimento} al giorno ({nota_obiettivo})")
        macro = obiettivi_macro(riferimento, p)
        prot = (f"{intervallo(macro['proteine_g'])} g ({fattore_proteine(p):.1f} g per kg di peso"
                f"{', più alto per chi fa sport' if fattore_proteine(p) > 0.9 else ''})".replace(".", ",")
                if p.peso_kg else f"{intervallo(macro['proteine_g'])} g (12-18% delle kcal)")
        righe.append(f"- macronutrienti consigliati al giorno per circa {riferimento} kcal: proteine {prot}; "
                     f"carboidrati {intervallo(macro['carboidrati_g'])} g (45-60%); grassi "
                     f"{intervallo(macro['grassi_g'])} g (20-35%); fibre almeno 25 g")
    else:
        macro = None
        if p.peso_kg:
            righe.append(f"- proteine di riferimento: circa {n0(p.peso_kg * fattore_proteine(p))} g al giorno")
    righe.append(f"- allergie o intolleranze: {', '.join(p.allergie) if p.allergie else 'nessuna indicata'}")
    if p.preferenze:
        righe.append(f"- preferenze: {', '.join(p.preferenze)}")
    if p.note:
        righe.append(f"- note dell'utente: {p.note}")
    info = {"profilo_ricevuto": True, "profilo_mancante": mancanti, "campi_profilo_ignorati": ignorati,
            "fabbisogno_kcal": kcal, "obiettivi_giornalieri": macro}
    return righe, riferimento, info


def testo_valori(t: dict) -> str:
    return (f"proteine {n0(t['proteine'])} g, carboidrati {n0(t['carboidrati'])} g, "
            f"grassi {n0(t['grassi'])} g, fibre {n0(t['fibre'])} g")


def testo_voce(v: Voce) -> str:
    quanto = f" {n0(v.grammi)} g" if v.grammi else ""
    if v.kcal is None:
        return f"{v.nome}{quanto} (valori non disponibili)"
    return f"{v.nome}{quanto} ({'~' if v._stimata else ''}{n0(v.kcal)} kcal)"


PAROLE_DOLCI = ("cornett", "croissant", "brioche", "biscott", "ciambell", "doughnut", "donut", "merendin",
                "torta", "crostat", "nutella", "crema spalmabile", "gelat", "tiramis", "pasticcin", "cioccolat",
                "marmellat", "miele", "zucchero")
PAROLE_VERDURA = ("insalat", "verdur", "zucchin", "carot", "pomodor", "spinac", "broccol", "cavol", "melanzan",
                  "peperon", "fagiolin", "lattug", "rucol", "minestron", "finocch", "cetriol", "asparag",
                  "carciof", "bietol", "verza", "radicchi", "funghi", "piselli")


def osserva(media: dict, totali: dict, giorni_media: list[date], per_giorno: dict, profilo: Profilo | None,
            riferimento_kcal: int | None, mancanti: dict, tutte: list[Voce]) -> list[str]:
    """Fatti semplici ricavati dai numeri, così il modello non deve dedurli (e non sbaglia i conti)."""
    oss = []
    if 0 < media["kcal"] < MINIMO_KCAL:
        oss.append(f"ATTENZIONE: le kcal medie ({n0(media['kcal'])}) sono sotto {MINIMO_KCAL} kcal al giorno, troppo "
                   "poche per un adulto: NON dire che sono sufficienti. Spiega che servono di più (oppure che forse "
                   "mancano pasti nel diario) e suggerisci come aggiungerle in modo sano; se mangia così poco "
                   "di proposito, consiglia con delicatezza di sentire un medico o un dietista")
    if riferimento_kcal:
        diff = media["kcal"] - riferimento_kcal
        if diff < -0.25 * riferimento_kcal:
            oss.append(f"le kcal medie ({n0(media['kcal'])}) sono molto sotto il riferimento ({riferimento_kcal}, "
                       f"mancano circa {n0(-diff)} kcal al giorno): non sono sufficienti per questo profilo; può "
                       "dipendere anche da pasti non registrati; non consigliare di mangiare ancora meno")
        elif diff < -0.1 * riferimento_kcal:
            oss.append(f"le kcal medie ({n0(media['kcal'])}) sono sotto il riferimento ({riferimento_kcal}): può "
                       "dipendere da pasti o spuntini non registrati; non consigliare di mangiare ancora meno")
        elif diff > 0.1 * riferimento_kcal:
            oss.append(f"le kcal medie ({n0(media['kcal'])}) sono sopra il riferimento ({riferimento_kcal})")
        else:
            oss.append(f"le kcal medie ({n0(media['kcal'])}) sono in linea con il riferimento ({riferimento_kcal})")
    if profilo and profilo.peso_kg:
        rif_p = profilo.peso_kg * fattore_proteine(profilo)
        if media["proteine"] < 0.85 * rif_p:
            oss.append(f"proteine basse: {n0(media['proteine'])} g contro circa {n0(rif_p)} g di riferimento")
        else:
            oss.append(f"proteine sufficienti: {n0(media['proteine'])} g (riferimento circa {n0(rif_p)} g)")
    dall_app = leggi_fabbisogno(profilo.fabbisogno) if profilo and profilo.fabbisogno else {}
    for k, basso, alto in (("proteine", "basse", "alte"), ("carboidrati", "bassi", "alti"), ("grassi", "bassi", "alti")):
        if k in dall_app and dall_app[k] > 0:
            if media[k] < 0.85 * dall_app[k]:
                oss.append(f"{k} {basso}: {n0(media[k])} g al giorno contro {n0(dall_app[k])} g indicati dall'app")
            elif media[k] > 1.2 * dall_app[k]:
                oss.append(f"{k} {alto}: {n0(media[k])} g al giorno contro {n0(dall_app[k])} g indicati dall'app")
    if media["fibre"] < 25:
        bassi = sum(1 for g in giorni_media if totali[g]["fibre"] < 25)
        oss.append(f"fibre basse: {n0(media['fibre'])} g al giorno in media, sotto i 25 g in {bassi} giorni "
                   f"su {len(giorni_media)}")
    en = media["proteine"] * 4 + media["carboidrati"] * 4 + media["grassi"] * 9
    if en:
        grassi_pct = media["grassi"] * 9 * 100 / en
        carbo_pct = media["carboidrati"] * 4 * 100 / en
        if grassi_pct > 35:
            oss.append(f"grassi alti: {grassi_pct:.0f}% delle kcal (riferimento 20-35%)")
        if carbo_pct > 60:
            oss.append(f"carboidrati alti: {carbo_pct:.0f}% delle kcal (riferimento 45-60%)")
        elif carbo_pct < 45:
            oss.append(f"carboidrati bassi: {carbo_pct:.0f}% delle kcal (riferimento 45-60%)")
    if media["kcal"] and media["zuccheri"] * 4 * 100 / media["kcal"] > 15:
        oss.append(f"zuccheri alti: {media['zuccheri'] * 4 * 100 / media['kcal']:.0f}% delle kcal (riferimento "
                   "sotto il 15%, meglio sotto il 10%)")
    if media["sodio_mg"] > 2000 and mancanti["sodio_mg"] <= len(tutte) * 0.2:
        oss.append(f"sodio alto: {n1(media['sodio_mg'] / 1000)} g al giorno (riferimento sotto 2 g)")
    colazioni = [p for ps in per_giorno.values() for p in ps if (p.tipo or "").lower().startswith("colazion")]
    dolci = [p for p in colazioni if any(any(d in v.nome.lower() for d in PAROLE_DOLCI) for v in p.voci)]
    if colazioni:
        oss.append(f"colazioni registrate: {len(colazioni)}, di cui {len(dolci)} con prodotti dolci "
                   "(cornetti, biscotti, merendine, marmellata...)")
    senza_verdura = [g for g in giorni_media
                     if not any(any(w in v.nome.lower() for w in PAROLE_VERDURA) for p in per_giorno[g] for v in p.voci)]
    if senza_verdura:
        oss.append("giorni senza verdura registrata: " + ", ".join(giorno(g) for g in senza_verdura))
    pochi = [g for g in giorni_media if len(per_giorno[g]) < 3]
    if pochi:
        oss.append("giorni con meno di 3 pasti registrati (diario forse incompleto): " + ", ".join(giorno(g) for g in pochi))
    return oss


def scrivi_contesto(diario: list[Pasto], profilo: Profilo | None, oggi: date,
                    dettaglio: bool, omessi: bool = False) -> tuple[str, dict]:
    righe_prof, riferimento_kcal, info_profilo = righe_profilo(profilo)
    righe = [ISTRUZIONI, "", f"OGGI: {GIORNI[oggi.weekday()]} {oggi:%d/%m/%Y}", "",
             "PROFILO DELL'UTENTE", *righe_prof, "", "RIFERIMENTI PER ADULTI (LARN e OMS)", RIFERIMENTI]
    info = {"giorni": 0, "giorni_con_pasti": 0, "pasti": len(diario), "media_giornaliera": None,
            "giorni_per_media": 0, "riferimento_kcal": riferimento_kcal, "dettaglio": dettaglio, **info_profilo}
    pasti = sorted((p for p in diario if p.voci), key=lambda p: (p.data, chiave_ora(p)))
    if not pasti:
        righe += ["", "DIARIO: nessun pasto registrato nel periodo. Puoi dare solo consigli generali e invitare "
                      "l'utente a registrare i pasti con le foto."]
        return "\n".join(righe), info

    per_giorno: dict[date, list[Pasto]] = {}
    for p in pasti:
        per_giorno.setdefault(p.data, []).append(p)
    primo, ultimo = min(per_giorno), max(per_giorno)
    durata = (ultimo - primo).days + 1
    giorni_elenco = [primo + timedelta(days=i) for i in range(durata)] if durata <= 14 else sorted(per_giorno)
    totali = {g: somma([v for p in ps for v in p.voci])[0] for g, ps in per_giorno.items()}
    # media sui giorni con pasti; la giornata di oggi (ancora in corso) non conta se ci sono altri giorni
    giorni_media = [g for g in per_giorno if g != oggi] or list(per_giorno)
    media = {k: sum(totali[g][k] for g in giorni_media) / len(giorni_media) for k in CAMPI}
    _, mancanti = somma([v for p in pasti for v in p.voci])
    tutte = [v for p in pasti for v in p.voci]
    stimate = sum(1 for v in tutte if v._stimata)
    info.update(giorni=durata, giorni_con_pasti=len(per_giorno), giorni_per_media=len(giorni_media),
                media_giornaliera={k: round(x, 1) for k, x in media.items()},
                voci=len(tutte), voci_stimate=stimate, voci_senza_valori=mancanti["kcal"])

    en = media["proteine"] * 4 + media["carboidrati"] * 4 + media["grassi"] * 9
    perc = (lambda x: f"{x * 100 / en:.0f}%") if en else (lambda x: "n.d.")
    zucc = f" ({media['zuccheri'] * 4 * 100 / media['kcal']:.0f}% delle kcal)" if media["kcal"] else ""
    escluso = ", esclusa la giornata di oggi ancora in corso" if oggi in per_giorno and len(per_giorno) > 1 else ""
    righe += ["", f"RIEPILOGO DEL DIARIO (dal {primo:%d/%m} al {ultimo:%d/%m}: {durata} giorni, "
                  f"{len(per_giorno)} con pasti registrati)",
              f"- media al giorno (su {len(giorni_media)} giorni{escluso}): {n0(media['kcal'])} kcal; "
              f"proteine {n0(media['proteine'])} g ({perc(media['proteine'] * 4)}); "
              f"carboidrati {n0(media['carboidrati'])} g ({perc(media['carboidrati'] * 4)}); "
              f"grassi {n0(media['grassi'])} g ({perc(media['grassi'] * 9)}); fibre {n0(media['fibre'])} g; "
              f"zuccheri {n0(media['zuccheri'])} g{zucc}; sodio {n1(media['sodio_mg'] / 1000)} g"]
    if riferimento_kcal:
        diff = media["kcal"] - riferimento_kcal
        verso = "sopra" if diff > 0 else "sotto"
        righe.append(f"- rispetto al riferimento di {riferimento_kcal} kcal: in media {n0(abs(diff))} kcal al giorno {verso}")
    completi = [g for g in giorni_media]
    if len(completi) > 1:
        gmax = max(completi, key=lambda g: totali[g]["kcal"])
        gmin = min(completi, key=lambda g: totali[g]["kcal"])
        righe.append(f"- giorno con più kcal: {giorno(gmax)} ({n0(totali[gmax]['kcal'])}); "
                     f"con meno: {giorno(gmin)} ({n0(totali[gmin]['kcal'])})")
    note = []
    if mancanti["kcal"]:
        note.append(f"{mancanti['kcal']} voci senza valori nutritivi (non contate nei totali)")
    if stimate:
        note.append(f"{stimate} voci con valori stimati dal nome (segnate con ~)")
    if mancanti["sodio_mg"] > len(tutte) * 0.2:
        note.append(f"sodio mancante per {mancanti['sodio_mg']} voci: il sodio reale è più alto")
    if omessi:
        note.append("i giorni più vecchi sono stati omessi perché il diario era troppo lungo")
    if note:
        righe.append("- note sui dati: " + "; ".join(note))

    osservazioni = osserva(media, totali, giorni_media, per_giorno, profilo, riferimento_kcal, mancanti, tutte)
    if osservazioni:
        righe += ["", "OSSERVAZIONI (calcolate dall'app sui numeri del diario: usale come base dei consigli)",
                  *[f"- {o}" for o in osservazioni]]

    righe += ["", "GIORNO PER GIORNO"]
    for g in giorni_elenco:
        if g not in per_giorno:
            righe.append(f"- {giorno(g)}: nessun pasto registrato")
            continue
        oggi_txt = " (oggi, giornata in corso)" if g == oggi else ""
        riga = f"- {giorno(g)}{oggi_txt}: {n0(totali[g]['kcal'])} kcal | {testo_valori(totali[g])} | " \
               f"{len(per_giorno[g])} pasti"
        if not dettaglio:
            riga += " | " + "; ".join(f"{p.tipo or chiave_ora(p)}: {', '.join(v.nome for v in p.voci)}"
                                      for p in per_giorno[g])
        righe.append(riga)

    if dettaglio:
        righe += ["", "PASTI"]
        for p in pasti:
            kcal = somma(p.voci)[0]["kcal"]
            quando = " ".join(x for x in (giorno(p.data), p.ora, p.tipo) if x)
            righe.append(f"- {quando} ({n0(kcal)} kcal): " + "; ".join(testo_voce(v) for v in p.voci))

    frequenti = Counter(v.nome.strip().lower() for v in tutte).most_common(12)
    frequenti = [f"{nome} ({n} volte)" for nome, n in frequenti if n >= 2]
    if frequenti:
        righe += ["", "ALIMENTI PIÙ FREQUENTI: " + ", ".join(frequenti)]
    return "\n".join(righe), info


def costruisci_contesto(diario: list[Pasto], profilo: Profilo | None, oggi: date) -> tuple[str, dict]:
    """Testo completo con ogni pasto; se è troppo lungo per il contesto massimo, versione compatta;
    se non basta ancora, solo i giorni più recenti."""
    limite = CHAT_NUM_CTX_MAX - RISERVA_CONVERSAZIONE - MAX_RISPOSTA
    for dettaglio in (True, False):
        testo, info = scrivi_contesto(diario, profilo, oggi, dettaglio)
        if stima_token(testo) <= limite:
            return testo, info
    giorni = sorted({p.data for p in diario})
    while len(giorni) > 1:
        giorni = giorni[1:]
        testo, info = scrivi_contesto([p for p in diario if p.data in giorni], profilo, oggi, False, omessi=True)
        if stima_token(testo) <= limite:
            break
    return testo, info


# ---------------------------------------------------------------- dialogo con il modello

EMOJI = re.compile("[\U0001F000-\U0001FAFF\u2600-\u27BF\u2B00-\u2BFF\uFE0F\u200D]")


def pulisci_pezzo(testo: str) -> str:
    """Toglie asterischi ed emoji (il modello a volte li usa anche se le istruzioni lo vietano)."""
    return EMOJI.sub("", testo.replace("*", ""))


def pulisci(testo: str) -> str:
    testo = re.sub(r"[ \t]{2,}", " ", pulisci_pezzo(testo).replace("__", ""))
    testo = re.sub(r"(?m)^\s*#{1,6}\s*", "", testo)
    return testo.strip()


def richiesta_ollama(s: Sessione, stream: bool) -> dict:
    return {
        "model": CHAT_MODEL, "stream": stream, "think": False, "keep_alive": f"{CHAT_SCADENZA_MIN}m",
        "options": {**OPZIONI_CHAT, "num_ctx": s.num_ctx},
        "messages": [{"role": "system", "content": s.sistema}, *s.messaggi],
    }


async def genera(s: Sessione) -> tuple[str, dict]:
    """Risposta completa (non a pezzi). L'ultima voce di s.messaggi è la domanda dell'utente."""
    adattamento = adatta_contesto(s)
    inizio = time.monotonic()
    await attendi_precarico(s)
    ultimo_errore = None
    async with httpx.AsyncClient(timeout=httpx.Timeout(300, connect=10)) as client:
        for _ in range(2):  # secondo tentativo se il caricamento sulla GPU fallisce
            try:
                r = await client.post(f"{OLLAMA_URL}/api/chat", json=richiesta_ollama(s, False))
                r.raise_for_status()
                break
            except httpx.HTTPError as e:
                ultimo_errore = e
        else:
            raise HTTPException(status_code=503, detail=f"Il modello non risponde: {ultimo_errore}")
    corpo = r.json()
    testo = pulisci(corpo.get("message", {}).get("content", ""))
    s.messaggi.append({"role": "assistant", "content": testo})
    s.ultimo_uso = time.monotonic()
    return testo, {
        "secondi": round(time.monotonic() - inizio, 1),
        "contesto_token": s.num_ctx,
        "token_stimati": token_conversazione(s),
        **adattamento,
    }


async def flusso(s: Sessione, domanda: str):
    """Risposta a pezzi, una riga JSON per pezzo (application/x-ndjson):
    {"tipo":"testo","testo":"..."} ... e alla fine {"tipo":"fine",...} oppure {"tipo":"errore",...}."""
    async with s.lock:
        s.messaggi.append({"role": "user", "content": domanda})
        adattamento = adatta_contesto(s)
        inizio = time.monotonic()
        await attendi_precarico(s)
        parti: list[str] = []
        completata = False
        try:
            async with httpx.AsyncClient(timeout=httpx.Timeout(300, connect=10)) as client:
                for tentativo in range(2):
                    async with client.stream("POST", f"{OLLAMA_URL}/api/chat",
                                             json=richiesta_ollama(s, True)) as r:
                        if r.status_code != 200:
                            errore = (await r.aread()).decode("utf-8", "replace")[:300]
                            if tentativo == 0:
                                continue
                            raise RuntimeError(f"Ollama {r.status_code}: {errore}")
                        async for riga in r.aiter_lines():
                            if not riga.strip():
                                continue
                            d = json.loads(riga)
                            if d.get("error"):
                                raise RuntimeError(d["error"])
                            pezzo = pulisci_pezzo(d.get("message", {}).get("content", ""))
                            if pezzo:
                                parti.append(pezzo)
                                yield json.dumps({"tipo": "testo", "testo": pezzo}, ensure_ascii=False) + "\n"
                        break
            completata = True
        except (httpx.HTTPError, RuntimeError, json.JSONDecodeError) as e:
            yield json.dumps({"tipo": "errore", "dettaglio": f"Il modello non risponde: {e}"},
                             ensure_ascii=False) + "\n"
        finally:
            # anche se l'app interrompe la lettura: si tiene la parte di risposta già scritta,
            # oppure si toglie la domanda rimasta senza risposta
            if parti:
                s.messaggi.append({"role": "assistant", "content": pulisci("".join(parti))})
            elif s.messaggi and s.messaggi[-1]["role"] == "user":
                s.messaggi.pop()
            s.ultimo_uso = time.monotonic()
        if completata:
            yield json.dumps({"tipo": "fine", "secondi": round(time.monotonic() - inizio, 1),
                              "contesto_token": s.num_ctx, "token_stimati": token_conversazione(s),
                              **adattamento}, ensure_ascii=False) + "\n"


async def _precarica(num_ctx: int) -> None:
    """Carica il modello della chat in background con il contesto giusto: la prima risposta è più veloce."""
    try:
        async with httpx.AsyncClient(timeout=120) as client:
            await client.post(f"{OLLAMA_URL}/api/generate",
                              json={"model": CHAT_MODEL, "keep_alive": f"{CHAT_SCADENZA_MIN}m",
                                    "options": {"num_ctx": num_ctx}})
    except httpx.HTTPError:
        pass


# ---------------------------------------------------------------- endpoint

@router.post("", status_code=201, summary="Apre la chat con il diario recente")
@limiter.limit("10/minute")
async def apri_chat(request: Request, corpo: AperturaChat):
    await rimuovi_scadute()
    while len(sessioni) >= CHAT_MAX_SESSIONI:  # troppe chat aperte: chiude quella ferma da più tempo
        vecchia = min(sessioni.values(), key=lambda x: x.ultimo_uso)
        _cancella(sessioni.pop(vecchia.id))

    if corpo.fabbisogno and not (corpo.profilo and corpo.profilo.fabbisogno):
        corpo.profilo = (corpo.profilo or Profilo()).model_copy(update={"fabbisogno": corpo.fabbisogno})
    await run_in_threadpool(completa_diario, corpo.diario)
    sistema, info = costruisci_contesto(corpo.diario, corpo.profilo, date.today())
    s = Sessione(id=secrets.token_urlsafe(18), sistema=sistema, num_ctx=CHAT_NUM_CTX_MIN)
    s.num_ctx = ctx_per(token_conversazione(s) + RISERVA_CONVERSAZIONE + MAX_RISPOSTA)
    sessioni[s.id] = s

    risposta = {
        "id_chat": s.id,
        "modello": CHAT_MODEL,
        "scade_dopo_min_di_inattivita": CHAT_SCADENZA_MIN,
        "contesto_token": s.num_ctx,
        "token_diario_stimati": token_conversazione(s),
        "riepilogo": info,
        "messaggio_iniziale": None,
    }
    if corpo.saluto:
        async with s.lock:
            s.messaggi.append({"role": "user", "content": SALUTO})
            try:
                testo, dati = await genera(s)
            except HTTPException:
                s.messaggi.pop()
                raise
        risposta["messaggio_iniziale"] = testo
        risposta["secondi"] = dati["secondi"]
    else:
        s.precarico = asyncio.create_task(_precarica(s.num_ctx))
        _compiti.add(s.precarico)
        s.precarico.add_done_callback(_compiti.discard)
    return risposta


@router.post("/{id_chat}/messaggi", summary="Domanda dell'utente; con ?stream=1 la risposta arriva a pezzi")
@limiter.limit("20/minute")
async def invia_messaggio(request: Request, id_chat: str, domanda: Domanda,
                          stream: int = Query(0, description="1 = risposta a pezzi (application/x-ndjson)")):
    s = prendi(id_chat)
    if stream:
        return StreamingResponse(flusso(s, domanda.testo), media_type="application/x-ndjson; charset=utf-8",
                                 headers={"Cache-Control": "no-cache", "X-Accel-Buffering": "no"})
    async with s.lock:
        s.messaggi.append({"role": "user", "content": domanda.testo})
        try:
            testo, dati = await genera(s)
        except HTTPException:
            s.messaggi.pop()
            raise
    return {"risposta": testo, **dati}


@router.get("/{id_chat}", summary="Stato della chat (senza contenuti)")
async def stato_chat(request: Request, id_chat: str):
    s = sessioni.get(id_chat)
    if s is None:
        raise HTTPException(status_code=404, detail="Chat non trovata: è stata chiusa o è scaduta.")
    return {"id_chat": s.id, "messaggi": len(s.messaggi), "contesto_token": s.num_ctx,
            "token_stimati": token_conversazione(s),
            "scade_tra_s": max(0, round(CHAT_SCADENZA_MIN * 60 - (time.monotonic() - s.ultimo_uso)))}


@router.delete("/{id_chat}", summary="Chiude la chat e cancella diario e conversazione")
async def chiudi_chat(request: Request, id_chat: str):
    s = sessioni.pop(id_chat, None)
    if s is not None:
        _cancella(s)
    if not sessioni:
        await scarica_modello(CHAT_MODEL)  # nessuna chat aperta: libera la GPU
    return {"chiusa": True, "era_aperta": s is not None}
