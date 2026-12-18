# Confronto modelli per le foto: in breve (16/12/2026)

**Consiglio: passare a `qwen3.5:9b` con il prompt `v6_misure`.**
È il più preciso (22 giuste su 33, contro 19 dell'attuale qwen3-vl), è più veloce (4,2 s a foto contro 5,8)
e sta tutto nella memoria della GPU (5,6 GB).

| Modello | Prompt migliore | Giuste | Approssimate | Sbagliate | Secondi a foto |
|---|---|---|---|---|---|
| **qwen3.5:9b** | v6_misure | **22** | 6 | 5 | 4,2 |
| qwen2.5vl:7b | v6_en (in inglese) | 20 | 4 | 9 | 3,6 |
| qwen3-vl:8b (attuale) | v5 neutro | 19 | 8 | 6 | 5,8 |
| minicpm-v4.5 | v6_misure | 17 | 10 | 6 | 4,9 |

- Tutti e 4 riconoscono le 2 foto senza cibo.
- Nessun modello riconosce eba con egusi e struffoli; l'amatriciana viene presa per carbonara o pasta al pomodoro.
- Se serve la massima velocità: qwen3.5:9b con il prompt breve fa 17 giuste in 2,2 s a foto.
- Prima di cambiare: provare qwen3.5:9b anche per la chat (non l'ho provato) oppure lasciare qwen3-vl per la chat.
- I tempi sono con la GPU a piena potenza; ieri sera la GPU era limitata a 24 W e tutto andava a metà velocità.
