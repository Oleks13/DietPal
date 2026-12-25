"""Test esteso della ricerca alimenti (16/12/2026): circa 300 richieste come le fa l'app, con le kcal per
100 g attese (intervalli larghi, valori tipici delle tabelle CREA e USDA). Va eseguito dopo ogni modifica a
api\\ricerca.py, insieme a prova_ricerca.py.

Uso (dalla cartella api, con il database acceso):  .venv\\Scripts\\python.exe ..\\Altro\\benchmark\\prova_ricerca_estesa.py
Con -v stampa anche le richieste giuste.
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
MANUALI = [  # come gli inserimenti a mano nell'app: solo il nome italiano
    # frutta
    ("pera", 30, 65), ("pesca", 25, 50), ("albicocca", 25, 55), ("ciliegie", 35, 70), ("fragole", 20, 40),
    ("uva", 55, 80), ("kiwi", 40, 65), ("ananas", 35, 60), ("mandarino", 35, 80), ("limone", 10, 35),
    ("anguria", 15, 35), ("melone", 25, 45), ("prugne", 35, 55), ("fichi", 40, 80), ("mango", 50, 70),
    ("avocado", 140, 240), ("mirtilli", 25, 60), ("lamponi", 30, 55), ("pompelmo", 25, 45), ("cachi", 55, 80),
    # verdura
    ("pomodoro", 12, 25), ("carota", 25, 45), ("zucchine", 10, 25), ("melanzane", 15, 30), ("peperoni", 15, 35),
    ("spinaci", 15, 35), ("broccoli", 20, 45), ("cavolfiore", 20, 35), ("finocchio", 9, 35), ("cetriolo", 10, 20),
    ("lattuga", 10, 25), ("rucola", 20, 30), ("cipolla", 25, 45), ("aglio", 40, 150), ("funghi", 15, 35),
    ("zucca", 15, 40), ("carciofi", 20, 50), ("asparagi", 15, 35), ("piselli", 50, 90), ("fagiolini", 15, 40),
    ("patate lesse", 60, 95), ("patate al forno", 85, 180), ("patatine fritte", 180, 330), ("mais dolce", 60, 110),
    ("pannocchia", 60, 130), ("mais grigliato", 60, 140), ("insalata", 10, 30), ("verdure grigliate", 20, 110),
    # cereali e derivati
    ("pasta", 100, 180), ("spaghetti", 100, 180), ("penne integrali", 100, 190), ("riso basmati", 95, 160),
    ("riso integrale", 95, 160), ("pane integrale", 220, 280), ("pane", 230, 290), ("grissini", 380, 450),
    ("crackers", 380, 480), ("fette biscottate", 380, 420), ("cornflakes", 350, 400), ("muesli", 340, 420),
    ("fiocchi d'avena", 350, 400), ("farro", 100, 185), ("orzo", 100, 170), ("quinoa", 100, 160),
    ("couscous", 100, 190), ("polenta", 60, 120), ("piadina", 250, 340), ("focaccia", 240, 340),
    ("toast", 230, 350), ("gnocchi di patate", 120, 190), ("tortellini", 140, 320), ("lasagna", 120, 220),
    # carne, pesce, uova
    ("petto di pollo", 100, 200), ("cosce di pollo", 150, 250), ("pollo arrosto", 150, 250), ("tacchino", 100, 190),
    ("bistecca di manzo", 130, 300), ("carne macinata", 150, 300), ("fettina di vitello", 100, 250),
    ("braciola di maiale", 150, 300), ("salsiccia", 230, 380), ("hamburger di manzo", 180, 300),
    ("prosciutto crudo", 150, 300), ("prosciutto cotto", 100, 230), ("bresaola", 140, 190), ("salame", 330, 450),
    ("mortadella", 280, 340), ("speck", 250, 350), ("pancetta", 250, 650), ("wurstel", 230, 320),
    ("salmone affumicato", 110, 220), ("tonno fresco", 100, 180), ("merluzzo", 60, 120), ("orata", 80, 160),
    ("gamberi", 70, 130), ("calamari", 70, 180), ("cozze", 60, 180), ("sgombro", 150, 280), ("sardine", 120, 230),
    ("uova", 120, 160), ("uovo fritto", 170, 240), ("frittata", 150, 230), ("uovo strapazzato", 140, 220),
    # latticini
    ("latte parzialmente scremato", 40, 52), ("latte scremato", 30, 40), ("yogurt greco", 45, 130),
    ("yogurt alla frutta", 70, 110), ("ricotta", 120, 180), ("mozzarella di bufala", 240, 300),
    ("grana padano", 360, 420), ("pecorino", 360, 420), ("gorgonzola", 300, 370), ("stracchino", 250, 320),
    ("burrata", 220, 330), ("formaggio spalmabile", 150, 350), ("panna da cucina", 150, 350), ("scamorza", 270, 360),
    # legumi e frutta secca
    ("fagioli borlotti", 70, 150), ("ceci in scatola", 100, 150), ("lenticchie secche", 290, 360),
    ("hummus", 150, 280), ("mandorle", 550, 640), ("noci", 580, 700), ("nocciole", 600, 700),
    ("arachidi", 550, 620), ("pistacchi", 550, 640), ("burro di arachidi", 560, 640), ("semi di chia", 450, 520),
    # condimenti
    ("olio extravergine", 850, 900), ("maionese", 600, 720), ("ketchup", 90, 130), ("pesto", 250, 600),
    ("sugo al pomodoro", 30, 110), ("ragù", 100, 220), ("aceto balsamico", 80, 160), ("miele", 290, 320),
    ("nutella", 520, 560), ("marmellata", 150, 280), ("zucchero", 380, 400),
    # dolci
    ("biscotti al cioccolato", 440, 520), ("croissant", 350, 450), ("brioche", 350, 450), ("torta al cioccolato", 300, 450),
    ("crostata", 290, 460), ("tiramisù", 250, 400), ("gelato al cioccolato", 150, 260),
    ("cioccolato fondente", 500, 600), ("cioccolato al latte", 500, 580), ("panettone", 320, 420), ("pandoro", 330, 430),
    ("cannoli", 300, 400), ("babà", 250, 340), ("budino al cioccolato", 110, 160), ("ciambella", 350, 470),
    ("muffin", 330, 450), ("brownie", 380, 470), ("cheesecake", 300, 420), ("torta di mele", 200, 320),
    # piatti
    ("pasta al pesto", 150, 260), ("pasta alla carbonara", 200, 300), ("pasta all'amatriciana", 180, 280),
    ("pasta al ragù", 120, 200), ("risotto", 120, 220), ("pizza margherita", 200, 280), ("pizza", 200, 300),
    ("parmigiana di melanzane", 150, 260), ("minestrone", 30, 80), ("pasta e fagioli", 90, 160),
    ("zuppa di legumi", 40, 120), ("insalata di riso", 120, 220),
    ("cotoletta alla milanese", 220, 330), ("polpette", 180, 280), ("arrosto di vitello", 120, 220),
    ("spezzatino", 100, 200), ("sushi", 85, 200), ("kebab", 200, 300), ("hamburger con patatine", 200, 300),
    ("panino al prosciutto", 220, 300), ("tramezzino", 220, 300), ("toast prosciutto e formaggio", 250, 350),
    ("piadina con prosciutto e formaggio", 270, 340), ("lasagne al forno", 120, 220),
    # bevande
    ("acqua", 0, 1), ("coca cola zero", 0, 5), ("succo di frutta", 40, 60), ("spremuta d'arancia", 30, 55),
    ("tè freddo", 20, 50), ("caffè con latte", 20, 60), ("latte di soia", 30, 55), ("birra analcolica", 15, 40),
    ("vino bianco", 60, 90), ("prosecco", 60, 90), ("cioccolata calda", 70, 130),
    ("frullato di frutta", 40, 90), ("energy drink", 0, 50), ("spremuta di pompelmo", 25, 45),
]

FOTO = [  # come le manda il riconoscimento foto: "nome_en (nome)"
    ("Corn on the cob, grilled (Mais grigliato)", 60, 140), ("Corn, grilled (Mais grigliato)", 60, 140),
    ("Corn on the cob, with butter (pannocchie con burro)", 80, 160), ("Corn, sweet, boiled (mais lesso)", 60, 120),
    ("Pumpkin, roasted (zucca al forno)", 20, 80), ("Zucchini, grilled (zucchine grigliate)", 15, 90),
    ("Eggplant, grilled (melanzane grigliate)", 20, 120), ("Peppers, roasted (peperoni arrosto)", 20, 80),
    ("Mushrooms, sauteed (funghi trifolati)", 25, 120), ("Spinach, cooked (spinaci cotti)", 20, 60),
    ("Broccoli, steamed (broccoli al vapore)", 25, 80), ("Potatoes, mashed (purè di patate)", 80, 130),
    ("Potatoes, fried (patate fritte)", 180, 330), ("Salad, mixed green (insalata mista)", 10, 40),
    ("Rice, white, cooked (riso bianco)", 95, 160), ("Rice, fried (riso fritto)", 150, 220),
    ("Rice salad, with tuna (insalata di riso)", 120, 220), ("Risotto, mushroom (risotto ai funghi)", 100, 200),
    ("Pasta, with tomato sauce (pasta al pomodoro)", 90, 170), ("Pasta, carbonara (spaghetti alla carbonara)", 200, 300),
    ("Pasta, with cream sauce (pasta alla panna)", 140, 220), ("Pasta, pesto (trofie al pesto)", 150, 260),
    ("Pasta, with clams (spaghetti alle vongole)", 120, 200), ("Pasta, baked, with tomato sauce and cheese (pasta al forno)", 110, 220),
    ("Pasta salad (insalata di pasta)", 120, 220), ("Gnocchi, with tomato sauce (gnocchi al pomodoro)", 90, 160),
    ("Lasagna, meat sauce (lasagna al ragù)", 120, 220), ("Ravioli, cheese-filled, with butter (ravioli burro e salvia)", 180, 300),
    ("Pizza, margherita (pizza margherita)", 200, 280), ("Pizza, vegetable (pizza alle verdure)", 180, 260),
    ("Pizza, pepperoni (pizza al salame piccante)", 230, 320), ("Pizza slice, cheese (trancio di pizza)", 220, 300),
    ("Focaccia, plain (focaccia)", 240, 340), ("Sandwich, ham and cheese (panino prosciutto e formaggio)", 200, 320),
    ("Sandwich, with mozzarella and tomato (panino caprese)", 200, 300), ("Hamburger (hamburger)", 220, 300),
    ("Cheeseburger (cheeseburger)", 230, 310), ("Hot dog (hot dog)", 230, 320), ("Kebab, in pita (kebab)", 180, 300),
    ("Chicken breast, grilled (petto di pollo alla griglia)", 100, 200), ("Chicken, fried (pollo fritto)", 220, 320),
    ("Chicken nuggets (crocchette di pollo)", 220, 320), ("Beef steak, grilled (bistecca)", 130, 300),
    ("Meatballs, with tomato sauce (polpette al sugo)", 120, 230), ("Pork chop, grilled (braciola di maiale)", 150, 300),
    ("Sausage, grilled (salsiccia alla griglia)", 230, 380), ("Veal cutlet, breaded (cotoletta)", 200, 330),
    ("Salmon, grilled (salmone alla griglia)", 150, 280), ("Fish, fried (pesce fritto)", 180, 300),
    ("Shrimp, fried (gamberi fritti)", 200, 300), ("Squid, fried (calamari fritti)", 160, 280),
    ("Mussels, cooked (cozze)", 80, 180), ("Snails, cooked (lumache)", 60, 170), ("Tuna, canned (tonno in scatola)", 100, 220),
    ("Sushi, salmon (sushi al salmone)", 85, 200), ("Egg, boiled (uovo sodo)", 120, 160), ("Omelet (frittata)", 150, 230),
    ("Soup, vegetable (zuppa di verdure)", 15, 80), ("Soup, bean (zuppa di fagioli)", 50, 140),
    ("Soup, lentil (zuppa di lenticchie)", 50, 140), ("Soup, chicken noodle (brodo di pollo con pastina)", 25, 80),
    ("Ramen, with pork and egg (ramen)", 90, 160), ("Dumplings, meat-filled (ravioli cinesi)", 110, 260),
    ("Couscous, with vegetables (cous cous con verdure)", 90, 190), ("Paella (paella)", 120, 200),
    ("Curry, chicken, with rice (pollo al curry con riso)", 110, 200), ("Tacos, beef (tacos)", 180, 260),
    ("Burrito, bean (burrito)", 150, 240), ("French fries (patatine fritte)", 180, 330),
    ("Cheesecake, with raspberries (cheesecake ai lamponi)", 280, 420), ("Tiramisu (tiramisù)", 250, 400),
    ("Cake, chocolate (torta al cioccolato)", 300, 450), ("Cake, sponge (pan di spagna)", 260, 320),
    ("Doughnut, glazed (ciambella glassata)", 350, 470), ("Croissant (cornetto)", 350, 450),
    ("Cookies, chocolate chip (biscotti con gocce di cioccolato)", 440, 520), ("Cream puff, custard filled (bignè alla crema)", 220, 340),
    ("Pastry, cannoli with ricotta (cannoli)", 280, 400), ("Pudding, chocolate (budino al cioccolato)", 110, 160),
    ("Ice cream, vanilla (gelato alla vaniglia)", 150, 260), ("Pancakes (pancake)", 200, 300),
    ("Waffle (waffle)", 250, 320), ("Muffin, blueberry (muffin ai mirtilli)", 300, 420), ("Brownie (brownie)", 380, 470),
    ("Pizza, with chocolate hazelnut spread (pizza alla nutella)", 200, 420), ("Fried dough balls, with honey (struffoli)", 300, 480),
    ("Apple, raw (mela)", 40, 65), ("Banana (banana)", 70, 100), ("Orange (arancia)", 30, 55),
    ("Strawberries (fragole)", 20, 40), ("Yogurt, with fruit (yogurt alla frutta)", 70, 110),
    ("Butter (burro)", 700, 760), ("Olive oil (olio d'oliva)", 850, 900), ("Bread, toasted (pane tostato)", 250, 330),
    ("Cappuccino (cappuccino)", 25, 80), ("Orange juice (succo d'arancia)", 30, 55), ("Beer (birra)", 30, 50),
    ("Wine, red (vino rosso)", 60, 90), ("Cola (coca cola)", 35, 50), ("Coffee, espresso (caffè espresso)", 0, 20),
]

CASI = MANUALI + FOTO


def avvia(verboso: bool):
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
        if verboso or not ok:
            nome = f"[{v['fonte']}] {v['nome']}" if v else "-"
            print(f"{'OK ' if ok else 'NO '} {q[:58]:58} -> {nome[:60]:60} {kcal} kcal (atteso {lo}-{hi})")
    print(f"\n{len(CASI) - errori}/{len(CASI)} corretti")
    return errori


if __name__ == "__main__":
    sys.exit(1 if avvia("-v" in sys.argv) else 0)
