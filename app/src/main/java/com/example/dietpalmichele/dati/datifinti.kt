/*
   COSA FA QUESTO FILE
   Contiene un piatto inventato, utile per provare la schermata del risultato
   senza fotografare niente. In questo momento l'app NON lo usa.
*/
package com.example.dietpalmichele.dati

// Dati inventati per le prove: NON sono valori nutrizionali veri.
// I sette numeri dentro Valori(...) sono, in ordine: kcal, proteine, carboidrati,
// grassi, fibre, zuccheri e sodio
val pastoFinto = RisultatoRiconoscimento(
    piatto = "pasta al pomodoro con insalata",
    alimenti = listOf(
        Voce(
            nome = "pasta al pomodoro",
            nome_en = "pasta with tomato sauce",
            grammi = 250.0,
            confidenza = 0.9,
            alimento = VoceBancaDati(
                fonte = "usda_fndds",
                codice = "2705401",
                nome = "Pasta with tomato-based sauce, meatless",
                nome_en = "Pasta with tomato-based sauce, meatless",
                categoria = "Pasta mixed dishes",
                somiglianza = 0.912,
                per_100g = Valori(119.0, 3.8, 20.0, 2.6, 1.8, 3.2, 280.0)
            ),
            alternative = listOf(
                VoceBancaDati(
                    fonte = "usda_fndds",
                    codice = "2705402",
                    nome = "Spaghetti with tomato sauce, meatless",
                    nome_en = "Spaghetti with tomato sauce, meatless",
                    categoria = "Pasta mixed dishes",
                    somiglianza = 0.889,
                    per_100g = Valori(130.0, 4.2, 22.0, 2.6, 1.8, 3.4, 310.0)
                ),
                VoceBancaDati(
                    fonte = "usda_sr",
                    codice = "168928",
                    nome = "Pasta, cooked, enriched, without added salt",
                    nome_en = "Pasta, cooked, enriched, without added salt",
                    categoria = "Cereal Grains and Pasta",
                    somiglianza = 0.861,
                    per_100g = Valori(158.0, 5.8, 30.8, 0.8, 1.8, 0.6, 1.0)
                )
            )
        ),
        Voce(
            nome = "insalata verde",
            nome_en = "lettuce, raw",
            grammi = 80.0,
            confidenza = 0.8,
            alimento = VoceBancaDati(
                fonte = "crea",
                codice = "006060",
                nome = "Lattuga",
                nome_en = "Lettuce",
                categoria = "Verdure e ortaggi",
                somiglianza = 0.874,
                per_100g = Valori(19.0, 1.8, 2.2, 0.4, 1.5, 2.2, 9.0)
            ),
            alternative = listOf(
                VoceBancaDati(
                    fonte = "usda_sr",
                    codice = "169247",
                    nome = "Lettuce, green leaf, raw",
                    nome_en = "Lettuce, green leaf, raw",
                    categoria = "Vegetables and Vegetable Products",
                    somiglianza = 0.902,
                    per_100g = Valori(15.0, 1.4, 2.9, 0.2, 1.3, 0.8, 28.0)
                )
            )
        ),
        Voce(
            nome = "olio d'oliva",
            nome_en = "olive oil",
            grammi = 10.0,
            confidenza = 0.7,
            alimento = VoceBancaDati(
                fonte = "crea",
                codice = "007630",
                nome = "Olio di oliva extravergine",
                nome_en = "Olive oil, extra virgin",
                categoria = "Oli e grassi",
                somiglianza = 0.915,
                per_100g = Valori(899.0, 0.0, 0.0, 99.9, 0.0, 0.0, null)
            ),
            alternative = listOf(
                VoceBancaDati(
                    fonte = "usda_sr",
                    codice = "171413",
                    nome = "Oil, olive, salad or cooking",
                    nome_en = "Oil, olive, salad or cooking",
                    categoria = "Fats and Oils",
                    somiglianza = 0.897,
                    per_100g = Valori(884.0, 0.0, 0.0, 100.0, 0.0, 0.0, 2.0)
                )
            )
        )
    )
)