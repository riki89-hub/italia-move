# API contract — v0

## POST /api/route

Request:

```json
{
  "origin": "Bari Centrale",
  "destination": "Roma Termini",
  "priority": "fastest"
}
```

Expected response (schema da finalizzare):

```json
{
  "status": "ok",
  "generated_at": "2026-12-24T12:00:00Z",
  "realtime_coverage": "partial",
  "itineraries": [
    {
      "duration_seconds": 0,
      "legs": [
        {
          "mode": "RAIL",
          "agency": "Operator name",
          "from": "Origin stop",
          "to": "Destination stop",
          "departure": "2026-12-24T13:00:00+01:00",
          "arrival": "2026-12-24T14:00:00+01:00",
          "realtime_status": "scheduled"
        }
      ]
    }
  ]
}
```

The example is illustrative, not a real itinerary. The backend must derive results from active, licensed feeds and must distinguish scheduled, estimated and observed data.
