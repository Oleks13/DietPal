# Benchmark e prompt v5 delle foto (15/12/2026)

## In breve

- **33 foto** provate sul server vero (`POST /analizza`): le 17 di `Altro\benchmark\Foto benchmark\` e le 16 di `Altro\benchmark\`.
  Ogni risposta l'ho controllata guardando la foto io stesso.
- **Prompt v4** (quello di prima): 12 giuste, 9 approssimate, 12 sbagliate.
  Sulle 17 foto nuove andava male: 2 giuste e 10 sbagliate.
- **Prompt v5** (ora nell'API): 17 giuste, 8 approssimate, 8 sbagliate.
- Tempo: circa **6 s a foto** invece di 3 (il modello prima scrive cosa vede, poi decide il nome).
- Foto senza cibo (2 paesaggi): `alimenti` vuoto e `piatto` = "" come dice il contratto.

Giudizio: **giusta** = piatto riconosciuto e kcal vicine al vero (entro circa il 30%);
**approssimata** = piatto quasi giusto o kcal sbagliate del 30-45%; **sbagliata** = piatto sbagliato o kcal molto lontane.
Le kcal "vere" sono mie stime guardando la foto, non pesate.

## Foto per foto

### Foto benchmark (17 nuove)

| Foto | Cosa c'è davvero | v4 | v5 |
|---|---|---|---|
| 323rwefqe | zucca al forno a fette | sbagliata: zucca abbinata a "Fiori di zucca" + un panino di 150 g da un altro piatto (435 kcal) | sbagliata: la chiama "zucchine al forno" + 80 g di pane da un altro piatto (327 kcal) |
| cgjk | trofie al pesto | giusta: Pasta al pesto alla genovese, 525 kcal | giusta: uguale |
| cyl | spaghetti alla carbonara | sbagliata: "pasta con uova e pancetta" → pasta all'uovo, 390 kcal | **giusta**: Pasta alla carbonara, 735 kcal |
| dgsfb | panino di focaccia con mozzarella, pomodoro, rucola e pesto | sbagliata: abbinato a "formaggio per panini", 1253 kcal | **giusta**: Sandwich, 861 kcal |
| download | eba con zuppa egusi (cucina nigeriana) | sbagliata: "fagioli + frittelle di mais" | sbagliata: "pounded yam" (parente stretto dell'eba) → igname crudo, manca la zuppa |
| dtnhdf | 12 lumache alla bourguignonne | sbagliata: "cozze" 500 g | approssimata: "lumache alla francese", ma 600 g (pesa anche i gusci); 402 kcal |
| faed | fetta di ciambellone con cioccolato | approssimata: "torta al cioccolato" 120 g, 289 kcal | approssimata: uguale |
| farfallesalmoneepanna | farfalle al salmone e panna | approssimata: "salsa di pesce" → pasta col sugo, 375 kcal | **giusta**: pasta alla panna, 639 kcal |
| fkugk | 3 zeppole di San Giuseppe | sbagliata: abbinate a "Succo di frutta", 168 kcal | approssimata: "pasticcini con crema" → cannoli alla crema, 1104 kcal (un po' alto) |
| gjmfh | struffoli | sbagliata: "dolcetto di riso" → riso al pomodoro | sbagliata: "sfere di pasta fritte" (giusto) ma abbinate a pasta fillo, 1046 kcal (manca la voce) |
| iiv | spaghetti all'amatriciana | sbagliata: "sugo e peperoni" → pasta al pomodoro, 339 kcal | sbagliata: vede il guanciale ma non dice amatriciana → pasta al pomodoro, 339 kcal (vero circa 700) |
| OIP | cous cous con carne e verdure, piatto grande | approssimata: 450 g, 806 kcal | approssimata: 400 g, 716 kcal |
| sfymfy | 4 pannocchie grigliate e burro | giusta: 618 kcal (ma nome in inglese "corn on the cob") | **sbagliata**: 600 g di pannocchie + 50 g di burro dalla ciotolina, 1093 kcal (vero circa 550) |
| tuk | insalata di riso con tonno | approssimata: riso al pomodoro, 315 kcal | approssimata: uguale, 288 kcal (manca la voce) |
| tuxzfyf | pelmeni con panna acida | sbagliata: "zuppa di gnocchi" → crema di pomodoro | sbagliata: "gnocchi con crema acida" → zuppa agropiccante |
| yil,f | fetta di cheesecake ai lamponi | sbagliata: 250 g, 998 kcal | **giusta**: 120 g, Cheesecake, 479 kcal |
| ztj | ramen con maiale e uova | approssimata: "zuppa di noodle" 350 g, 480 kcal | **giusta**: Ramen bowl with meat and egg, 500 g, 635 kcal |

### benchmark (16 di prima)

| Foto | Cosa c'è davvero | v4 | v5 |
|---|---|---|---|
| 3239048519 | linguine con panna e formaggio | sbagliata: abbinate a pasta al pomodoro | **giusta**: pasta alla panna, 612 kcal |
| bsgrgaegfaeg | lasagna | giusta: 686 kcal | giusta: 417 kcal (voce USDA invece di CREA) |
| dgerrg | zuppa di verza e carote | giusta: 94 kcal | approssimata: aggiunge il pane che sta sul tavolo |
| dgfdndfb | budino al cioccolato intero | approssimata: 220 g | approssimata: 140 g (troppo poco) |
| dvcsdvsv | 5 ciambelle e 4 cioccolatini | giusta: 1508 kcal | giusta: 1624 kcal (conta anche i cioccolatini) |
| ethehet | fetta di tiramisù | approssimata: 250 g, 882 kcal | **giusta**: 150 g, 530 kcal |
| For23234no... | pasta al forno, teglia intera | sbagliata: 500 g | sbagliata: 500 g (la teglia sarà almeno 1 kg) |
| fwegfwegf | spaghetti al pomodoro | giusta | giusta |
| gjkfhjfhj | pizza alla Nutella | approssimata: Dessert pizza, 714 kcal | approssimata: pizza al pomodoro, 868 kcal (manca la voce) |
| gngfgnfgnn | zuppa di fagioli e crostini | giusta | giusta |
| gwsvs | 8 dolcetti natalizi ricoperti di zucchero | approssimata: 350 g | sbagliata: 400 g → biscotti integrali, 1676 kcal |
| rgrsgsg | patate arrosto | giusta | giusta |
| sdvwvwv | cheeseburger | giusta | giusta |
| tjybv | pizza alle verdure | giusta | giusta |
| ykyk | pizza margherita | giusta | giusta |
| yukug | pizza quattro stagioni | giusta | giusta |

## Errori del modello che restano

1. **Piatti che il modello non conosce**: pelmeni, eba con egusi, struffoli, zeppole (li descrive bene ma non sa il nome).
2. **Amatriciana**: vede guanciale e pomodoro ma la chiama "spaghetti con guanciale e pomodoro", e la ricerca
   sceglie la pasta al pomodoro (metà delle calorie). Anche con la regola nel prompt.
3. **Zucca scambiata per zucchine** (3 prove su 4).
4. **Pesi**: lumache pesate con i gusci, pannocchie intere (600 g) più 50 g di burro, teglia di pasta al forno
   troppo leggera, budino intero troppo leggero.
5. **Pane da altri piatti**: a volte aggiunge il pane che sta sul tavolo o in un altro piatto.

Qui il limite è il modello da 8 miliardi di parametri: ho provato 4 versioni del prompt e questi casi non migliorano
senza scrivere nel prompt i nomi delle foto di prova.

## Voci che mancano nella banca dati

| Piatto | Cosa sceglie ora | Nota |
|---|---|---|
| Zeppole di San Giuseppe | Cannoli alla crema (368 kcal/100 g) o "Cream puff, custard filled" (264) | la seconda è più vicina |
| Struffoli | niente di adatto | servirebbe una voce sui 400 kcal/100 g |
| Insalata di riso | Riso al sugo di pomodoro (90) o insalata di pasta col tonno (200) | vero circa 150-180 |
| Pelmeni / ravioli di carne in brodo | niente di adatto | vicino: "Ravioli, meat-filled" (190), "Pierogi" (195) |
| Zuppa egusi | niente | c'è "Fufu" (166) per l'eba |
| Pizza alla Nutella | pizza al pomodoro (248) o "Dessert pizza" (204) | vero circa 330 |
| Cous cous con carne e verdure | solo cous cous cotto (179) | |
| Pasta al forno | "Pasta with tomato-based sauce and cheese" (119) | vero circa 170-200 |
| Lumache alla bourguignonne | Lumaca cruda (67) | "Escargot" USDA (158) è più giusto |
| Ciambellone | Torta margherita (370) o "Cake, pound" (353) | vanno bene |

Attenzione: la voce CREA **"Mais"** (357 kcal) è il chicco secco, non il mais da mangiare: prima veniva scelta
per le pannocchie. Ora la ricerca la evita (vedi sotto).

## Cosa ho cambiato

- **`api\main.py`**: prompt v5 (testo anche in `Altro\benchmark\prompt_v5.txt`) e schema con il campo `osservazioni`
  scritto prima del nome. L'app non riceve niente di nuovo: la risposta di `/analizza` è uguale. Se non c'è cibo,
  `piatto` ora è sempre "" (il modello scriveva "piatto vuoto").
  Novità del prompt: nome della ricetta invece della lista di ingredienti (con i condimenti tipici della pasta),
  `nome_en` nello stile USDA "cibo principale, dettagli", solo la parte che si mangia, peso = pezzi × peso di un
  pezzo, più pesi tipici (panino, fetta di torta, pasticcino, ciotola di ramen, frutto).
- **`api\ricerca.py`** (test `prova_ricerca.py` sempre 64/64): "grain" conta come crudo (il "Mais" secco),
  amido e farina come lavorazioni, le voci "beverage" penalizzate se non si chiede da bere ("Corn beverage" per le
  pannocchie), bonus se tutte le parole del cibo principale sono nella voce ("Bean soup" → "Soup, bean",
  "Cheesecake" → "Cheesecake" e non "Torta margherita").
- **`Altro\benchmark\esegui_api.py`** (nuovo): manda le foto delle due cartelle all'API accesa, come l'app, e salva le
  risposte in `Altro\benchmark\risultati\`.
- Documenti: `GUIDA.md`, `CONTRATTO_API.md` (tempo di `/analizza` 5-8 s), `docs\UML.md` e
  `docs\uml.html` (prompt v5), `.gitignore` (esclude `Altro\benchmark\Foto benchmark\`).

## Da sapere

- Alcune regole del prompt nominano piatti che compaiono anche nelle foto di prova (carbonara, amatriciana, pesto,
  pasta alla panna, cheesecake). Sono piatti comuni e voci della banca dati CREA, ma il risultato su queste 33 foto
  è un po' ottimistico: per una prova "alla cieca" servirebbero foto nuove.
- Il modello non è del tutto ripetibile: tra due prove uguali cambiano a volte i grammi (es. pane 30 o 50 g).
- Risultati completi: `2026-12-15_2123_foto_nuove_v4.json` (v4) e `2026-12-15_2158_prompt_v5_finale.json` (v5).
