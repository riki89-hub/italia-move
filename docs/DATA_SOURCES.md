# Fonti dati e criteri d'integrazione

La disponibilità dei dati non equivale automaticamente al diritto di ridistribuirli in un'app.

Per ogni operatore registrare:
- titolare e URL della fonte;
- area geografica e modalità;
- formato (GTFS, GTFS-RT, NeTEx, SIRI o API);
- licenza e condizioni di redistribuzione;
- data di validità del feed statico;
- frequenza e timestamp dell'ultimo aggiornamento realtime;
- qualità: GPS osservato, previsione, sola tabella oraria;
- contatti e limiti tecnici.

## Motore

OpenTripPlanner 2 è il candidato per il backend: pianificazione multimodale da GTFS/NeTEx e OpenStreetMap, API GraphQL e supporto agli aggiornamenti realtime.

Documentazione: https://docs.opentripplanner.org/en/latest/

## Possibile fonte aggregata da valutare

BusOne Proxy pubblica feed GTFS e GTFS-Realtime per diversi operatori italiani. Le condizioni variano per feed: alcuni sono gratuiti anche per uso commerciale, altri sono limitati all'uso non commerciale o richiedono un accordo. Non usare un feed senza verificare la licenza specifica.

Portale: https://proxy.busone.app/

## Frammentazione nazionale

I dati italiani sono distribuiti per regione, operatore e modalità. Non esiste un unico feed nazionale completo. L'integrazione deve quindi essere progressiva e la copertura dichiarata solo dove è stata verificata.
