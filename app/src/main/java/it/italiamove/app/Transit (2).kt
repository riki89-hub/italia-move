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

data class Place(val label: String, val query: String)
data class Leg(val title: String, val detail: String, val warning: String, val points: String, val precision: Int, val walk: Boolean)
data class Trip(val summary: String, val arrival: Long, val legs: List<Leg>)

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

suspend fun searchPlaces(text: String): List<Place> =
    JSONArray(get("v1/geocode", mapOf("text" to text, "language" to "it"))).objects()
        .filter { it.optString("country") == "IT" }
        .take(5)
        .map { p ->
            val area = p.optJSONArray("areas").objects().firstOrNull { it.optBoolean("default") }?.optString("name")
            val label = p.getString("name") + (if (area != null) ", $area" else "")
            val query = if (p.optString("type") == "STOP") p.getString("id")
                else "${p.getDouble("lat")},${p.getDouble("lon")}"
            Place(label, query)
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
    "BUS", "COACH" -> "Bus"
    "TRAM" -> "Tram"
    "SUBWAY" -> "Metro"
    "FERRY" -> "Nave"
    else -> "Treno"
}

private fun leg(l: JSONObject): Leg {
    val from = l.getJSONObject("from").getString("name").replace("START", "Partenza")
    val to = l.getJSONObject("to").getString("name").replace("END", "Destinazione")
    val start = l.getString("startTime")
    val end = l.getString("endTime")
    val mode = l.getString("mode")
    val warnings = l.optJSONArray("alerts").objects().map { it.optString("headerText") }.toMutableList()
    if (mode != "WALK" && !l.optBoolean("realTime")) warnings.add("Solo orario programmato")
    val info = mutableListOf<String>()
    if (mode != "WALK") {
        val number = l.optString("tripShortName")
        val towards = l.optString("headsign")
        val agency = l.optString("agencyName")
        val track = l.getJSONObject("from").optString("track")
        if (number.isNotBlank()) info.add("Corsa $number")
        if (towards.isNotBlank()) info.add("Direzione $towards")
        if (agency.isNotBlank()) info.add(agency)
        if (track.isNotBlank()) info.add("Binario $track")
        l.optJSONArray("intermediateStops").objects().forEach { s ->
            val at = s.optString("arrival")
            info.add("  • " + (if (at.isNotBlank()) hour(at) + " " else "") + s.optString("name"))
        }
    }
    val extra = info.joinToString("") { "\n" + it }
    return Leg(
        "${hour(start)}${delay(start, l.optString("scheduledStartTime"))} ${modeName(mode)} ${l.optString("routeShortName")}",
        "$from → $to, arrivo ${hour(end)}${delay(end, l.optString("scheduledEndTime"))}$extra",
        warnings.joinToString("\n"),
        l.optJSONObject("legGeometry")?.optString("points") ?: "",
        l.optJSONObject("legGeometry")?.optInt("precision", 6) ?: 6,
        mode == "WALK"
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
    val params = mutableMapOf("fromPlace" to from.query, "toPlace" to to.query, "transitModes" to wanted, "numItineraries" to "5")
    if (time != null) params["time"] = utc().format(time)
    return JSONObject(get("v6/plan", params)).optJSONArray("itineraries").objects()
        .filter { i -> i.getJSONArray("legs").objects().none { it.optBoolean("cancelled") } }
        .map { i ->
            val minutes = i.getLong("duration") / 60
            val end = i.getString("endTime")
            Trip(
                "${hour(i.getString("startTime"))} – ${hour(end)} · ${minutes / 60} h ${minutes % 60} min · cambi: ${i.optInt("transfers")}",
                millis(end),
                i.getJSONArray("legs").objects().map { leg(it) }
            )
        }
        .sortedBy { it.arrival }
}
