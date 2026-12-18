"""Riordino dei risultati della ricerca alimenti (vettori pgvector + parole).

La somiglianza degli embedding da sola a volte preferisce varianti ("Spaghetti, spinach" per
"spaghetti, cooked"), sostituti ("Cheese substitute, mozzarella") o parole simili ("Miele" per "mela").
Qui si prendono i candidati e si corregge il punteggio con regole semplici sulle parole.

Tutte le parole (richiesta, voci della banca dati e liste qui sotto) passano da radice(), che unisce
singolare e plurale in italiano e in inglese: mela/mele -> "mel", apple/apples -> "appl",
patata/patate/potatoes -> "patat"/"potat", zucchine/zucchini -> "zucchin".
"""

import re

# parole da non accorciare: "pasta" non deve diventare come "paste", "pane" come "pan",
# "parmigiano" (formaggio) come "parmigiana" (piatto)
NON_TRONCARE = {"pasta", "pane", "parmigiano", "parmigiana"}


def radice(p: str) -> str:
    if p in NON_TRONCARE:
        return p
    if len(p) > 4 and p.endswith("es") and not p.endswith("ses"):
        p = p[:-2]
    elif len(p) > 3 and p.endswith("s") and not p.endswith("ss"):
        p = p[:-1]
    if len(p) >= 4 and p[-1] in "aeio":
        p = p[:-1]
        # plurali italiani: arancia/arance, formaggio/formaggi -> "aranc", "formagg";
        # fungo/funghi, pesca/pesche -> "fung", "pesc"
        if len(p) > 4 and p[-2:] in ("ci", "gi"):
            p = p[:-1]
        elif p[-2:] in ("ch", "gh"):
            p = p[:-1]
    return p


def _r(parole: str) -> set[str]:
    return {radice(p) for p in parole.split()}


PAROLE_VUOTE = _r(
    "and or with the of in a an to for from nfs ns type tipo "
    "di e con al alla alle allo ai il la le lo i gli per da del della dei delle un una "
    "as ingredient made prepared fat added salt without not further specified "
    # parole descrittive tipiche delle banche dati che non cambiano l'alimento
    "include includes skin drained enriched unenriched regular commercial solid liquid edible portion whole "
    "fresh plain all variety varieties style ready parte edibile fresco fresca freschi fresche "
    "crust thin thick medium restaurant fast food school cafeteria homemade recipe store bought meal dinner "
    "meatless semola durum wheat flour distilled bevanda bevande drink beverage "
    "dop igp stg pdo pgi"
)
FORMATI_PASTA = _r("spaghetti rigatoni penne fusilli linguine tagliatelle maccheroni macaroni farfalle bucatini "
                   "tortiglioni paccheri orecchiette trofie mezze maniche pennette vermicelli fettuccine "
                   "ditalini conchiglie")
SINONIMI_COTTO = _r("cooked boiled grilled roasted baked fried steamed sauteed broiled "
                    "cotto cotta cotti cotte bollito bollita bolliti bollite lessato lessata lessati lessate "
                    "grigliato grigliata grigliati grigliate arrosto forno fritto fritta fritti fritte vapore "
                    "umido padella")
# "grain": chicchi secchi (es. CREA "Mais" = "Sweet corn, grain", 357 kcal), da non scegliere per le pannocchie
SINONIMI_CRUDO = _r("raw dry uncooked crudo cruda crudi crude secco secca secchi secche grain")
METODI_COTTURA = {  # "bollito" non c'è: è il modo standard in cui le banche dati indicano "cotto"
    **{radice(p): "griglia" for p in "grilled broiled grigliato grigliata grigliati grigliate".split()},
    **{radice(p): "frittura" for p in "fried fritto fritta fritti fritte breaded impanato impanata impanati "
                                      "impanate panato panata cotoletta cotolette milanese".split()},
    **{radice(p): "forno" for p in "baked roasted forno arrosto".split()},
    **{radice(p): "vapore" for p in "steamed vapore".split()},
    **{radice(p): "padella" for p in "padella sauteed".split()},  # in padella non è fritto
}
DA_EVITARE = _r("substitute imitation baby babyfood infant toddler formula replacement dietetic sostituto "
                "yeast lievito goose oca duck anatra")  # uova: di gallina, se non si dice altro
ALCOLICI = _r("whiskey whisky rum vodka brandy gin liqueur liquore cocktail alcolica alcolico alcohol "
              "alcoholic wine vino beer birra")
LAVORAZIONI = _r("pickled canned frozen dehydrated dried powder powdered concentrate sweetened "
                 "sottaceto scatola surgelato surgelata surgelati liofilizzato polvere essiccato essiccata "
                 "essiccati essiccate disidratato disidratata disidratati disidratate sciroppato sciroppata "
                 "smoked affumicato affumicata affumicati affumicate brine salamoia mix puffed soffiato soffiati "
                 "confezionato confezionata industriale industriali caramellato caramellata caramellati caramellate candied "
                 "candito candita canditi")  # gelato o dolce confezionato: solo se richiesto
# farine e amidi: "Mais, amido", "Farina di mais" non sono "mais grigliato" (vedi RE_FARINA)
PENALITA_INGREDIENTE = 0.08
# "Cheese as ingredient in sandwiches" è solo il formaggio del panino, non il panino
RE_COME_INGREDIENTE = re.compile(r"\bas ingredient\b", re.IGNORECASE)
# "flour" è in PAROLE_VUOTE: farine e amidi si riconoscono dal testo ("Rice flour" non è "riso bianco")
RE_FARINA = re.compile(r"\b(flours?|starch|farin[ae]|amid[oi]|fecola)\b", re.IGNORECASE)
# categorie CREA di piatti pronti: per una richiesta di un ingrediente valgono come un piatto
# ("gamberi" non è "Nuvole di gamberi", "mandorle" non è "Pollo alle mandorle")
CATEGORIE_PIATTI = {"Ricette Italiane", "Alimenti Etnici", "Fast-food a base di carne"}
PENALITA_COME_INGREDIENTE = 0.08
# frattaglie: "pollo fritto" non è "Cuore di pollo", "salsiccia" non è "Salsiccia di fegato"
FRATTAGLIE = _r("heart cuore liver fegato kidney rognone rognoni gizzard ventriglio giblets trippa tripe "
                "tongue lingua milza spleen brain cervello polmone lung")
# la sola pelle ("Chicken skin", "Chicken, skin (drumsticks and thighs)") vale come una frattaglia
RE_SOLO_PELLE = re.compile(r"^(\w+,?\s+)?(skin|pelle)\b", re.IGNORECASE)
RE_PREPARATO = re.compile(r"\b(made|prepared|cooked) with\b[^,]*", re.IGNORECASE)
PENALITA_FRATTAGLIE = 0.08
# una voce "al pomodoro" solo se la richiesta parla di pomodoro o di un sugo rosso ("pasta al formaggio" non è
# "Pasta with tomato-based sauce and cheese")
POMODORO = _r("tomato tomatoes pomodoro pomodori")
SUGHI_ROSSI = _r("tomato tomatoes pomodoro pomodori sugo sughi ragù ragu marinara bolognese amatriciana arrabbiata "
                "puttanesca pizza ketchup")
PENALITA_POMODORO = 0.04
# condimenti e salse come piatto principale della voce: "Insalata Caesar" non è "Salad dressing, caesar" (542 kcal)
CONDIMENTI = _r("dressing dressings condimento condimenti sauce salsa sugo gravy vinaigrette")
PENALITA_CONDIMENTO = 0.08
# ingredienti molto calorici presenti nella voce ma non nella richiesta ("Insalata mista con pollo" non è
# "Macaroni or pasta salad with chicken")
CALORICI = _r("pasta macaroni noodles rice riso potato potatoes patate cheese formaggio cream panna")
PENALITA_CALORICO = 0.04
BONUS_METODO = 0.03      # stesso modo di cottura della richiesta (fritto con fritto, alla griglia con griglia)
# una voce "bevanda" ("Corn beverage") si sceglie solo se la richiesta parla di qualcosa da bere
# (queste parole sono in PAROLE_VUOTE, quindi si cercano nel testo originale)
RE_BEVANDA = re.compile(r"\b(beverages?|drinks?|bevand[ae])\b", re.IGNORECASE)
DA_BERE = _r("beverage drink bevanda bevande juice succo spremuta latte milk coffee caffè caffe espresso cappuccino "
             "tea tè tisana infuso cola soda aranciata gassata frullato smoothie shake frappè cioccolata "
             "wine vino beer birra")
PENALITA_BEVANDA = 0.05
# un olio si sceglie solo se lo si chiede: "Mais grigliato" non è "Olio di mais" (899 kcal)
OLI = _r("oil oils olio oli")
PENALITA_OLIO = 0.12
# richiesta di un cibo cotto e voce secca/cruda molto calorica (riso o pasta crudi, chicchi secchi, legumi
# secchi, farine): quasi sempre è la voce sbagliata, quindi oltre a PENALITA_COTTURA si toglie ancora questo
PENALITA_SECCO = 0.08
KCAL_SECCO = 250
# cibi che di solito si mangiano cotti: senza indicazioni si preferisce la voce cotta
DI_SOLITO_COTTI = _r("rice riso pasta lentil lenticchie bean fagioli chickpea ceci pea piselli farro orzo barley "
                     "quinoa couscous polenta potato patate chicken pollo beef manzo pork maiale turkey tacchino "
                     "veal vitello salmon salmone fish pesce egg uovo uova corn mais calamari calamaro squid "
                     "gamberi gambero shrimp polpo octopus")
SINONIMI = {radice(a): radice(b) for a, b in [
    ("donut", "doughnut"), ("burger", "hamburger"), ("cheeseburger", "hamburger"), ("frosting", "icing"),
    ("coke", "cola"), ("tiramisù", "tiramisu"),
    # italiano -> inglese per cibi comuni che CREA non ha come bevanda o piatto pronto
    ("caffè", "coffee"), ("caffe", "coffee"), ("tè", "tea"), ("parmigiano", "parmesan"),
]}
# Traduzione delle richieste scritte solo in italiano (inserimenti a mano nell'app): le voci USDA hanno solo il
# nome inglese, quindi "budino al cioccolato" diventa "pudding chocolate (budino al cioccolato)", come le
# richieste del riconoscimento foto. Prima le frasi intere, poi le singole parole; le parole sconosciute restano.
TRADUZIONI_FRASI = {
    "coca cola zero": "cola diet", "coca cola light": "cola diet", "coca zero": "cola diet",
    "tè freddo": "tea iced", "te freddo": "tea iced", "the freddo": "tea iced",
    "patatine fritte": "french fries", "patate fritte": "french fries",
    "insalata caprese": "tomato mozzarella", "pan di spagna": "cake sponge", "zuppa di legumi": "soup bean",
    "uovo fritto": "egg fried", "uova fritte": "egg fried", "uovo all'occhio di bue": "egg fried",
    "uovo strapazzato": "egg scrambled", "uova strapazzate": "egg scrambled", "uovo sodo": "egg boiled",
    "uova sode": "egg boiled", "frutti di mare": "seafood", "frutta secca": "nuts mixed",
    "succo d'arancia": "orange juice", "spremuta d'arancia": "orange juice", "succo di frutta": "fruit juice",
    "macedonia": "fruit salad", "burro di arachidi": "peanut butter", "latte di soia": "soy milk",
    "latte di mandorla": "almond milk", "panna cotta": "pudding cream", "cotoletta alla milanese": "cutlet breaded fillet",
    "carne macinata": "beef ground", "macinato": "beef ground", "cioccolata calda": "hot chocolate cocoa",
    "hot dog": "hot dog", "pane tostato": "bread toasted", "fette biscottate": "rusk toast",
    "toast": "sandwich grilled ham cheese", "toast prosciutto e formaggio": "sandwich grilled ham cheese",
    "insalata": "salad green lettuce", "insalata verde": "salad green lettuce", "insalata mista": "salad green mixed",
}
TRADUZIONI_PAROLE = {
    # frutta e verdura
    "anguria": "watermelon", "cocomero": "watermelon", "cachi": "persimmon", "kaki": "persimmon",
    "pannocchia": "corn cob", "pannocchie": "corn cob", "mais": "corn", "mela": "apple", "mele": "apple",
    "pera": "pear", "pere": "pear", "pesca": "peach", "pesche": "peach", "fragole": "strawberries",
    "uva": "grapes", "arancia": "orange", "arance": "orange", "mandarino": "tangerine", "mandarini": "tangerine",
    "limone": "lemon", "prugne": "plums", "fichi": "figs", "mirtilli": "blueberries", "lamponi": "raspberries",
    "pomodoro": "tomato", "pomodori": "tomato", "patate": "potatoes", "patata": "potato", "cipolla": "onion",
    "funghi": "mushrooms", "spinaci": "spinach", "carota": "carrot", "carote": "carrot", "melanzane": "eggplant",
    "peperoni": "peppers", "verdure": "vegetables", "verdura": "vegetables", "insalata": "salad",
    "zucca": "pumpkin", "piselli": "peas", "fagiolini": "green beans", "ceci": "chickpeas",
    "lenticchie": "lentils", "fagioli": "beans", "legumi": "beans", "noci": "walnuts", "mandorle": "almonds",
    "nocciole": "hazelnuts", "arachidi": "peanuts", "frutta": "fruit", "dolce": "sweet",
    "misto": "mixed", "mista": "mixed", "misti": "mixed", "miste": "mixed",
    # carne, pesce, uova, latticini
    "pollo": "chicken", "manzo": "beef", "maiale": "pork", "vitello": "veal", "tacchino": "turkey",
    "salsiccia": "sausage", "salsicce": "sausage", "polpette": "meatballs", "polpetta": "meatballs",
    "cotoletta": "cutlet breaded fillet", "bistecca": "steak", "coscia": "thigh", "cosce": "thigh",
    "sovracoscia": "thigh", "fuso": "drumstick", "fusi": "drumstick", "ali": "wings", "alette": "wings",
    "macinata": "ground", "fettina": "cutlet", "fettine": "cutlet", "carne": "meat", "pesce": "fish", "gamberi": "shrimp",
    "calamari": "squid", "uovo": "egg", "uova": "egg", "latte": "milk", "formaggio": "cheese",
    "prosciutto": "ham", "burrata": "mozzarella", "panna": "cream", "yogurt": "yogurt",
    # cereali, dolci, piatti
    "riso": "rice", "pane": "bread", "panino": "sandwich", "piadina": "tortilla flour",
    "zuppa": "soup", "minestra": "soup", "brodo": "broth", "budino": "pudding", "gelato": "ice cream",
    "cioccolato": "chocolate", "biscotti": "cookies", "biscotto": "cookie", "torta": "cake",
    "crostata": "pie", "ciambella": "doughnut", "ciambelle": "doughnut", "cornetto": "croissant",
    "babà": "baba", "frittata": "omelet", "nutella": "chocolate hazelnut spread",
    # cottura
    "fritto": "fried", "fritta": "fried", "fritti": "fried", "fritte": "fried", "grigliato": "grilled",
    "grigliata": "grilled", "grigliati": "grilled", "grigliate": "grilled", "arrosto": "roasted",
    "lesso": "boiled", "lessa": "boiled", "lessi": "boiled", "lesse": "boiled", "forno": "baked",
    "vapore": "steamed", "crudo": "raw", "cruda": "raw",
    # bevande
    "vino": "wine", "bianco": "white", "rosso": "red", "birra": "beer", "analcolica": "nonalcoholic",
    "acqua": "water", "succo": "juice", "spremuta": "juice", "prosecco": "wine white", "spumante": "wine white",
    "zucchero": "sugar", "miele": "honey", "burro": "butter", "olio": "oil",
}


def espandi(testo: str) -> str:
    """Richiesta solo in italiano -> "traduzione inglese (richiesta)"; le altre restano come sono."""
    if not testo or "(" in testo:
        return testo
    minuscolo = testo.lower().strip()
    if minuscolo in TRADUZIONI_FRASI:
        return f"{TRADUZIONI_FRASI[minuscolo]} ({testo})"
    tradotte, trovate = [], False
    for p in re.findall(r"[a-zàèéìòóù']+", minuscolo):
        if p in TRADUZIONI_PAROLE:
            tradotte.append(TRADUZIONI_PAROLE[p])
            trovate = True
        elif radice(p) not in PAROLE_VUOTE:
            tradotte.append(p)
    return f"{' '.join(tradotte)} ({testo})" if trovate else testo


# tipi di piatto: se la richiesta ne contiene uno, la voce scelta deve contenerlo
# (una "zuppa di cavolo" non è "carote cotte", una "pizza ai funghi" non è "funghi fritti")
PIATTI = _r("soup zuppa minestra minestrone vellutata pizza sandwich panino hamburger cake torta pie crostata "
            "salad insalata stew stufato pasta lasagna lasagne risotto doughnut ciambella cookie biscotto "
            "pudding budino ice gelato pancake waffle croissant cornetto omelet frittata taco burrito sushi "
            "tiramisu focaccia piadina muffin brownie")

PESO_PAROLE = 0.15       # bonus per la quota di parole del cibo della richiesta presenti nella voce
PESO_EXTRA = 0.02        # penalità per ogni parola della voce che non c'è nella richiesta (max 8)
PESO_TESTA = 0.06        # il piatto principale coincide (es. "pizza ..." con "Pizza, cheese")
PESO_TESTA_EXTRA = 0.025
PESO_TESTA_COMPLETA = 0.04  # tutte le parole del cibo principale (prima della virgola) sono nella voce
PENALITA_PIATTO = 0.07   # la richiesta è un tipo di piatto (zuppa, pizza...) e la voce no
PENALITA_PIATTO_EXTRA = 0.05  # il contrario: la richiesta è un ingrediente e la voce un piatto
PENALITA_EVITARE = 0.08
PENALITA_ALCOL = 0.06
PENALITA_COTTURA = 0.07
BONUS_COTTO = 0.03     # la richiesta è un cibo cotto e anche la voce lo è ("Calamari, fried" per "calamari fritti")
PENALITA_METODO = 0.03   # es. richiesta "grigliato" (o nessun metodo), voce "fritto"
PENALITA_LAVORAZIONE = 0.03
PENALITA_MARCHIO = 0.03
BONUS_FONTE = {"crea": 0.01, "usda_foundation": 0.005, "usda_sr": 0.0, "usda_fndds": 0.0}


def parole(testo: str) -> set[str]:
    out = set()
    for p in re.findall(r"[a-zàèéìòóù]+", (testo or "").lower()):
        p = radice(p)
        if len(p) < 2 or p in PAROLE_VUOTE:
            continue
        out.add(SINONIMI.get(p, p))
    return out


def parole_normalizzate(testo: str) -> set[str]:
    """Come parole(), ma ogni modo di cottura diventa "cooked", ogni "crudo" diventa "raw"
    e i formati di pasta diventano "pasta"."""
    out = set()
    for p in parole(testo):
        if p in SINONIMI_COTTO:
            out.add("cooked")
        elif p in SINONIMI_CRUDO:
            out.add("raw")
        elif p in FORMATI_PASTA:
            out.add("pasta")  # spaghetti, penne, rigatoni... hanno gli stessi valori della pasta
        else:
            out.add(p)
    return out


def metodi(testo: str) -> set[str]:
    return {METODI_COTTURA[p] for p in parole(testo) if p in METODI_COTTURA}


def testa(testo: str) -> set[str]:
    """Parole del 'piatto principale': il testo prima della prima virgola o di 'with'/'con'
    (es. 'pizza with mushrooms, olives' -> {pizza}; 'Cheese, mozzarella' -> {cheese})."""
    primo = re.split(r",|\(|\bwith\b|\bcon\b|\bal\b|\balla\b|\bai\b|\balle\b", (testo or "").lower())[0]
    return parole_normalizzate(primo) - {"cooked", "raw"}


def modelli_parole(richiesta: str) -> list[str]:
    """Modelli ILIKE per la ricerca per parole: le radici delle parole significative
    (es. 'mela' -> '%mel%', che trova anche 'Mele')."""
    tutte = parole_normalizzate(richiesta) - {"cooked", "raw"}
    utili = sorted(p for p in tutte if len(p) >= 3)
    if "cooked" in parole_normalizzate(richiesta):
        # così tra i candidati entrano anche le voci cotte con nomi lunghi ("Corn, cooked, from restaurant")
        utili += ["cooked", "cott"] + sorted(p for p in parole(richiesta) if p in SINONIMI_COTTO and len(p) >= 4)
    return [f"%{p}%" for p in utili] or [""]  # "" non corrisponde a nessun nome


def ha_marchio(nome: str) -> bool:
    # SR Legacy scrive i marchi in maiuscolo (es. "KELLOGG'S", "DENNY'S")
    return bool(re.search(r"\b[A-Z][A-Z'&]{3,}\b", nome or ""))


def punteggio(richiesta: str, voce: dict) -> float:
    q = parole_normalizzate(richiesta)
    c = parole_normalizzate(f"{voce['nome']} {voce.get('nome_en') or ''}")
    p = float(voce["somiglianza"])
    # parole del cibo in comune (lo stato di cottura è gestito a parte)
    q_cibo = q - {"cooked", "raw"}
    # "made with water" dice come è preparato, non che cosa è: "acqua" non è "Horchata, made with water"
    c_cibo = parole_normalizzate(RE_PREPARATO.sub("", f"{voce['nome']} {voce.get('nome_en') or ''}"))
    if q_cibo:
        p += PESO_PAROLE * len(q_cibo & c_cibo) / len(q_cibo)
    extra = parole_normalizzate(voce["nome"]) - q - {"cooked", "raw"} - ({"pasta"} & q)
    p -= PESO_EXTRA * min(len(extra), 8)
    # la richiesta è "nome_en (nome)": il piatto principale va cercato in entrambe le lingue
    teste_q = testa(richiesta.split("(")[0]) | testa(richiesta.split("(")[-1])
    teste_c = testa(voce["nome"]) | testa(voce.get("nome_en") or "")
    if teste_q & teste_c:
        p += PESO_TESTA
        # parole in più nel piatto principale della voce: "Dessert pizza", "Spaghetti sauce"
        p -= PESO_TESTA_EXTRA * min(len(testa(voce["nome"]) - teste_q - ({"pasta"} & q)), 3)
    # tutte le parole del cibo principale della richiesta sono nella voce: "Bean soup, ..." -> "Soup, bean"
    # (non "Soup, vegetable"), "Cheesecake, ..." -> "Cheesecake, fruit" (non "Torta margherita")
    testa_principale = testa(richiesta.split("(")[0])
    if testa_principale and testa_principale <= c_cibo:
        p += PESO_TESTA_COMPLETA
    piatti_q = q & PIATTI
    if piatti_q and not (piatti_q & c):
        p -= PENALITA_PIATTO
    if not piatti_q and ((c & PIATTI) or voce.get("categoria") in CATEGORIE_PIATTI):
        p -= PENALITA_PIATTO_EXTRA  # chiede un ingrediente ("fagioli"), la voce è un piatto ("Pasta e fagioli")
    if (c & DA_EVITARE) and not (q & DA_EVITARE):
        p -= PENALITA_EVITARE
    if (c & ALCOLICI) and not (q & ALCOLICI):
        p -= PENALITA_ALCOL
    if (c & LAVORAZIONI) and not (q & LAVORAZIONI):
        p -= PENALITA_LAVORAZIONE
    metodi_q, metodi_c = metodi(richiesta), metodi(f"{voce['nome']} {voce.get('nome_en') or ''}")
    if metodi_c and not (metodi_q & metodi_c):
        p -= PENALITA_METODO
    if metodi_q & metodi_c:
        p += BONUS_METODO
    if RE_FARINA.search(f"{voce['nome']} {voce.get('nome_en') or ''}") and not RE_FARINA.search(richiesta):
        p -= PENALITA_INGREDIENTE
    if RE_COME_INGREDIENTE.search(f"{voce['nome']} {voce.get('nome_en') or ''}") and \
            not RE_COME_INGREDIENTE.search(richiesta):
        p -= PENALITA_COME_INGREDIENTE
    if ((c & FRATTAGLIE) or RE_SOLO_PELLE.search(voce["nome"])) and not (q & FRATTAGLIE):
        p -= PENALITA_FRATTAGLIE
    if "cooked" in q and "raw" in c and "cooked" not in c:
        p -= PENALITA_COTTURA
        if (voce["per_100g"].get("kcal") or 0) > KCAL_SECCO:
            p -= PENALITA_SECCO
    if "cooked" in q and "cooked" in c:
        p += BONUS_COTTO
    if (testa(voce["nome"]) | testa(voce.get("nome_en") or "")) & OLI and not (q & OLI):
        p -= PENALITA_OLIO
    if "raw" in q and "cooked" in c and "raw" not in c:
        p -= PENALITA_COTTURA
    if "cooked" not in q and "raw" not in q and (q & DI_SOLITO_COTTI) and "raw" in c and "cooked" not in c:
        p -= PENALITA_COTTURA
        if (voce["per_100g"].get("kcal") or 0) > KCAL_SECCO:
            p -= PENALITA_SECCO  # "riso integrale" (di solito cotto) non è il riso crudo da 341 kcal
    if RE_BEVANDA.search(f"{voce['nome']} {voce.get('nome_en') or ''}") and \
            not ({radice(w) for w in re.findall(r"[a-zàèéìòóù]+", richiesta.lower())} & DA_BERE):
        p -= PENALITA_BEVANDA
    if (teste_c & CONDIMENTI) and not (teste_q & CONDIMENTI) and not (q & CONDIMENTI):
        p -= PENALITA_CONDIMENTO
    if (c & CALORICI) - q and not (q & CALORICI):
        p -= PENALITA_CALORICO
    if (c & POMODORO) and not (q & SUGHI_ROSSI):
        p -= PENALITA_POMODORO
    if ha_marchio(voce["nome"]):
        p -= PENALITA_MARCHIO
    p += BONUS_FONTE.get(voce["fonte"], 0)
    return p


def riordina(richiesta: str, candidati: list[dict], n: int) -> list[dict]:
    ordinati = sorted(candidati, key=lambda v: punteggio(richiesta, v), reverse=True)
    return ordinati[:n]
