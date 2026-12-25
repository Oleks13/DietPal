"""Test della ricerca alimenti: per ogni richiesta controlla che la voce scelta abbia kcal per 100 g
in un intervallo plausibile. Usalo dopo ogni modifica a api\\ricerca.py o alla banca dati.

Uso (dalla cartella api, con il database acceso):  .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\prova_ricerca.py
"""

import os
import sys
from pathlib import Path

BENCH = Path(__file__).resolve().parent   # Altro\benchmark
RADICE = BENCH.parents[1]                  # cartella del server
sys.path.insert(0, str(RADICE / "api"))
os.environ.setdefault("HF_HUB_OFFLINE", "1")

from psycopg.rows import dict_row  # noqa: E402
from psycopg_pool import ConnectionPool  # noqa: E402

import main  # noqa: E402

# (richiesta, kcal minime, kcal massime per 100 g)
CASI = [
    # come le manda il riconoscimento foto: "nome inglese (nome italiano)"
    ("spaghetti, cooked (spaghetti)", 100, 180), ("pasta, rigatoni (pasta rigatoni)", 100, 180),
    ("mozzarella cheese (mozzarella)", 220, 310), ("tomato sauce (sugo di pomodoro)", 20, 110),
    ("olive oil (olio d'oliva)", 850, 900), ("parmesan cheese, grated (parmigiano grattugiato)", 380, 440),
    ("rice, white, cooked (riso)", 95, 160), ("chicken breast, grilled (petto di pollo alla griglia)", 100, 200),
    ("lettuce, raw (insalata verde)", 10, 25), ("french fries (patatine fritte)", 180, 330),
    ("pizza margherita (pizza margherita)", 200, 280), ("apple, raw (mela)", 40, 65),
    ("bread, white (pane)", 230, 290), ("egg, fried (uovo fritto)", 170, 240),
    ("salmon, cooked (salmone)", 140, 240), ("banana, raw (banana)", 70, 100),
    ("yogurt, plain (yogurt bianco)", 40, 100), ("beef steak, grilled (bistecca)", 130, 300),
    ("zucchini, grilled (zucchine grigliate)", 15, 90), ("croissant (cornetto)", 350, 450),
    ("espresso coffee (caffè espresso)", 0, 20), ("ham, cured (prosciutto crudo)", 150, 300),
    ("tiramisu (tiramisù)", 250, 400), ("lentils, cooked (lenticchie)", 80, 130),
    ("lasagna with meat sauce (lasagna)", 120, 220), ("doughnut with icing (ciambella glassata)", 350, 470),
    ("vegetable soup (zuppa di verdure)", 15, 80), ("hamburger with cheese (hamburger completo)", 200, 300),
    # come gli inserimenti a mano nell'app: solo il nome italiano
    ("mela", 40, 65), ("banana", 70, 100), ("riso bianco", 95, 160), ("coca cola", 35, 50), ("birra", 30, 50),
    ("latte intero", 55, 70), ("cappuccino", 25, 80), ("cornetto", 350, 450), ("biscotti", 400, 500),
    ("pane", 230, 290), ("pasta al pomodoro", 90, 170), ("petto di pollo", 100, 200),
    ("salmone al forno", 150, 280), ("patate arrosto", 90, 180), ("gelato", 150, 260),
    ("yogurt bianco", 40, 100), ("uovo sodo", 120, 160), ("insalata mista", 10, 40), ("arancia", 30, 55),
    ("succo d'arancia", 30, 55), ("vino rosso", 60, 90), ("caffè", 0, 20), ("tonno in scatola", 100, 220),
    ("prosciutto cotto", 100, 230), ("pizza margherita", 200, 280), ("lasagna", 120, 220),
    ("fette biscottate", 380, 420), ("marmellata", 150, 280), ("lenticchie", 80, 130), ("fagioli", 70, 150),
    ("ceci", 100, 180), ("olio d'oliva", 850, 900), ("zucchero", 380, 400), ("parmigiano", 380, 440),
    ("mozzarella", 220, 310), ("burro", 700, 760),
]


def avvia():
    main.stato_app["embedding"] = main.carica_embedding()
    main.stato_app["pool"] = ConnectionPool(main.DATABASE_URL, min_size=1, max_size=2,
                                            kwargs={"row_factory": dict_row})
    risultati = main.cerca_simili([c[0] for c in CASI], 1)
    errori = 0
    for (q, lo, hi), r in zip(CASI, risultati):
        v = r[0] if r else None
        kcal = v["per_100g"]["kcal"] if v else None
        ok = kcal is not None and lo <= kcal <= hi
        errori += not ok
        nome = f"[{v['fonte']}] {v['nome']}" if v else "nessun risultato"
        print(f"{'OK ' if ok else 'NO!'} {q[:44]:44} -> {nome[:58]:58} {kcal} kcal (atteso {lo}-{hi})")
    print(f"\n{len(CASI) - errori}/{len(CASI)} corretti")


if __name__ == "__main__":
    avvia()
