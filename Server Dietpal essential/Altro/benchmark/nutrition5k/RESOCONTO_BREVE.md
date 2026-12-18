# Nutrition5k: in breve (17/12/2026, aggiornato alle 20:30)

**Nel server ora**: prompt **v8** (nelle prove "v7_veloce2") + **correzione nel codice**: se nella foto ci sono 2 o più
cibi, i grammi vengono moltiplicati per 0,8. Criteri (decisi da Oleksandr): prima il riconoscimento dei cibi, le
calorie giudicate solo su Nutrition5k (le kcal delle foto italiane sono stime nostre).

Su tutte le **300 foto di Nutrition5k** (segno: **+ = il server stima più calorie del vero, − = meno**):

| | Errore medio con segno | Errore mediano con segno | Errore assoluto mediano | Entro ±25% | Riconoscimento (F1) | Secondi |
|---|---|---|---|---|---|---|
| v6 (fino al 16/12) | +54% | +26% | 56% | 75/300 | 70,1 | 5,0 |
| v7 (stamattina) | +62% | +29% | 56% | 77/300 | 69,8 | 4,1 |
| **v8 + correzione (ora)** | **+9%** | **−8%** | **37%** | **101/300** | **71,6** | **4,0** |

- Il server non sovrastima più in modo sistematico: con la v8 e la correzione le stime sopra il vero (134) e sotto
  (166) quasi si bilanciano; prima erano 2 su 3 sopra.
- Riconoscimento: trova il 67,7% (in peso) degli ingredienti veri, e il 75,9% dei cibi che nomina sono davvero
  nel piatto.
- Foto italiane, solo nomi dei piatti: 28 giusti su 33 (prima 30): sbaglia carbonara ("spaghetti con crema gialla
  e bacon"), zeppole, amatriciana, pasta alla panna, eba. Passando dall'API: 3,3 s a foto.
