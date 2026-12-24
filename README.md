# ITALIA MOVE — Android starter

Versione iniziale del client Android nativo (Kotlin + Jetpack Compose).

## Stato reale della versione 0.1.0

- Interfaccia Android iniziale: presente.
- Ricerca: predisposta per chiamare `POST /api/route`.
- Motore nazionale: non ancora distribuito.
- Feed GTFS/NeTEx e GTFS-Realtime: da censire, verificare e integrare.
- Ritardi e deviazioni: non attivi finché il backend non è collegato.

Non mostrare o pubblicizzare questa versione come navigatore nazionale già operativo.

## Compilazione APK senza Android Studio

Il repository include GitHub Actions. Carica i file su GitHub, apri la scheda **Actions**, esegui **Build Android APK** (oppure fai un push su `main`), quindi scarica l'artifact `italia-move-debug-apk`.

## Requisiti API del backend

L'app invia:

```json
{
  "origin": "Bari Centrale",
  "destination": "Roma Termini",
  "priority": "fastest"
}
```

a `POST https://<server>/api/route`.

Il backend dovrà restituire un itinerario verificato, per esempio:

```json
{
  "status": "not_configured",
  "message": "Routing backend not yet deployed"
}
```

L'endpoint è un contratto iniziale: va implementato prima di usare la ricerca reale.

## Architettura prevista

- Android: client Kotlin/Compose.
- Backend: OpenTripPlanner 2 (OTP) per itinerari multimodali.
- Dati statici: GTFS e NeTEx autorizzati dagli operatori/enti.
- Tempo reale: GTFS-Realtime (TripUpdates, VehiclePositions, Alerts) e altre API autorizzate.
- OpenStreetMap: rete pedonale e accesso alle fermate.

OTP supporta GTFS/NeTEx e aggiornamenti realtime, ma la copertura italiana è frammentata. Ogni feed deve essere verificato per validità, licenza, frequenza di aggiornamento e copertura.

## Prossimo traguardo

1. Creare il backend e il suo endpoint `/api/route`.
2. Integrare un primo set di feed con licenze compatibili.
3. Validare la qualità delle coincidenze.
4. Aggiungere aggiornamenti in tempo reale e ricalcolo.
5. Ampliare la copertura regione per regione fino alla copertura nazionale verificata.


## Ricognizione nazionale

Consulta `docs/REGIONAL_DATA_INVENTORY.md` e `data/regional_sources.json` per la ricognizione iniziale delle 20 regioni. Le regioni marcate `to_census` non sono ancora integrate: non sono disponibili feed verificati nel censimento corrente. Non dichiarare copertura nazionale completa finché ogni feed non è stato testato e la licenza verificata.
