package com.example.dietpalmichele.dati

// Dati inventati per provare l'app: NON provengono da USDA o CREA
val pastoFinto = RisultatoRiconoscimento(
    opzioni = listOf(
        OpzionePiatto(
            nome = "Pasta al pomodoro",
            confidenza = 0.82,
            voceDatabase = VoceDatabase(
                id = "finto-1",
                nome = "Pasta al pomodoro",
                fonte = "CREA (dato di prova)",
                kcalPer100g = 130.0,
                proteinePer100g = 4.0,
                carboidratiPer100g = 25.0,
                grassiPer100g = 2.0
            )
        ),
        OpzionePiatto(
            nome = "Penne all'arrabbiata",
            confidenza = 0.11,
            voceDatabase = VoceDatabase(
                id = "finto-2",
                nome = "Penne all'arrabbiata",
                fonte = "CREA (dato di prova)",
                kcalPer100g = 140.0,
                proteinePer100g = 4.5,
                carboidratiPer100g = 26.0,
                grassiPer100g = 2.5
            )
        ),
        OpzionePiatto(
            nome = "Spaghetti al sugo",
            confidenza = 0.05,
            voceDatabase = VoceDatabase(
                id = "finto-3",
                nome = "Spaghetti al sugo",
                fonte = "USDA (dato di prova)",
                kcalPer100g = 135.0,
                proteinePer100g = 4.2,
                carboidratiPer100g = 25.5,
                grassiPer100g = 2.2
            )
        )
    ),
    grammiStimati = 250.0,
    daConfermare = false
)

