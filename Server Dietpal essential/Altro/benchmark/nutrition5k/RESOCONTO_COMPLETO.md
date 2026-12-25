# Benchmark con Nutrition5k e miglioramento del prompt (17/12/2026)

## In breve

- Nel server ora c'è il prompt **v7** (`Altro\benchmark\prompt_v7.txt`): la v6 con il campo `osservazioni` limitato a
  35 parole. Ha la stessa precisione della v6 ed è circa 1 secondo più veloce a foto (3,3 s di media passando
  dall'API sulle 35 foto di prova, contro 4,4 s).
- Su Nutrition5k la v6 sovrastima i grammi di circa il 30%. I prompt che stimano i grammi "dal volume" (quanta
  parte del piatto occupa il cibo) riducono l'errore sulle calorie dal 57% al 46%, ma sulle nostre foto italiane
  scendono da 22 a 16-18 risposte giuste: sottostimano i piatti interi (pasta, zuppe, pizze). Ho scelto la
  precisione sulle foto italiane; il prompt "volume" resta pronto se l'app verrà usata soprattutto per piatti misti.
- Ricerca: due regole nuove (condimenti e ingredienti calorici). Test della ricerca: 64/64 e 290/296.

## Il dataset

- **Nutrition5k** (Google Research, licenza CC BY 4.0): circa 5.000 piatti di una mensa americana, ognuno pesato
  ingrediente per ingrediente, con calorie e macronutrienti calcolati sui pesi veri.
- **300 piatti scelti** (`scegli_e_scarica.py`) per la massima varietà: si prendono a turno, in 5 fasce di calorie,
  i piatti che aggiungono più ingredienti nuovi. Risultato: 197 ingredienti diversi sui 250 del dataset, da 21 a
  1.238 kcal (mediana 237). Scartati i piatti sotto 30 g o 20 kcal.
- **Metà foto inclinate** (`aggiungi_inclinate.py`): Nutrition5k ha le riprese inclinate come brevi video da 4
  telecamere; per 150 piatti si scarica un video e se ne estrae il fotogramma centrale. Le telecamere B e C
  riprendono spesso da sotto il vetro o capovolte (non come un telefono): si usano solo A e D. 11 piatti senza
  video restano dall'alto. Totale: 161 foto dall'alto, 139 inclinate (101 MB, in `dati\foto\`, esclusi da Git).
- **Due gruppi**: 150 di **taratura** (78 dall'alto, 72 inclinate) per migliorare i prompt e 150 di **verifica**
  (83 + 67) mai usati durante la taratura, per il confronto finale.
- Limiti: cibo da mensa americana (insalate, verdure, uova, carne alla griglia, frutta), porzioni piccole
  (mediana 237 kcal), piatti con molti cibi insieme. È molto diverso dai piatti interi italiani.

## Come si misura (`prova_n5k.py`)

Ogni foto passa dalla stessa strada del server (riduzione della foto, modello qwen3.5:9b, ricerca nella banca
dati), una alla volta. Per ogni piatto: errore sulle calorie totali e sui grammi totali (in % del vero),
riconoscimento (quota in peso degli ingredienti veri da almeno 10 g nominati nella risposta), secondi del modello.

## Risultati su Nutrition5k

Errore mediano kcal = metà dei piatti ha un errore più piccolo di così. Entro 25% / 50% = numero di piatti su 150.
Bias = media di (stima - vero): positivo vuol dire che il server sovrastima.

### Taratura (150 piatti)

| Prompt | Errore mediano kcal | Entro 25% | Entro 50% | Bias kcal | Bias grammi | Riconoscimento | Secondi |
|---|---|---|---|---|---|---|---|
| v6 (server prima) | 50% | 43 | 75 | +51% | +31% | 64% | 4,9 |
| v7_volume | 36% | 55 | 95 | +33% | +20% | 66% | 5,3 |
| v7_veloce | 38% | 55 | 87 | +43% | +21% | 64% | 3,9 |
| v7_veloce2 | 31% | 57 | 95 | +26% | +14% | 68% | 3,8 |

### Verifica (150 piatti mai visti)

| Prompt | Errore mediano kcal | Entro 25% | Entro 50% | Bias kcal | Bias grammi | Riconoscimento | Secondi |
|---|---|---|---|---|---|---|---|
| v6 (server prima) | 57% | 32 | 63 | +56% | +28% | 66% | 5,1 |
| v7_veloce | 48% | 37 | 77 | +41% | +20% | 67% | 4,0 |
| v7_veloce2 | 46% | 35 | 80 | +26% | +13% | 68% | 4,1 |
| **v7 (server ora, era "v11")** | 61% | 33 | 65 | +62% | +35% | 64% | 4,2 |

Il guadagno dei prompt "volume" si vede anche sui piatti mai visti, ma è più piccolo che in taratura (prima 50% →
31%, qui 57% → 46%): una parte del miglioramento in taratura veniva dall'adattarsi a quei piatti.

Foto dall'alto e inclinate: errori simili (con v6 56,5% e 57,9%; con v7_veloce2 45,3% e 50,2%). Le inclinate
non sono più difficili per il riconoscimento (67-69% in entrambi i casi).

## Risultati sulle 33 foto italiane

Stesso giudizio del confronto dei modelli (`prove_modelli\verita.json`), stessa ricerca, qwen3.5:9b:

| Prompt | Giuste | Approssimate | Sbagliate | Secondi |
|---|---|---|---|---|
| v6 (server prima) | 22 | 4 | 7 | 4,3 |
| v7_veloce2 (volume, corto) | 16 | 7 | 10 | 3,3 |
| v8 (ricette della v6 + volume) | 17 | 8 | 8 | 3,2 |
| v9 (v6 + volume + osservazioni corte) | 18 | 7 | 8 | 3,2 |
| v10 (v6 + volume) | 17 | 7 | 9 | 4,4 |
| **v7 (server ora: v6 + osservazioni corte)** | **21** | 4 | 8 | **3,2** |

Passando dall'API (`Altro\benchmark\risultati\2026-12-17_1924_qwen35_v7.json`): 21 giuste, 4 approssimate,
8 sbagliate, 2/2 foto senza cibo, 3,3 s di media.

La v10 dimostra che a far peggiorare le foto italiane è la frase sulla stima "dal volume", non le osservazioni
corte: con le pizze, le zuppe e i piatti di pasta interi il modello prende i grammi troppo bassi. Togliere solo
la lunghezza delle osservazioni (v7) non costa precisione e fa risparmiare circa 1 secondo.

## Errori tipici trovati su Nutrition5k

- **Grammi alti**: la v6 parte dalle porzioni "normali" italiane (piatto di pasta 250-350 g), mentre i piatti di
  Nutrition5k sono piccoli e misti.
- **Voci della banca dati sbagliate**, corrette nella ricerca (`api\ricerca.py`, copia di prima in
  `Altro\codici passati\copie del codice\prima_del_prompt_v7_2026-12-17\`):
  - "Insalata Caesar" → "Salad dressing, caesar" (542 kcal/100 g): ora i condimenti (dressing, salsa, sugo, sauce)
    si scelgono solo se la richiesta li nomina → "Caesar salad, with romaine";
  - "Insalata mista con pollo" → "Macaroni or pasta salad with chicken": ora una voce con pasta, riso, patate,
    formaggio o panna che la richiesta non nomina perde punti;
  - "caramellato/candito" contano come lavorazioni.
  Test della ricerca: 64/64 (vecchio) e 290/296 (esteso; un caso in meno: "burrito" ora trova "Burrito bowl", 129
  kcal invece di 150-240).
- **Ancora sbagliati**: "frutta mista" → "Frutta mista caramellata" (217 kcal/100 g); albumi scambiati per
  formaggio spalmabile; patate dolci prese per patate arrosto.

## File

- `scegli_e_scarica.py`, `aggiungi_inclinate.py` (con il venv `.venv_video` che ha PyAV), `dati\` (metadati,
  `piatti.json`, foto).
- `prova_n5k.py` (benchmark), `riabbina_n5k.py` (ricalcola con la ricerca attuale), `analizza_errori.py`.
- `prompt\` (v6, v7_volume, v7_veloce, v7_veloce2, v8, v9, v10, v11 = v7 del server), `risultati\`.
- `Altro\benchmark\giudica_api.py`: giudica un file di `esegui_api.py` con le risposte attese delle 33 foto.

## Se si vuole passare al prompt "volume"

Copiare `prompt\v7_veloce2.txt` in `api\main.py` (PROMPT) con lo stesso schema (ha il campo `osservazioni`) e
riavviare l'API. Conviene se l'app verrà usata soprattutto per piatti con più cibi o porzioni piccole; per piatti
italiani interi la v7 attuale è migliore.

## Aggiornamento delle 20:30: riconoscimento prima di tutto, calorie solo su Nutrition5k

Su indicazione di Oleksandr: il prompt si sceglie soprattutto per il **riconoscimento dei cibi**; le calorie si
giudicano **solo su Nutrition5k** (le kcal "vere" delle foto italiane sono nostre stime); sulle foto italiane conta
solo se il nome del piatto è giusto.

### Misura del riconoscimento (`riconoscimento.py`)

- **Trovati**: quota (in peso) degli ingredienti veri da almeno 10 g nominati nella risposta.
- **Giusti**: quota dei cibi nominati dal modello che sono davvero nel piatto.
- **F1**: media armonica delle due (premia chi trova tanti cibi senza inventarne).

### Correzione nel codice (`api\main.py`, `correggi_grammi`)

Se il modello trova almeno 2 cibi diversi nella foto, i grammi di tutte le voci si moltiplicano per 0,8 (prima
della ricerca in banca dati, quindi anche le calorie). Scelta sui 150 piatti di taratura (`correzione.py` prova le
soglie 1-4 cibi e i fattori 0,5-0,9) e controllata sui 150 di verifica: con il prompt v7 l'errore assoluto mediano
scende da 61% a 48%. Le foto con un solo piatto non cambiano.

### Tutte le 300 foto (segno: + = sovrastima, − = sottostima)

| Prompt | Correzione | Err. medio con segno | Err. mediano con segno | Err. assoluto medio | Err. assoluto mediano | Entro ±25% | Entro ±50% | Sopra / sotto il vero | Trovati | Giusti | F1 | Secondi |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| v6 | no | +54% | +26% | 85% | 56% | 75 | 138 | 190 / 110 | 65,3% | 75,7% | 70,1 | 5,0 |
| v6 | sì | +39% | +8% | 75% | 48% | 87 | 153 | 167 / 133 | 65,3% | 75,7% | 70,1 | 5,0 |
| v7 (v11) | no | +62% | +29% | 88% | 56% | 77 | 141 | 194 / 106 | 64,1% | 76,7% | 69,8 | 4,1 |
| v7 (v11) | sì | +49% | +18% | 79% | 45% | 79 | 164 | 183 / 117 | 64,1% | 76,7% | 69,8 | 4,1 |
| v8 (v7_veloce2) | no | +26% | +9% | 58% | 39% | 92 | 175 | 166 / 134 | 67,7% | 75,9% | 71,6 | 4,0 |
| **v8 (v7_veloce2)** | **sì (server ora)** | **+9%** | **−8%** | **50%** | **37%** | **101** | **195** | 134 / 166 | 67,7% | 75,9% | 71,6 | 4,0 |

L'errore medio con segno è molto più alto del mediano perché pochi piatti hanno errori enormi (voce della banca
dati sbagliata, per esempio "frutta mista" → "Frutta mista caramellata"): la mediana descrive meglio il piatto tipico.

### Prompt v12 (pensato solo per il riconoscimento)

v7 + osservazioni che elencano tutti i cibi distinti + una voce per ogni cibo nei piatti misti, con il nome preciso.
Verifica (150): F1 71,4 (trovati 67,0%, giusti 76,3%), errore assoluto mediano 42%, ma errore medio con segno +61% e
5,1 s a foto. Riconosce come la v8 ma è più lento e sbaglia di più le calorie: non usato. Foto italiane: 29/33 nomi.

### Nomi dei piatti sulle 33 foto italiane (`Altro\benchmark\nomi_italiane.py`)

v6 30, v7 30, v12 29, v8 28 (passando dall'API, `risultati\2026-12-17_2020_qwen35_v8_finale.json`). La v8 sbaglia
carbonara (la descrive come "spaghetti con crema gialla e bacon"), zeppole, amatriciana, pasta alla panna ed eba.

### Scelta

**v8 + correzione** nel server: miglior riconoscimento su Nutrition5k (F1 71,6 sulle 300 foto), errore sulle
calorie quasi senza sbilanciamento (+9% medio, −8% mediano, 101 piatti su 300 entro ±25%), 4,0 s a foto (3,3 s
passando dall'API sulle 35 foto di prova). Costo: 2 nomi italiani in meno su 33. Copie di prima in
`Altro\codici passati\copie del codice\prima_del_prompt_v8_2026-12-17\`.