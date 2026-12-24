# ITALIA MOVE — ricognizione regionale delle fonti dati

**Data della ricognizione:** 24 dicembre 2026  
**Scopo:** censimento iniziale delle fonti per il trasporto pubblico. Non è un elenco esaustivo di ogni azienda né una certificazione che ogni feed sia già importabile.

## Regola fondamentale

Una regione è considerata integrabile solo dopo aver verificato: URL effettivo del feed, contenuto, data di validità, aggiornamento, licenza/permessi e disponibilità realtime. La presenza di un portale o di una descrizione istituzionale non equivale a un feed pronto.

## Fonti nazionali

- **NAP multimodale italiano (CCISS):** pubblica metadati e accesso a informazioni statiche per autobus e ferrovie suddivise per regione, oltre a rotte marittime. È il punto di partenza nazionale per scoprire ulteriori fornitori, ma non va confuso con un feed realtime universale.
  https://www.cciss.it/web/cciss/servizi-di-informazione-sulla-mobilita-multimodale
- **OpenTripPlanner 2:** motore candidato per combinare feed GTFS/NeTEx con rete pedonale OpenStreetMap. Non fornisce da solo gli orari: richiede feed autorizzati e validi.
  https://docs.opentripplanner.org/en/latest/

## Inventario delle 20 regioni

| Regione | Fonti individuate nella ricognizione | Modalità / dati attestati | Realtime | Stato e prossima verifica |
|---|---|---|---|---|
| Abruzzo | Nessun feed regionale diretto verificato in questa ricognizione; da cercare tramite NAP, Regione e operatori TUA/servizi locali | Da verificare: bus urbani/extraurbani e ferrovia regionale | Non verificato | **Da censire**: individuare download e licenze per ogni bacino |
| Basilicata | Nessun feed regionale diretto verificato; da cercare tramite NAP e operatori regionali | Da verificare: bus e ferrovia regionale | Non verificato | **Da censire** |
| Calabria | Catalogo dati nazionale riferisce dataset GTFS della Regione Calabria con aziende, fermate, corse e orari; risorsa dichiarata `mobilita.regione.calabria.it/gtfs/otp_gtfs.zip` | Bus e servizi indicati nel feed regionale; copertura da validare sul file | Non verificato nella fonte consultata | **Fonte individuata**; verificare ZIP, calendario, licenza e aggiornamento |
| Campania | Documento regionale di pianificazione descrive Sistema di Monitoraggio Regionale che acquisisce GTFS per gomma, ferro e nave e rileva in tempo reale la posizione dei mezzi tramite sistemi di bordo | Bus, ferro, nave | Architettura realtime descritta; accesso pubblico/API da verificare | **Fonte/architettura individuata**; ottenere endpoint e condizioni d'accesso |
| Emilia-Romagna | Nessun endpoint/feed regionale diretto verificato in questa ricognizione; da censire portale Open Data e Agenzia Mobilità/Reti | Da verificare: bus, ferro, tram e servizi locali | Non verificato | **Da censire** |
| Friuli-Venezia Giulia | Nessun feed regionale diretto verificato in questa ricognizione; da censire Regione, TPL FVG e operatori ferroviari | Da verificare: bus, ferrovia e servizi urbani | Non verificato | **Da censire** |
| Lazio | Documento di affidamento TPL menziona pubblicazione open data in GTFS realtime per descrizione operativa della rete; endpoint e licenza effettivi non verificati | TPL su gomma; reti ferroviarie/metropolitane da censire separatamente | Previsto nel documento; endpoint da verificare | **Indizio documentale**; verificare feed attivo, copertura e licenza |
| Liguria | Portale Open Data regionale pubblica dataset GTFS e NeTEx; RAP Liguria collegato al NAP dal 2022 | TPL pianificato; bus e reti locali, altri modi da censire | Frequenza indicata irregolare per alcuni dataset; realtime non attestato | **Fonte individuata**; controllare validità e aggiornamento di ciascun dataset |
| Lombardia | Agenzie TPL pubblicano feed GTFS per diversi bacini; E015 espone API Muoversi in Lombardia e API Trenord GTFS static/realtime | Bus, treni, metro/tram attraverso integrazioni locali | Trenord realtime; ATM stato metro/linee tramite API E015 | **Fonte forte**; verificare accesso, chiavi e condizioni per ogni API |
| Marche | Regione pubblica dati GTFS-CSV per bus urbani/extraurbani e ferrovia regionale; aggiornamento dichiarato semestrale | Bus e ferrovia regionale | Non attestato nel dataset consultato | **Fonte individuata**; licenza CC BY-NC-ND 3.0 Italia: non presumere riuso commerciale |
| Molise | Nessun feed regionale diretto verificato in questa ricognizione; da censire Regione, operatori bus e servizi ferroviari | Da verificare | Non verificato | **Da censire** |
| Piemonte | Dati.gov.it censisce GTFS per TPL autobus contribuito dalla Regione; la scheda avverte che il file non include il servizio urbano di Torino e alcuni contratti minori | Bus regionale contribuito; ferrovia e urbani da integrare separatamente | Non verificato | **Fonte individuata ma incompleta**; coprire GTT e altri operatori mancanti |
| Puglia | Open Data Lab regionale descrive una piattaforma integrata che normalizza dati da enti pubblici/privati; cita orari bus e treni e integrazioni future per aerei, traghetti e sharing. Dati.gov.it/catalogo include GTFS locale di Lecce (orari mostrati in scheda da aggiornare) | Bus, treni; singoli dataset urbani; altre modalità pianificate | Non confermato come feed pubblico universale; AMTAB Bari pubblica GTFS e GTFS-RT | **Fonti individuate**; chiedere accesso a dataset integrati e verificare licenze. AMTAB è un primo test realtime |
| Sardegna | Portale Sardegna Mobilità e catalogo dataset: quadri orari GTFS ARST, ASPO, operatori contributati e Trenitalia; dati di linee, traghetti e piani voli; portale descrive orari programmati e realtime di bus, treni, navi e aerei | Bus, treni, navi; alcuni dati voli | Portale dichiara consultazione realtime; API/riuso da verificare | **Fonte forte**; controllare dataset, copertura e licenze per ogni feed |
| Sicilia | Nessun endpoint/feed regionale diretto verificato in questa ricognizione; da censire Regione, AST, AMTS, AMAT, operatori ferroviari e marittimi | Da verificare: bus, treni, tram, traghetti | Non verificato | **Da censire** |
| Toscana | Dataset regionale aggrega 62 feed: 2 ferroviari, 1 marittimo, 1 tramviario e 58 bus urbani/extraurbani | Treni, traghetti, tram, bus urbani ed extraurbani | Non attestato nel dataset statico | **Fonte molto ricca**; verificare aggiornamento e licenze dei singoli feed |
| Trentino-Alto Adige | Trentino Trasporti pubblica GTFS urbano ed extraurbano con CC BY 4.0; Provincia di Bolzano da censire come fonte autonoma | Bus urbani/extraurbani in Trentino; ferrovia e Alto Adige da integrare | Non attestato nella fonte GTFS statica consultata | **Trento verificato; Bolzano da censire** |
| Umbria | Nessun feed regionale diretto verificato in questa ricognizione; da censire Regione, Busitalia e FCU | Da verificare: bus e ferrovia regionale | Non verificato | **Da censire** |
| Valle d'Aosta | Nessun feed regionale diretto verificato in questa ricognizione; da censire Regione e operatori locali | Da verificare: bus e collegamenti ferroviari | Non verificato | **Da censire** |
| Veneto | Nessun feed regionale diretto verificato in questa ricognizione; da censire portale regionale, AVM/Actv, Busitalia Veneto, MOM e operatori locali | Da verificare: bus, tram, ferrovia e servizi lagunari | Non verificato | **Da censire** |

## Fonti web verificate

- CCISS/NAP multimodale: https://www.cciss.it/web/cciss/servizi-di-informazione-sulla-mobilita-multimodale
- Piemonte — GTFS autobus: https://www.dati.gov.it/node/view-dataset/dataset?id=b8de43d9-60f1-4f81-bfa2-ba63eec0b0ec
- Lombardia — Agenzie TPL GTFS: https://agenziatpl.it/open-data/gtfs
- Lombardia — Muoversi in Lombardia: https://www.e015.regione.lombardia.it/site/api-detail?id=13
- Lombardia — Trenord GTFS static/realtime: https://www.e015.regione.lombardia.it/site/api-detail?id=382
- Liguria — Open Data: https://dati.regione.liguria.it/dataset/ds-642
- Toscana — orari TPL: https://www.dati.toscana.it/it/dataset/rt-oraritb
- Marche — TPL open data: https://www.regione.marche.it/Regione-Utile/Trasporti/Trasporto-pubblico-locale
- Calabria — catalogo GTFS: https://www.dati.gov.it/node/view-dataset/dataset?id=026ab3aa-8646-45f6-afcd-8948e12ed536
- Puglia — Piattaforma Integrata Mobilità: https://odlab.regione.puglia.it/piattaforma-integrata-dei-dati-di-mobilit%C3%A01
- Puglia — GTFS locale Lecce: https://dati.puglia.it/v2/dataset/trasporto-pubblico-locale-gtfs
- Sardegna — Portale Sardegna Mobilità: https://www.regione.sardegna.it/servizi/accesso-ai-servizi-on-line/indice-dei-servizi/portale-sardegna-mobilita
- Sardegna — catalogo dataset: https://www.sardegnamobilita.it/dataset
- Trentino — GTFS: https://dati.trentino.it/it/dataset/trasporti-pubblici-del-trentino-formato-gtfs
- Trentino Trasporti — Open Data: https://www.trentinotrasporti.it/it/opendata-it
- Campania — Piano regionale, sistema di monitoraggio: https://prfesr2127.regione.campania.it/wp-content/uploads/2025/12/Aggiornamento_PDMR_21-27.pdf

## Conclusione operativa

La ricognizione iniziale ha fonti concrete per alcune regioni e segnali documentali per altre, ma non certifica ancora la copertura nazionale completa. Le regioni con feed o API più promettenti da integrare per prime sono Toscana, Lombardia, Trentino, Liguria, Sardegna, Calabria, Puglia e Marche. Per Piemonte occorre colmare i buchi urbani e contrattuali. Per le altre regioni è necessario completare il censimento tramite NAP, portali regionali e accordi con gli operatori.

**Non importare un feed solo perché è scaricabile.** Verificare sempre licenza, validità, copertura e diritto di redistribuzione. Le licenze non commerciali, come quella delle Marche, non sono automaticamente compatibili con una futura app distribuita senza restrizioni.
