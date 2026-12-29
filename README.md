# DietPal

App Android che riconosce un piatto da una foto, stima grammi e valori nutrizionali e tiene un diario alimentare.

Progetto di Ingegneria del Software, gruppo 19: Michele Matarrese (app Android), Oleksandr Boiko (server).

> DietPal è uno strumento educativo e non sostituisce un medico. I valori mostrati sono stime indicative.

## Cosa fa

- **Scanner:** fotografa il pasto, o sceglie una foto dalla galleria, e riconosce gli alimenti. Per ognuno propone la voce principale e fino a 2 alternative.
- **Correzione:** l'utente può cambiare i grammi, scegliere un'alternativa, togliere un alimento o cercarne un altro a mano.
- **Diario:** mostra i pasti del giorno e confronta calorie e macronutrienti con il fabbisogno.
- **Calendario:** apre il diario dei giorni passati e mostra il grafico delle calorie per settimana o mese.
- **AI Chat:** dà consigli generici in base al diario degli ultimi 7 giorni.
- **Profilo:** calcola il fabbisogno giornaliero e gestisce obiettivo, allergie, preferenze e promemoria.

## Come avviarla

Servono Android Studio (sviluppata con la versione 2026.2), un telefono o un emulatore con Android 7.0 o successivo e una connessione a internet.

1. Aprire in Android Studio la cartella principale del progetto e attendere la fine della sincronizzazione.
2. Aggiungere queste due righe al file `local.properties`, nella cartella principale. I valori vanno chiesti al gruppo:

   ```properties
   server.url=https://indirizzo-del-server/
   server.key=chiave-del-server
   ```

   L'indirizzo deve finire con `/`. Il file non va condiviso né caricato su GitHub.
3. Accendere il server, come spiegato nel file `README.md` nella cartella `Server Dietpal essential`.
4. Scegliere il dispositivo e premere **Run**.
5. Nell'app, registrarsi con un'email e una password di almeno 6 caratteri, poi compilare il Profilo.

Senza server funzionano accesso, diario già salvato, calendario e profilo. Non funzionano il riconoscimento delle foto, la ricerca degli alimenti e la chat.

## Com'è organizzato

| Cartella | Contenuto |
|---|---|
| `app/` | l'app Android |
| `app/src/main/java/.../schermate/` | le schermate |
| `app/src/main/java/.../dati/` | diario, profilo, calcoli e chiamate al server |
| `app/src/main/java/.../ui/theme/` | colori e caratteri |
| `Server Dietpal essential/` | server, banca dati e benchmark |
| `Documentazione/` | requisiti, diagrammi UML, stato dell'arte, Gantt e costi |

**Tecnologie dell'app:** Kotlin, Jetpack Compose, CameraX, Room, Retrofit e OkHttp, Firebase Authentication, WorkManager, Vico, Calendar.

## Dati e privacy

Diario e profilo restano sul telefono, separati per ogni account. Al server vengono inviati solo:

- la foto da analizzare;
- le parole cercate;
- per la chat, le domande, il diario degli ultimi 7 giorni, l'obiettivo, i valori giornalieri consigliati e, se inserite, allergie e preferenze.

Età, sesso, peso e altezza non vengono inviati. L'accesso è gestito da Firebase Authentication, che riceve email e password.

## Fonti

- Valori nutrizionali: USDA FoodData Central; CREA Centro di ricerca Alimenti e Nutrizione, Tabelle di composizione degli alimenti.
- Macronutrienti consigliati: LARN (SINU); ISSN, Jäger et al. 2017.
- Font Manrope, con licenza SIL Open Font License (`app/src/main/assets/licenze/manrope_OFL.txt`).
