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
import org.json.JSONArray
import org.json.JSONObject

data class Place(val label: String, val query: String, val detail: String = "")
data class Leg(val title: String, val detail: String, val warning: String, val points: String, val precision: Int, val color: String, val stops: String)
data class Trip(val summary: String, val arrival: Long, val legs: List<Leg>, val transfers: Int, val walk: Long)

private suspend fun get(path: String, params: Map<String, String>): String = withContext(Dispatchers.IO) {
    val q = params.entries.joinToString("&") { it.key + "=" + URLEncoder.encode(it.value, "UTF-8") }
    val c = URL("https://api.transitous.org/api/$path?$q").openConnection() as HttpURLConnection
    c.setRequestProperty("User-Agent", "ItaliaMove/0.2.0 (https://github.com/riki89-hub/italia-move)")
    c.connectTimeout = 15000
    c.readTimeout = 30000
    try {
        if (c.responseCode != 200) throw Exception("errore ${c.responseCode} dal servizio")
        c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
}

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

suspend fun searchPlaces(text: String, near: String?): List<Place> {
    val params = mutableMapOf("text" to text.trim(), "language" to "it", "numResults" to "20")
    if (near != null) {
        params["place"] = near
        params["placeBias"] = "3"
    }
    val words = text.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    return JSONArray(get("v1/geocode", params)).objects()
        .filter { it.optString("country") == "IT" }
        .sortedByDescending { p -> p.optString("type") == "STOP" && words.all { p.optString("name").lowercase().contains(it) } }
        .map { p ->
            val areas = p.optJSONArray("areas").objects()
            val town = areas.firstOrNull { it.optBoolean("default") }?.optString("name") ?: ""
            val region = areas.map { it.optString("name") }.filter { it != town && it != "Italia" }.take(2).joinToString(", ")
            val type = p.optString("type")
            val kind = when (type) { "STOP" -> "🚉 Fermata"; "ADDRESS" -> "🏠 Indirizzo"; else -> "📍 Luogo" }
            val name = p.getString("name") + (if (p.optString("houseNumber").isNotBlank()) " " + p.optString("houseNumber") else "")
            val query = if (type == "STOP") p.getString("id") else "${p.getDouble("lat")},${p.getDouble("lon")}"
            Place(name + (if (town.isNotBlank()) ", $town" else ""), query, "$kind · $region")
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
    else -> "Treno"
}

private fun modeColor(m: String) = when (m) {
    "WALK" -> "#9E9E9E"
    "BUS", "COACH" -> "#FF8A00"
    "TRAM" -> "#2EAD4B"
    "SUBWAY" -> "#E53935"
    "FERRY" -> "#00ACC1"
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
        if (middle.isNotEmpty()) info.add("Fermate intermedie:")
        middle.forEach { s ->
            val at = s.optString("arrival")
            info.add("  • " + (if (at.isNotBlank()) hour(at) + " " else "") + s.optString("name"))
        }
    }

    val stops = JSONArray()
    if (mode != "WALK") (listOf(origin) + middle + target).forEach {
        stops.put(JSONObject().put("a", it.optDouble("lat", 0.0)).put("o", it.optDouble("lon", 0.0)).put("n", it.optString("name")))
    }

    return Leg(
        "${hour(start)}${delay(start, l.optString("scheduledStartTime"))} " +
            (if (isBoat(mode, l.optString("agencyName"))) "Motobarca" else "${modeName(mode)} $number"),
        "$from → $to, arrivo ${hour(end)}${delay(end, l.optString("scheduledEndTime"))}" + info.joinToString("") { "\n" + it },
        warnings.joinToString("\n"),
        l.optJSONObject("legGeometry")?.optString("points") ?: "",
        l.optJSONObject("legGeometry")?.optInt("precision", 6) ?: 6,
        modeColor(mode),
        stops.toString()
    )
}

suspend fun planTrips(from: Place, to: Place, modes: Set<String>, time: Date?): List<Trip> {
    val wanted = modes.joinToString(",") {
        when (it) {
            "Treno" -> "HIGHSPEED_RAIL,LONG_DISTANCE,NIGHT_RAIL,REGIONAL_RAIL,SUBURBAN"
            "Bus" -> "BUS,COACH"
            "Metro" -> "SUBWAY"
            "Tram" -> "TRAM"
            else -> "FERRY"
        }
    }
    val params = mutableMapOf("fromPlace" to from.query, "toPlace" to to.query, "transitModes" to wanted, "numItineraries" to "8")
    if (time != null) params["time"] = utc().format(time)
    return JSONObject(get("v6/plan", params)).optJSONArray("itineraries").objects()
        .filter { i -> i.getJSONArray("legs").objects().none { it.optBoolean("cancelled") } }
        .map { i ->
            val minutes = i.getLong("duration") / 60
            val end = i.getString("endTime")
            Trip(
                "${hour(i.getString("startTime"))} – ${hour(end)} · ${minutes / 60} h ${minutes % 60} min · cambi: ${i.optInt("transfers")}",
                millis(end),
                i.getJSONArray("legs").objects().map { leg(it) },
                i.optInt("transfers"),
                i.getJSONArray("legs").objects().filter { it.optString("mode") == "WALK" }.sumOf { it.optLong("duration") }
            )
        }
        .sortedBy { it.arrival }
}

private fun isBoat(mode: String, agency: String) = mode == "FERRY" && agency.contains("Brindisi", true)

suspend fun nearbyStops(south: Double, west: Double, north: Double, east: Double): String {
    val list = JSONArray(get("v6/map/stops", mapOf("min" to "$south,$east", "max" to "$north,$west"))).objects()
    val out = JSONArray()
    list.take(300).forEach {
        out.put(JSONObject().put("n", it.optString("name")).put("id", it.optString("stopId"))
            .put("a", it.optDouble("lat", 0.0)).put("o", it.optDouble("lon", 0.0)))
    }
    return out.toString()
}

suspend fun departures(stopId: String): String {
    val json = JSONObject(get("v6/stoptimes", mapOf("stopId" to stopId, "n" to "8")))
    val lines = json.optJSONArray("stopTimes").objects().map {
        val time = it.getJSONObject("place").optString("departure")
        val mode = it.optString("mode")
        val name = if (isBoat(mode, it.optString("agencyName"))) "Motobarca"
            else modeName(mode) + " " + it.optString("routeShortName")
        (if (time.isNotBlank()) hour(time) + " " else "") + name + " → " + it.optString("headsign")
    }
    return if (lines.isEmpty()) "Nessun passaggio disponibile." else lines.joinToString("\n")
}
