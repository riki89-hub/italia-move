package it.italiamove.app

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

data class Place(val label: String, val query: String, val detail: String = "", val lat: Double? = null, val lon: Double? = null)
data class Leg(val title: String, val detail: String, val warning: String, val points: String, val precision: Int, val color: String, val stops: String, val badge: String, val url: String, val train: Boolean, val nav: String, val price: Double?, val timeline: String, val number: String, val boarding: String)
data class Trip(val summary: String, val arrival: Long, val legs: List<Leg>, val transfers: Int, val walk: Long, val duration: Long, val departure: Long)

private suspend fun get(path: String, params: Map<String, String>): String = withContext(Dispatchers.IO) {
    val q = params.entries.joinToString("&") { it.key + "=" + URLEncoder.encode(it.value, "UTF-8") }
    val c = URL("https://api.transitous.org/api/$path?$q").openConnection() as HttpURLConnection
    c.setRequestProperty("User-Agent", "ItaliaMove/0.2.0 (https://github.com/riki89-hub/italia-move)")
    c.connectTimeout = 15000
    c.readTimeout = if (path.endsWith("plan")) 60000 else 30000
    try {
        if (c.responseCode != 200) throw Exception("errore ${c.responseCode} dal servizio")
        c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
}

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

private val planCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, String>>()
private val placeCache = mutableMapOf<String, List<Place>>()

suspend fun searchPlaces(text: String, near: String?): List<Place> {
    val key = text.trim().lowercase() + "|" + (near ?: "").split(",").joinToString(",") { it.take(5) }
    return placeCache[key] ?: fetchPlaces(text, near).also { placeCache[key] = it }
}

private suspend fun fetchPlaces(text: String, near: String?): List<Place> {
    val params = mutableMapOf("text" to text.trim(), "language" to "it", "numResults" to "20")
    if (near != null) {
        params["place"] = near
        params["placeBias"] = "3"
    }
    val words = text.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    return JSONArray(get("v1/geocode", params)).objects()
        .sortedByDescending { p -> p.optString("type") == "STOP" && words.all { p.optString("name").lowercase().contains(it) } }
        .map { p ->
            val areas = p.optJSONArray("areas").objects()
            val town = areas.firstOrNull { it.optBoolean("default") }?.optString("name") ?: ""
            val region = areas.map { it.optString("name") }.filter { it != town && it != "Italia" }.take(2).joinToString(", ")
            val type = p.optString("type")
            val kind = when (type) { "STOP" -> "🚉 Fermata"; "ADDRESS" -> "🏠 Indirizzo"; else -> "📍 Luogo" }
            val name = p.getString("name") + (if (p.optString("houseNumber").isNotBlank()) " " + p.optString("houseNumber") else "")
            val query = if (type == "STOP") p.getString("id") else "${p.getDouble("lat")},${p.getDouble("lon")}"
            Place(name + (if (town.isNotBlank()) ", $town" else ""), query, "$kind · $region ${p.optString("country")}", p.optDouble("lat"), p.optDouble("lon"))
        }
        .distinctBy { it.label + it.detail }
        .take(8)
}

private fun utc() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
    .apply { timeZone = TimeZone.getTimeZone("UTC") }

private fun millis(s: String): Long = utc().parse(s.replace(Regex("\\.\\d+"), ""))?.time ?: 0L

private fun hour(s: String): String = SimpleDateFormat("HH:mm", Locale.ITALIAN)
    .apply { timeZone = TimeZone.getTimeZone("Europe/Rome") }
    .format(Date(millis(s)))

private fun delay(real: String, planned: String): String {
    if (planned.isBlank()) return ""
    val min = (millis(real) - millis(planned)) / 60000
    return if (min > 0) " (+$min min)" else ""
}

private fun modeName(m: String) = when (m) {
    "WALK" -> "A piedi"
    "BUS" -> "Autobus"
    "COACH" -> "Pullman"
    "TRAM" -> "Tram"
    "SUBWAY" -> "Metro"
    "FERRY" -> "Nave"
    "AERIAL_LIFT", "FUNICULAR" -> "Funivia"
    else -> "Treno"
}

private fun modeColor(m: String) = when (m) {
    "WALK" -> "#9E9E9E"
    "BUS", "COACH" -> "#FF8A00"
    "TRAM" -> "#2EAD4B"
    "SUBWAY" -> "#E53935"
    "FERRY" -> "#00ACC1"
    "AERIAL_LIFT", "FUNICULAR" -> "#8D6E63"
    else -> "#1677FF"
}

private fun leg(l: JSONObject): Leg {
    val start = l.getString("startTime")
    val end = l.getString("endTime")
    val mode = l.getString("mode")
    val origin = l.getJSONObject("from")
    val target = l.getJSONObject("to")
    val from = origin.getString("name").let { if (it == "START") "Partenza" else it }
    val to = target.getString("name").let { if (it == "END") "Destinazione" else it }
    val middle = l.optJSONArray("intermediateStops").objects()
    val warnings = l.optJSONArray("alerts").objects().map { it.optString("headerText") }.toMutableList()
    if (mode != "WALK" && !l.optBoolean("realTime")) warnings.add("Solo orario programmato")

    val line = l.optString("routeShortName")
    val trip = l.optString("tripShortName")
    val number = when {
        mode == "WALK" -> ""
        line.isBlank() && trip.isBlank() -> "(numero non disponibile)"
        mode == "BUS" || mode == "COACH" || mode == "TRAM" || mode == "SUBWAY" -> "linea " + line.ifBlank { trip }
        trip.isBlank() -> line
        trip.contains(line) -> trip
        else -> "$line $trip"
    }

    val info = mutableListOf<String>()
    if (mode == "WALK") {
        val meters = l.optDouble("distance", 0.0).toInt()
        info.add("${(l.optLong("duration") + 59) / 60} min a piedi" + if (meters > 0) ", circa $meters m" else "")
    } else {
        val towards = l.optString("headsign")
        val agency = l.optString("agencyName")
        val track = origin.optString("track")
        if (towards.isNotBlank()) info.add("Direzione $towards")
        if (agency.isNotBlank()) info.add(agency)
        if (track.isNotBlank()) info.add("Binario o banchina $track")
    }

    val stops = JSONArray()
    if (mode != "WALK") (listOf(origin) + middle + target).forEach {
        stops.put(JSONObject().put("a", it.optDouble("lat", 0.0)).put("o", it.optDouble("lon", 0.0)).put("n", it.optString("name")))
    }

    val steps = JSONArray()
    l.optJSONArray("steps").objects().forEach { st ->
        val line = st.optJSONObject("polyline")
        steps.put(JSONObject().put("d", st.optString("relativeDirection")).put("s", st.optString("streetName"))
            .put("p", line?.optString("points") ?: "").put("n", line?.optInt("precision", 6) ?: 6))
    }
    val nav = JSONObject().put("walk", mode == "WALK").put("from", from).put("to", to)
        .put("a", target.optDouble("lat", 0.0)).put("o", target.optDouble("lon", 0.0))
        .put("line", "${modeName(mode)} $number").put("at", hour(start)).put("end", hour(end))
        .put("count", middle.size + 1).put("steps", steps)
    return Leg(
        "${hour(start)}${delay(start, l.optString("scheduledStartTime"))} " +
            (if (isBoat(mode, l.optString("agencyName"))) "Motobarca" else "${modeName(mode)} $number"),
        "$from → $to, arrivo ${hour(end)}${delay(end, l.optString("scheduledEndTime"))}" + info.joinToString("") { "\n" + it },
        warnings.joinToString("\n"),
        l.optJSONObject("legGeometry")?.optString("points") ?: "",
        l.optJSONObject("legGeometry")?.optInt("precision", 6) ?: 6,
        modeColor(mode),
        stops.toString(),
        if (mode == "WALK") "🚶" else if (isBoat(mode, l.optString("agencyName"))) "⛴ Motobarca" else icon(mode) + " " + (if (l.optString("agencyName").contains("Flix", true)) "FlixBus " else "") + line.ifBlank { trip }.let { if (trip.contains(line) && trip.isNotBlank() && icon(mode) == "🚆") trip else it },
        l.optString("agencyUrl"),
        mode != "WALK" && icon(mode) == "🚆",
        nav.toString(),
        pugliaFare(mode, l.optString("agencyName"), listOf(origin) + middle + target),
        JSONArray().also { list -> if (mode != "WALK") (listOf(origin) + middle + target).forEach { list.put(stopInfo(it, l.optBoolean("realTime"))) } }.toString(),
        if (mode != "WALK" && icon(mode) == "🚆" && l.optString("agencyName").contains("Trenitalia", true)) trip.filter { it.isDigit() } else "",
        from
    )
}

private const val WINDOW = 36 * 3600

private fun motisModes(mode: String) = when (mode) {
    "Treno" -> "HIGHSPEED_RAIL,LONG_DISTANCE,NIGHT_RAIL,REGIONAL_RAIL,SUBURBAN"
    "Bus" -> "BUS,COACH"
    "Metro" -> "SUBWAY"
    "Tram" -> "TRAM"
    "Funivia" -> "AERIAL_LIFT,FUNICULAR"
    else -> "FERRY"
}

/** Cerca con tutti i mezzi scelti e con ognuno da solo, poi toglie le soluzioni peggiori in tutto. */
suspend fun planTrips(from: Place, to: Place, modes: Set<String>, time: Date?): List<Trip> = coroutineScope {
    val base = time ?: Date()
    val groups = mutableListOf(modes.joinToString(",") { motisModes(it) })
    // ricerche separate solo per i mezzi da lunga distanza, per non superare i limiti del servizio
    if (modes.size > 1) modes.filter { it == "Treno" || it == "Bus" || it == "Nave" }.forEach { groups.add(motisModes(it)) }
    val answers = groups.map { group ->
        async {
            try {
                Result.success(requestTrips(from, to, group, base, time == null))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }.awaitAll()
    if (answers.all { it.isFailure }) throw answers.first().exceptionOrNull() ?: Exception("nessuna risposta")
    val all = answers.flatMap { it.getOrDefault(emptyList()) }
        .filter { it.departure <= base.time + WINDOW * 1000L }
        .distinctBy { trip -> "${trip.departure} ${trip.arrival} ${trip.transfers} " + trip.legs.joinToString { it.badge } }
    all.filter { x ->
        all.none { y ->
            y.departure >= x.departure && y.arrival <= x.arrival && y.transfers <= x.transfers && y.walk <= x.walk + 600 &&
                (y.departure > x.departure || y.arrival < x.arrival || y.transfers < x.transfers)
        }
    }.sortedWith(compareBy<Trip> { it.arrival }.thenBy { it.transfers }.thenBy { it.duration })
}

private suspend fun requestTrips(from: Place, to: Place, wanted: String, base: Date, now: Boolean): List<Trip> {
    val params = mutableMapOf("fromPlace" to from.query, "toPlace" to to.query, "transitModes" to wanted,
        "numItineraries" to "5", "searchWindow" to "$WINDOW")
    if (!now) params["time"] = utc().format(base)
    val key = params.toString()
    val cached = planCache[key]?.takeIf { System.currentTimeMillis() - it.first < 45000 }?.second
    val body = cached ?: get("v6/plan", params).also { planCache[key] = System.currentTimeMillis() to it }
    val day = SimpleDateFormat("dd/MM", Locale.ITALIAN).apply { timeZone = TimeZone.getTimeZone("Europe/Rome") }
    fun label(value: String): String {
        val date = day.format(Date(millis(value)))
        return hour(value) + if (date != day.format(base)) " ($date)" else ""
    }
    return JSONObject(body).optJSONArray("itineraries").objects()
        .filter { i -> i.getJSONArray("legs").objects().none { it.optBoolean("cancelled") } }
        .map { i ->
            val minutes = i.getLong("duration") / 60
            val start = i.getString("startTime")
            val end = i.getString("endTime")
            Trip(
                "${label(start)} – ${label(end)} · ${minutes / 60} h ${minutes % 60} min · cambi: ${i.optInt("transfers")}",
                millis(end),
                i.getJSONArray("legs").objects().map { leg(it) },
                i.optInt("transfers"),
                i.getJSONArray("legs").objects().filter { it.optString("mode") == "WALK" }.sumOf { it.optLong("duration") },
                i.getLong("duration"),
                millis(start)
            )
        }
}

private fun isBoat(mode: String, agency: String) = mode == "FERRY" && agency.contains("Brindisi", true)

suspend fun nearbyStops(south: Double, west: Double, north: Double, east: Double): String {
    val list = JSONArray(get("v6/map/stops", mapOf("min" to "$south,$east", "max" to "$north,$west"))).objects()
    val out = JSONArray()
    list.sortedBy { if (kind(it.optJSONArray("modes")) == "B") 1 else 0 }.take(300).forEach {
        out.put(JSONObject().put("n", it.optString("name")).put("id", it.optString("stopId"))
            .put("a", it.optDouble("lat", 0.0)).put("o", it.optDouble("lon", 0.0)).put("k", kind(it.optJSONArray("modes"))))
    }
    return out.toString()
}

private fun icon(m: String) = when (m) { "BUS", "COACH" -> "🚌"; "TRAM" -> "🚊"; "SUBWAY" -> "🚇"; "FERRY" -> "⛴"; "AERIAL_LIFT", "FUNICULAR" -> "🚠"; else -> "🚆" }

private fun kind(modes: JSONArray?): String {
    val m = modes?.toString() ?: ""
    return when {
        m.contains("FERRY") -> "N"
        m.contains("AERIAL") || m.contains("FUNICULAR") -> "F"
        m.contains("RAIL") || m.contains("LONG_DISTANCE") || m.contains("SUBURBAN") -> "T"
        m.contains("SUBWAY") -> "M"
        m.contains("TRAM") -> "Tr"
        else -> "B"
    }
}

suspend fun departures(request: String): String {
    val stopId = request.removeSuffix("|full")
    val count = if (request.endsWith("|full")) "40" else "5"
    val json = JSONObject(get("v6/stoptimes", mapOf("stopId" to stopId, "n" to count)))
    val out = JSONArray()
    json.optJSONArray("stopTimes").objects().forEach {
        val time = it.getJSONObject("place").optString("departure")
        val planned = it.getJSONObject("place").optString("scheduledDeparture")
        val mode = it.optString("mode")
        val agency = it.optString("agencyName")
        val name = if (isBoat(mode, agency)) "Motobarca" else (if (agency.contains("Flix", true)) "FlixBus " else "") + it.optString("routeShortName")
        val arrival = it.getJSONObject("place").optString("arrival")
        out.put(JSONObject().put("t", if (time.isNotBlank()) hour(time) else "").put("l", icon(mode) + " " + name)
            .put("c", modeColor(mode)).put("o", agency).put("s", if (planned.isNotBlank()) hour(planned) else "")
            .put("d", if (it.optBoolean("realTime") && planned.isNotBlank() && time.isNotBlank()) (millis(time) - millis(planned)) / 60000 else JSONObject.NULL).put("r", if (arrival.isNotBlank()) hour(arrival) else "").put("h", it.optString("headsign") +
                it.getJSONObject("place").optString("track").let { b -> if (b.isBlank()) "" else " · " + (if (mode == "FERRY") "banchina " else "binario ") + b }))
    }
    return out.toString()
}

suspend fun vehicles(south: Double, west: Double, north: Double, east: Double, zoom: Int): String {
    val now = System.currentTimeMillis()
    val params = mutableMapOf("zoom" to "$zoom", "min" to "$south,$east", "max" to "$north,$west",
        "startTime" to utc().format(Date(now)), "endTime" to utc().format(Date(now + 120000)), "precision" to "5")
    if (zoom < 11) params["modes"] = "FERRY"
    val out = JSONArray()
    JSONArray(get("v6/map/trips", params)).objects().take(150).forEach {
        val trip = it.optJSONArray("trips").objects().firstOrNull() ?: return@forEach
        val mode = it.optString("mode")
        val line = trip.optString("displayName").ifBlank { trip.optString("routeShortName") }
        out.put(JSONObject().put("id", trip.optString("tripId")).put("l", icon(mode) + " " + line).put("c", modeColor(mode))
            .put("p", it.optString("polyline")).put("d", millis(it.getString("departure"))).put("a", millis(it.getString("arrival"))))
    }
    return out.toString()
}

suspend fun tripRoute(id: String): String {
    val l = JSONObject(get("v6/trip", mapOf("tripId" to id))).getJSONArray("legs").getJSONObject(0)
    val mode = l.getString("mode")
    val all = listOf(l.getJSONObject("from")) + l.optJSONArray("intermediateStops").objects() + l.getJSONObject("to")
    val next = all.firstOrNull {
        val time = it.optString("arrival").ifBlank { it.optString("departure") }
        time.isNotBlank() && millis(time) >= System.currentTimeMillis()
    }
    val lines = mutableListOf<String>()
    val towards = l.optString("headsign")
    if (towards.isNotBlank()) lines.add("Direzione: $towards")
    if (l.optString("agencyName").isNotBlank()) lines.add("Operatore: " + l.optString("agencyName"))
    if (next != null) {
        val time = next.optString("arrival").ifBlank { next.optString("departure") }
        val planned = next.optString("scheduledArrival").ifBlank { next.optString("scheduledDeparture") }
        lines.add("Prossima fermata: " + next.optString("name") + " alle " + hour(time) + delay(time, planned))
        val track = next.optString("track")
        if (track.isNotBlank()) lines.add((if (mode == "FERRY") "Banchina: " else "Binario: ") + track)
    }
    lines.add(if (l.optBoolean("realTime")) "Orari aggiornati in tempo reale" else "Solo orario programmato")
    val title = if (isBoat(mode, l.optString("agencyName"))) "⛴ Motobarca"
        else icon(mode) + " " + l.optString("displayName").ifBlank { l.optString("routeShortName") }
    val stops = JSONArray()
    all.forEach {
        stops.put(stopInfo(it, l.optBoolean("realTime")).put("a", it.getDouble("lat")).put("o", it.getDouble("lon")))
    }
    val g = l.getJSONObject("legGeometry")
    val number = (l.optString("tripShortName").ifBlank { l.optString("displayName") }).trim().substringAfterLast(' ')
    if (icon(mode) == "🚆" && number.isNotEmpty() && number.all { it.isDigit() }) {
        try {
            val live = withTimeoutOrNull(12000) { trackTrain(number, l.getJSONObject("from").getString("name")) }
            if (live != null) {
                val late = mergeLive(stops, JSONArray(live.second))
                if (late != null) lines.add("ViaggiaTreno: ritardo $late min")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lines.add("ViaggiaTreno non disponibile per questo treno")
        }
    }
    return JSONObject().put("p", g.getString("points")).put("n", g.optInt("precision", 6)).put("s", stops).put("url", l.optString("agencyUrl")).put("title", title).put("info", lines.joinToString("\n")).toString()
}

suspend fun streetName(lat: Double, lon: Double): String {
    val found = JSONArray(get("v1/reverse-geocode", mapOf("place" to "$lat,$lon", "type" to "ADDRESS"))).objects()
    val p = found.firstOrNull() ?: return "Via non trovata"
    val street = p.optString("street").ifBlank { p.optString("name") }
    val number = p.optString("houseNumber")
    val town = p.optJSONArray("areas").objects().firstOrNull { it.optBoolean("default") }?.optString("name") ?: ""
    return street + (if (number.isNotBlank()) " $number" else "") + (if (town.isNotBlank()) ", $town" else "")
}

// Trenitalia, tariffa 39/14/Puglia adulti 2a classe, valida dall'11.02.2026: (km massimi, euro)
private val PUGLIA = listOf(15 to 1.3, 20 to 1.8, 25 to 2.2, 30 to 2.6, 35 to 3.1, 40 to 3.5, 45 to 4.0, 50 to 4.4,
    60 to 5.3, 70 to 6.2, 80 to 7.0, 90 to 7.9, 100 to 8.8, 110 to 9.7, 120 to 10.6, 130 to 11.4, 140 to 12.3,
    150 to 13.2, 160 to 14.1, 170 to 15.0, 180 to 15.8, 190 to 16.7, 200 to 17.6, 210 to 18.5, 220 to 19.3,
    230 to 20.2, 240 to 21.1, 250 to 22.0, 260 to 22.9, 270 to 23.7, 280 to 24.6, 300 to 26.0)

private fun pugliaFare(mode: String, agency: String, stops: List<JSONObject>): Double? {
    if ((mode != "REGIONAL_RAIL" && mode != "SUBURBAN") || !agency.contains("Trenitalia", true)) return null
    if (stops.any { it.optDouble("lat", 0.0) !in 39.8..42.0 || it.optDouble("lon", 0.0) !in 15.0..18.6 }) return null
    val km = stops.zipWithNext { a, b ->
        val y = a.getDouble("lat") - b.getDouble("lat")
        val x = (a.getDouble("lon") - b.getDouble("lon")) * Math.cos(Math.toRadians(a.getDouble("lat")))
        Math.hypot(x, y) * 111.32
    }.sum()
    return PUGLIA.firstOrNull { km <= it.first }?.second
}

private fun stopInfo(p: JSONObject, live: Boolean): JSONObject {
    val out = JSONObject().put("n", p.optString("name")).put("trk", p.optString("track"))
    listOf("arrival" to "scheduledArrival", "departure" to "scheduledDeparture").forEach { (real, planned) ->
        val time = p.optString(real)
        if (time.isNotBlank()) {
            val key = if (real == "arrival") "arr" else "dep"
            val plan = p.optString(planned)
            out.put(key, hour(time))
            out.put(key + "Ms", millis(time))
            if (plan.isNotBlank()) out.put(key + "Plan", hour(plan))
            if (plan.isNotBlank() && live) out.put(key + "Late", (millis(time) - millis(plan)) / 60000)
        }
    }
    return out
}

private const val VT = "http://www.viaggiatreno.it/infomobilita/resteasy/viaggiatreno/"

private suspend fun vt(path: String): String = withContext(Dispatchers.IO) {
    val c = URL(VT + path).openConnection() as HttpURLConnection
    c.connectTimeout = 10000
    c.readTimeout = 15000
    try {
        if (c.responseCode != 200) throw Exception("ViaggiaTreno non risponde per questo treno")
        c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
}

/** Stato del treno di oggi: testo riassuntivo e fermate. */
suspend fun trackTrain(number: String, boarding: String): Pair<String, String> {
    val matches = vt("cercaNumeroTrenoTrenoAutocomplete/$number").lines().filter { it.contains("|") }
    for (line in matches) {
        val key = line.substringAfter("|").trim().split("-")
        if (key.size < 3) continue
        val json = JSONObject(vt("andamentoTreno/${key[1]}/${key[0]}/${key[2]}"))
        val list = json.optJSONArray("fermate").objects()
        if (matches.size > 1 && list.none { it.optString("stazione").equals(boarding, true) }) continue
        val out = JSONArray()
        val detected = !json.isNull("stazioneUltimoRilevamento") && json.optString("stazioneUltimoRilevamento") != "--"
        list.forEach { f ->
            val stop = JSONObject().put("n", f.optString("stazione"))
            listOf(Triple("arr", "arrivo_teorico", "Arrivo"), Triple("dep", "partenza_teorica", "Partenza")).forEach { (k, planned, part) ->
                if (!f.isNull(planned)) {
                    val real = part.lowercase() + "Reale"
                    val done = !f.isNull(real)
                    val late = if (done) f.optInt("ritardo$part") else json.optInt("ritardo")
                    val time = if (done) f.getLong(real) else f.getLong(planned) + late * 60000L
                    stop.put(k, hour(utc().format(Date(time)))).put(k + "Plan", hour(utc().format(Date(f.getLong(planned)))))
                        .put(k + "Ms", time).put(k + "Real", done)
                    if (done || detected) stop.put(k + "Late", late)
                }
            }
            val track = listOf("binarioEffettivoPartenzaDescrizione", "binarioEffettivoArrivoDescrizione",
                "binarioProgrammatoPartenzaDescrizione", "binarioProgrammatoArrivoDescrizione")
                .firstOrNull { !f.isNull(it) }?.let { f.optString(it) } ?: ""
            out.put(stop.put("trk", track))
        }
        val seen = if (json.isNull("stazioneUltimoRilevamento")) "--" else json.optString("stazioneUltimoRilevamento")
        val status = if (seen == "--") "Treno non ancora rilevato"
            else "Ritardo ${json.optInt("ritardo")} min · ultimo rilevamento: $seen"
        return status to out.toString()
    }
    throw Exception("treno non trovato su ViaggiaTreno")
}

private fun plain(name: String) = name.uppercase(Locale.ITALIAN).filter { it.isLetterOrDigit() }

/** Copia sulle fermate i dati di ViaggiaTreno con lo stesso nome. Restituisce l'ultimo ritardo noto. */
private fun mergeLive(stops: JSONArray, live: JSONArray): Int? {
    val byName = live.objects().associateBy { plain(it.optString("n")) }
    var delay: Int? = null
    stops.objects().forEach { stop ->
        val found = byName[plain(stop.optString("n"))] ?: return@forEach
        listOf("arr", "dep").forEach { k ->
            if (found.has(k + "Late")) {
                listOf(k, k + "Plan", k + "Late", k + "Ms", k + "Real").forEach { key -> if (found.has(key)) stop.put(key, found.get(key)) }
                if (delay == null || found.optBoolean(k + "Real")) delay = found.getInt(k + "Late")
            }
        }
        if (found.optString("trk").isNotBlank()) stop.put("trk", found.getString("trk"))
    }
    return delay
}

suspend fun withLiveDelays(trips: List<Trip>): List<Trip> = coroutineScope {
    val now = System.currentTimeMillis()
    fun today(leg: Leg): Boolean {
        val start = JSONArray(leg.timeline).optJSONObject(0)?.optLong("depMs") ?: 0L
        return start in (now - 6 * 3600000L)..(now + 12 * 3600000L)
    }
    val wanted = trips.flatMap { it.legs }.filter { it.train && it.number.all { c -> c.isDigit() } && it.number.isNotEmpty() && today(it) }
        .distinctBy { it.number }.take(10)
    val results = wanted.map { leg ->
        async {
            leg.number to try {
                withTimeoutOrNull(20000) { trackTrain(leg.number, leg.boarding) }?.second
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }.awaitAll().toMap()
    trips.map { trip ->
        trip.copy(legs = trip.legs.map { leg ->
            val live = results[leg.number]
            if (!leg.train || live == null || !today(leg)) leg else {
                val stops = JSONArray(leg.timeline)
                val late = mergeLive(stops, JSONArray(live))
                if (late == null) leg else leg.copy(
                    timeline = stops.toString(),
                    title = leg.title + if (late > 0) " (+$late min)" else if (late < 0) " ($late min)" else " (in orario)",
                    warning = leg.warning.replace("Solo orario programmato", "Ritardo da ViaggiaTreno")
                )
            }
        })
    }
}
