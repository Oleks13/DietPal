# DietPal: server

Server locale dell'app Android DietPal (Ingegneria del Software, gruppo 19: Oleksandr Boiko, Michele Matarrese).
Riceve la foto di un pasto, riconosce i cibi con un modello di visione (Ollama, `qwen3.5:9b`), stima i grammi e
restituisce i valori nutritivi presi da una banca dati di 14.588 alimenti (USDA FoodData Central + CREA) in
PostgreSQL con pgvector. Offre anche una chat di consigli alimentari basata sul diario della settimana.
Il server non salva nulla dell'utente: il diario resta nell'app sul telefono.


Il file `.env` contiene solo valori di esempio.

Fonti dei dati: USDA FoodData Central (pubblico dominio); CREA Centro di ricerca Alimenti e Nutrizione,
Tabelle di composizione degli alimenti.

Le librerie stanno scritte in 'api/requirements.txt', all'avvio di avvia.bat verrà scaricato il modello 'multilingual-e5-small' per la ricerca vettoriale in base al significato nel database, inoltre il modello AI non è specificato in .venv quindi è da mettere manualmente insieme all'API e l'inidirizzo di ngrok.