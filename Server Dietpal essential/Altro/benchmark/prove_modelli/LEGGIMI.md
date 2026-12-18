# Prove dei modelli di visione (15/12/2026)

Cartella separata: qui niente cambia il server. Gli script leggono `api\` (riduzione della foto, ricerca nella
banca dati, calcolo dei valori) senza modificarlo e chiamano Ollama direttamente, non l'API.

| File | Cosa contiene |
|---|---|
| `prova.py` | prova un modello con un prompt sulle 33 foto (`Altro\benchmark\` + `Altro\benchmark\Foto benchmark\`) e le 2 di `senza_cibo\`, giudica ogni risposta e salva in `risultati\` |
| `verita.json` | per ogni foto: cosa c'è davvero, nomi accettati, nomi esclusi, intervallo di kcal plausibile |
| `riepilogo.py` | tabelle Markdown da tutti i risultati |
| `prompt\` | i prompt provati |
| `risultati\` | un file JSON per prova (risposte complete, giudizi, tempi) |
| `RESOCONTO_COMPLETO.md`, `RESOCONTO_BREVE.md` | i resoconti |

Uso (dalla cartella `api`, con database e Ollama accesi):

```powershell
.venv\Scripts\python.exe ..\Altro\benchmark\prove_modelli\prova.py --modello qwen3.5:9b --prompt ..\Altro\benchmark\prove_modelli\prompt\v5_neutro.txt --etichetta P1_v5neutro
.venv\Scripts\python.exe ..\Altro\benchmark\prove_modelli\riepilogo.py
```

Giudizio (uguale per tutti i modelli):
- **giusta**: nome del piatto giusto e calorie totali dentro l'intervallo plausibile;
- **approssimata**: nome giusto e calorie fuori dall'intervallo di non più del 30%, oppure nome sbagliato ma
  calorie dentro l'intervallo;
- **sbagliata**: tutto il resto.
Le calorie "vere" sono stime fatte guardando le foto, non pesate.
