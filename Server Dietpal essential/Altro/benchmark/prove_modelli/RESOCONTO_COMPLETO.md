# Confronto di 4 modelli di visione per le foto dei pasti (15-16/12/2026)

## In breve

Il modello migliore è **qwen3.5:9b con il prompt `v6_misure`**: 22 giuste, 6 approssimate e 5 sbagliate su
33 foto, in 4,2 secondi a foto, tutto nella GPU. L'attuale qwen3-vl:8b fa al massimo 19 giuste in 5,8 s e
non sta tutto nella GPU (88%). Niente è stato cambiato nel server: tutte le prove sono in `Altro\benchmark\prove_modelli\`.

## Come ho fatto la prova

- **Foto**: le 16 di `Altro\benchmark\`, le 17 di `Altro\benchmark\Foto benchmark\` e 2 foto senza cibo (sfondi di Windows).
- **Modelli** (tutti con Ollama 0.40.22, 4 bit, contesto 3072, temperatura 0):
  qwen3-vl:8b-instruct (attuale), qwen3.5:9b, qwen2.5vl:7b, minicpm-v4.5 (8B).
- **Prova 1**: tutti con lo stesso prompt `v5_neutro`, cioè il v5 del server senza la regola sui condimenti
  della pasta (carbonara, amatriciana, pesto, panna, ragù), senza 'cheesecake' tra gli esempi e senza
  'insalata di riso', 'lumache' e 'brodo con noodle'. Così nel prompt non c'è nessun piatto delle foto di prova.
- **Prova 2**: altri 2 prompt per ogni modello, quindi 3 versioni ciascuno, sempre senza piatti delle foto di prova:
  - `v6_misure`: le osservazioni chiedono anche la grandezza della porzione rispetto al piatto e alle posate
    (piatto 26 cm, ciotola 15 cm, forchetta 20 cm); più pesi tipici (torta intera, condimento a parte 10-30 g);
  - `v6_breve`: senza osservazioni e con regole più corte, per andare più veloce;
  - `v6_en`: come `v6_misure` ma con le istruzioni in inglese (le risposte restano in italiano).
- **Giudizio**, uguale per tutti e automatico (`verita.json`): per ogni foto ho scritto prima il nome giusto e un
  intervallo di calorie plausibile guardando la foto.
  - **giusta**: nome giusto e calorie nell'intervallo;
  - **approssimata**: nome giusto e calorie fuori di non più del 30%, oppure nome sbagliato ma calorie giuste;
  - **sbagliata**: il resto.
  La regola automatica è un po' diversa dal mio giudizio a mano di ieri: per esempio qwen3-vl con il prompt v5
  del server ieri faceva 17 giuste a mano, con il prompt neutro oggi ne fa 19 con questa regola.
- **Tempi**: secondi del modello a foto, con il modello già caricato. La ricerca nella banca dati aggiunge
  circa 0,3 s. La prima serie di prove, ieri sera, è andata con la GPU del portatile limitata a circa 24 W e
  500 MHz (motivo "SW power cap", forse una modalità di risparmio del portatile): i tempi erano circa il doppio.
  Stamattina la GPU andava a piena potenza e **ho rifatto tutte le 12 prove**: i tempi qui sotto sono quelli
  buoni. Le risposte erano identiche tra le due serie, quindi i modelli sono ripetibili.

## Risultati: tutte le 12 prove

| Modello | Prompt | Giuste | Approssimate | Sbagliate | Nome giusto | Senza cibo | s medi | s max | In GPU |
|---|---|---|---|---|---|---|---|---|---|
| **qwen3.5:9b** | **v6_misure** | **22** | 6 | 5 | 30/33 | 2/2 | 4,2 | 5,5 | 100%, 5,6 GB |
| qwen2.5vl:7b | v6_en | 20 | 4 | 9 | 28/33 | 2/2 | 3,6 | 4,3 | 100%, 5,3 GB |
| qwen3.5:9b | v5_neutro | 19 | 9 | 5 | 29/33 | 2/2 | 3,5 | 5,2 | 100%, 5,6 GB |
| qwen3-vl:8b | v5_neutro | 19 | 8 | 6 | 30/33 | 2/2 | 5,8 | 8,3 | 88%, 6,2 GB |
| qwen3-vl:8b | v6_breve | 18 | 6 | 9 | 26/33 | 2/2 | 3,3 | 9,4 | 88%, 6,2 GB |
| qwen3.5:9b | v6_breve | 17 | 10 | 6 | 29/33 | 2/2 | 2,2 | 3,9 | 100%, 5,6 GB |
| minicpm-v4.5 | v6_misure | 17 | 10 | 6 | 25/33 | 2/2 | 4,9 | 10,2 | 91%, 5,7 GB |
| minicpm-v4.5 | v6_en | 17 | 7 | 9 | 24/33 | 1/2 | 4,9 | 8,0 | 91%, 5,7 GB |
| minicpm-v4.5 | v5_neutro | 14 | 13 | 6 | 28/33 | 2/2 | 3,5 | 4,5 | 91%, 5,7 GB |
| qwen3-vl:8b | v6_misure | 14 | 8 | 11 | 30/33 | 2/2 | 6,5 | 8,6 | 88%, 6,2 GB |
| qwen2.5vl:7b | v6_breve | 12 | 11 | 10 | 27/33 | 2/2 | 3,0 | 8,7 | 100%, 5,3 GB |
| qwen2.5vl:7b | v5_neutro | 11 | 15 | 7 | 27/33 | 2/2 | 3,9 | 6,4 | 100%, 5,3 GB |

Cosa si vede:
- Il prompt conta quasi quanto il modello: qwen2.5vl passa da 11 a 20 giuste solo cambiando prompt (in inglese).
- Il prompt `v6_misure` aiuta qwen3.5 (+3) e minicpm (+3), ma peggiora qwen3-vl (-5): per qwen3-vl il prompt
  migliore resta quello neutro.
- Il prompt breve è il più veloce, ma perde 1-3 risposte giuste.
- qwen3-vl e minicpm non stanno tutti nella GPU da 8 GB (88-91%): per questo sono un po' più lenti.

## Foto per foto, con il prompt migliore di ogni modello

G = giusta, A = approssimata, S = sbagliata; il numero è il totale di kcal calcolato.

| Foto | Cosa c'è | qwen3-vl v5_neutro | qwen2.5vl v6_en | minicpm v6_misure | qwen3.5 v6_misure |
|---|---|---|---|---|---|
| 3239048519.jpg | linguine con panna e formaggio | A 735 | G 510 | A 612 | G 653 |
| bsgrgaegfaeg.jpg | fetta di lasagna | G 417 | G 490 | G 686 | G 445 |
| dgerrg.jpg | zuppa di verza e carote | G 251 | G 150 | G 175 | G 175 |
| dgfdndfb.jpg | budino al cioccolato intero | A 199 | G 552 | G 626 | G 398 |
| dvcsdvsv.jpg | 5 ciambelle glassate e 4 cioccolatini | G 1567 | S 834 | G 1330 | G 1708 |
| ethehet.jpg | fetta di tiramisù | G 530 | G 530 | G 424 | G 635 |
| For23234no2323no2342no.jpg | pasta al forno, teglia intera | S 565 | G 1570 | S 540 | G 1764 |
| fwegfwegf.jpg | spaghetti al pomodoro | G 339 | A 282 | G 316 | G 362 |
| gjkfhjfhj.jpg | pizza alla Nutella | A 868 | G 992 | S 620 | S 347 |
| gngfgnfgnn.jpg | zuppa di fagioli con crostini | G 644 | S 201 | A 302 | G 489 |
| gwsvs.jpg | 8 dolcetti natalizi | A 1647 | G 828 | S 238 | G 765 |
| rgrsgsg.jpg | patate arrosto | G 532 | S 162 | G 672 | G 672 |
| sdvwvwv.jpg | cheeseburger | G 628 | G 628 | G 720 | G 762 |
| tjybv.jpg | pizza alle verdure intera | G 900 | G 1012 | A 1112 | G 945 |
| ykyk.jpg | pizza margherita | G 822 | G 705 | G 822 | S 352 |
| yukug.jpg | pizza quattro stagioni | G 942 | G 992 | A 620 | G 1042 |
| 323rwefqe.webp | fette di zucca al forno | S 285 | G 193 | A 60 | A 238 |
| cgjk.webp | trofie al pesto | G 525 | G 612 | G 490 | G 560 |
| cyl.webp | spaghetti alla carbonara | G 735 | G 612 | G 686 | G 784 |
| dgsfb.webp | panino di focaccia farcito | G 861 | A 574 | G 895 | A 1002 |
| download.webp | eba con zuppa egusi | S 116 | S 182 | S 591 | S 1357 |
| dtnhdf.webp | 12 lumache alla bourguignonne | G 402 | G 316 | S 0 | A 234 |
| faed.webp | fetta di ciambellone | G 289 | G 362 | A 301 | G 289 |
| farfallesalmoneepanna.webp | farfalle al salmone e panna | G 639 | A 612 | G 539 | S 163 |
| fkugk.webp | 3 zeppole di San Giuseppe | A 1104 | S 1450 | A 442 | G 658 |
| gjmfh.webp | struffoli | A 966 | S 542 | S 852 | S 651 |
| iiv.webp | spaghetti all'amatriciana | S 339 | S 282 | A 735 | A 784 |
| OIP.webp | cous cous con carne e verdure | A 806 | S 608 | A 806 | G 1094 |
| sfymfy.webp | 4 pannocchie grigliate e burro | S 11546 | A 748 | A 329 | A 720 |
| tuk.webp | insalata di riso con tonno | G 493 | G 500 | G 600 | G 518 |
| tuxzfyf.webp | pelmeni con panna acida | S 108 | S 32 | G 500 | A 819 |
| yil,f.webp | fetta di cheesecake ai lamponi | G 598 | G 580 | G 479 | G 479 |
| ztj.webp | ramen con maiale e uova | A 444 | G 508 | G 721 | G 616 |
| paesaggio.jpg | nessun cibo | G 0 | G 0 | G 0 | G 0 |
| sfondo.jpg | nessun cibo | G 0 | G 0 | G 0 | G 0 |

## Gli errori di qwen3.5:9b con v6_misure

- **Pizza margherita** e **pizza alla Nutella**: riconosciute, ma pesate 140-150 g (una pizza intera è 300-450 g).
- **Farfalle al salmone e panna**: chiamate "farfalle ripiene" e abbinate a un sugo per spaghetti (163 kcal).
- **Eba con egusi**: "polpette di mais", abbinate al mais secco (1357 kcal).
- **Struffoli**: "polpette fritte con caramello", abbinate a polpette di carne.
- **Amatriciana**: chiamata carbonara (calorie quasi giuste, nome sbagliato).
- Approssimate: zucca (aggiunge pane da un altro piatto), lumache (calorie basse), pannocchie (burro 40 g),
  pelmeni (chiamati vareniki, calorie alte), panino (abbinato al "formaggio per panini").

## Problemi trovati nella ricerca della banca dati (non corretti, il server non è stato toccato)

- "Mais grigliato" con qwen3-vl viene abbinato a **"Olio di mais"** (899 kcal/100 g): 11.546 kcal per le pannocchie.
  La ricerca dovrebbe penalizzare gli oli quando non si chiede olio, come fa già con amido e farina.
- "Riso con tonno e olive" viene abbinato a "Rice dessert or salad with fruit" (le calorie tornano, la voce no).
- "Panino al formaggio" viene abbinato a "Cheese as ingredient in sandwiches" (solo il formaggio).

## Cosa servirebbe per passare a qwen3.5:9b

1. `.env`: `OLLAMA_MODEL=qwen3.5:9b` e il prompt `v6_misure` in `api\main.py` (il campo `osservazioni` c'è già).
   L'API manda già `"think": false`, che per qwen3.5 serve (altrimenti ragiona ed è circa 10 volte più lento).
2. Decidere la chat: provare qwen3.5:9b anche lì (non l'ho fatto), oppure lasciare qwen3-vl per la chat;
   in quel caso, passando dalle foto alla chat il modello si ricarica (circa 7 s).
3. Rifare `Altro\benchmark\esegui_api.py` dopo il cambio, per controllare tutto attraverso l'API.

## Limiti della prova

- Le varianti di prompt sono state scelte guardando i risultati sulle stesse 33 foto: il prompt migliore di
  ogni modello è un po' favorito. Nessun prompt contiene piatti delle foto di prova.
- Le calorie "vere" sono mie stime dalle foto, non pesate; gli intervalli sono larghi.
- 33 foto sono poche: una differenza di 1-2 risposte tra due prove non è significativa; 22 contro 19 o 20 contro 11 sì.

## File

- `Altro\benchmark\prove_modelli\prompt\`: `v5_neutro.txt`, `v6_misure.txt`, `v6_breve.txt`, `v6_en.txt`.
- `Altro\benchmark\prove_modelli\risultati\`: un JSON per ogni prova, con risposte complete, voci della banca dati, giudizi e tempi.
- `Altro\benchmark\prove_modelli\verita.json`, `prova.py`, `riepilogo.py`, `LEGGIMI.md`.
- I 3 modelli nuovi sono installati in Ollama (6-6,6 GB ciascuno). Per toglierne uno: `ollama rm NOME`.
