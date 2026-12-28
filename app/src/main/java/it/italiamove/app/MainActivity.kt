package it.italiamove.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.platform.LocalUriHandler
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private val Ink = Color(0xFF111827)
private val Grey: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val Blue = Color(0xFF2F7084)
private val BlackLime = darkColorScheme(primary = Color(0xFFC9F73A), onPrimary = Color(0xFF111111), secondaryContainer = Color(0xFF2E3618), onSecondaryContainer = Color(0xFFC9F73A),
    background = Color(0xFF000000), surface = Color(0xFF111111), surfaceVariant = Color(0xFF111111), onSurface = Color.White, onSurfaceVariant = Color(0xFFD8D8D8), onBackground = Color.White)

private val Soft = Color(0xFFF3F4F6)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Root() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItaliaMoveApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var fromPlace by remember { mutableStateOf<Place?>(null) }
    var toPlace by remember { mutableStateOf<Place?>(null) }
    var trips by remember { mutableStateOf(emptyList<Trip>()) }
    var selected by remember(trips) { mutableStateOf<Trip?>(null) }
    var message by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf("Cerca") }
    var modes by remember { mutableStateOf(setOf("Treno", "Bus", "Metro", "Tram", "Nave", "Funivia")) }
    var chosenTime by remember { mutableStateOf(false) }
    var timeText by remember { mutableStateOf("Parti adesso") }
    var near by remember { mutableStateOf<String?>(null) }
    val settings = remember { context.getSharedPreferences("opzioni", Context.MODE_PRIVATE) }
    var night by remember { mutableStateOf(settings.getBoolean("notte2", true)) }
    var mapCenter by remember { mutableStateOf<String?>(null) }
    var sort by remember { mutableStateOf("Standard") }
    var navTrip by remember(trips) { mutableStateOf<Trip?>(null) }
    val calendar = remember { Calendar.getInstance() }
    val prefs = remember { context.getSharedPreferences("viaggi", Context.MODE_PRIVATE) }
    var saved by remember { mutableStateOf(prefs.getString("recenti", "[]") ?: "[]") }
    var favourites by remember { mutableStateOf(prefs.getString("preferiti", "[]") ?: "[]") }
    fun isFavourite(): Boolean {
        val list = JSONArray(favourites)
        return (0 until list.length()).any { list.getJSONObject(it).let { r -> r.getString("aq") == fromPlace?.query && r.getString("bq") == toPlace?.query } }
    }
    fun toggleFavourite() {
        val a = fromPlace ?: return
        val b = toPlace ?: return
        favourites = if (isFavourite()) {
            val old = JSONArray(favourites)
            val kept = JSONArray()
            for (i in 0 until old.length()) {
                val r = old.getJSONObject(i)
                if (r.getString("aq") != a.query || r.getString("bq") != b.query) kept.put(r)
            }
            kept.toString()
        } else addRecent(favourites, a, b)
        prefs.edit().putString("preferiti", favourites).apply()
    }
    val recent = remember(saved) {
        val list = JSONArray(saved)
        (0 until list.length()).flatMap {
            val r = list.getJSONObject(it)
            listOf(Place(r.getString("a"), r.getString("aq")), Place(r.getString("b"), r.getString("bq")))
        }.distinctBy { it.query }.filter { it.label != "La mia posizione" }.take(3)
    }

    fun setFrom(p: Place) { fromPlace = p; from = p.label; trips = emptyList() }
    fun setTo(p: Place) { toPlace = p; to = p.label; trips = emptyList() }

    fun locate(fill: Boolean) {
        if (fill) message = "Cerco la tua posizione…"
        currentLocation(context) { loc ->
            if (loc != null) {
                near = "${loc.latitude},${loc.longitude}"
                if (fill) {
                    setFrom(Place("La mia posizione", "${loc.latitude},${loc.longitude}"))
                    message = ""
                }
            } else if (fill) {
                message = "Posizione non disponibile. Attiva il GPS e riprova."
            }
        }
    }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) { locate(navTrip == null && trips.isEmpty()) } else { message = "Permesso di posizione negato." }
    }
    LaunchedEffect(Unit) {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) locate(false)
    }

    fun search() {
        val a = fromPlace
        val b = toPlace
        trips = emptyList()
        if (a == null || b == null) { message = "Scegli partenza e arrivo tra i suggerimenti o sulla mappa."; return }
        if (modes.isEmpty()) { message = "Seleziona almeno un mezzo."; return }
        loading = true
        message = "Cerco i collegamenti…"
        val time = if (chosenTime) calendar.time else null
        scope.launch {
            try {
                val found = planTrips(a, b, modes, time)
                if (a == fromPlace && b == toPlace) {
                    trips = found
                    saved = addRecent(saved, a, b)
                    scope.launch {
                        val live = withLiveDelays(found)
                        if (trips === found && navTrip == null) trips = live
                    }
                    prefs.edit().putString("recenti", saved).apply()
                    message = if (found.isNotEmpty()) "" else if ("Nave" in modes) "Nessun collegamento trovato. I traghetti compaiono solo se la compagnia pubblica gli orari." else "Nessun collegamento trovato. Prova ad attivare anche i traghetti."
                } else message = ""
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Ricerca non riuscita: ${e.message}"
            } finally {
                loading = false
            }
        }
    }

    val lime = Color(0xFFC9F73A)
    val colors = if (night) darkColorScheme(primary = lime, onPrimary = Color(0xFF111111), secondaryContainer = Color(0xFF4C5730), onSecondaryContainer = lime,
            background = Color(0xFF161616), surface = Color(0xFF161616), surfaceVariant = Color(0xFF1C1C1C), surfaceContainerHighest = Color(0xFF464646), onSurfaceVariant = Color(0xFFDADADA), outline = Color(0xFF555555), onBackground = Color.White, onSurface = Color.White)
        else lightColorScheme(primary = Color(0xFF4F6B00), secondaryContainer = lime, background = Color.White, surface = Color.White, surfaceVariant = Soft, onSurfaceVariant = Color(0xFF374151), onBackground = Ink, onSurface = Ink)
    MaterialTheme(colorScheme = colors, shapes = Shapes(extraSmall = RoundedCornerShape(16.dp), small = RoundedCornerShape(20.dp),
        medium = RoundedCornerShape(26.dp), large = RoundedCornerShape(30.dp), extraLarge = RoundedCornerShape(36.dp))) {
        Scaffold(
            containerColor = colors.background,
            bottomBar = {
                NavigationBar(containerColor = if (night) Color(0xFF333333) else Color.White) {
                    listOf("Cerca", "Viaggi", "Avvisi", "Info").forEach { name ->
                        NavigationBarItem(selected = tab == name, onClick = { tab = name },
                            icon = { Box(Modifier.width(22.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (tab == name) colors.onSecondaryContainer else Color.Gray)) },
                            label = { Text(name) })
                    }
                }
            }
        ) { padding ->
            val ordered = when (sort) {
                            "Meno cambi" -> trips.sortedWith(compareBy<Trip> { it.transfers }.thenBy { it.duration }.thenBy { it.departure })
                            "Più veloce" -> trips.sortedWith(compareBy<Trip> { it.duration }.thenBy { it.transfers }.thenBy { it.departure })
                            else -> trips.sortedWith(compareBy<Trip> { it.arrival }.thenBy { it.transfers }.thenBy { it.duration })
                        }
                        val active = selected ?: ordered.firstOrNull()
                                    if (tab == "Cerca") BottomSheetScaffold(
                modifier = Modifier.padding(padding),
                sheetPeekHeight = if (navTrip != null) 0.dp else minOf(250, androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp / 3).dp,
                sheetContainerColor = if (night) Color(0xFF242424) else Color.White,
                sheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                sheetContentColor = colors.onBackground,
                sheetContent = {
                    Column(Modifier.fillMaxWidth().fillMaxHeight(0.88f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PlaceInput("Partenza", from, fromPlace, recent, near ?: mapCenter, { from = it; fromPlace = null; trips = emptyList() }, { setFrom(it) })
                        Row {
                            TextButton(onClick = {
                                askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            }) { Text("◎ La mia posizione") }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = {
                                val t = from; from = to; to = t
                                val p = fromPlace; fromPlace = toPlace; toPlace = p
                                trips = emptyList()
                            }) { Text("⇅ Inverti") }
                        }
                        PlaceInput("Arrivo", to, toPlace, recent, near ?: mapCenter, { to = it; toPlace = null; trips = emptyList() }, { setTo(it) })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                if (!chosenTime) calendar.timeInMillis = System.currentTimeMillis()
                                DatePickerDialog(context, { _, y, m, d ->
                                    calendar.set(y, m, d)
                                    TimePickerDialog(context, { _, h, min ->
                                        calendar.set(Calendar.HOUR_OF_DAY, h)
                                        calendar.set(Calendar.MINUTE, min)
                                        chosenTime = true
                                        timeText = SimpleDateFormat("dd MMM, HH:mm", Locale.ITALIAN).format(calendar.time)
                                    }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true).show()
                                }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show()
                            }) { Text(timeText) }
                            if (chosenTime) TextButton(onClick = { chosenTime = false; timeText = "Parti adesso" }) { Text("Adesso") }
                        }
                        val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 500
                        Row(if (narrow) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(Triple("Treno", "🚆", Icons.Default.Train), Triple("Bus", "🚌", Icons.Default.DirectionsBus), Triple("Metro", "🚇", Icons.Default.Subway),
                                Triple("Tram", "🚊", Icons.Default.Tram), Triple("Nave", "⛴", Icons.Default.DirectionsBoat),
                                Triple("Funivia", "🚠", Icons.Default.Terrain)).forEach { (m, mark, picture) ->
                                val on = m in modes
                                val ink = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                val best = trips.filter { trip -> trip.legs.any { it.badge.startsWith(mark) } }.minByOrNull { it.arrival }
                                Column(
                                    (if (narrow) Modifier.width(80.dp) else Modifier.weight(1f)).height(104.dp).clip(RoundedCornerShape(22.dp))
                                        .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { modes = if (on) modes - m else modes + m },
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                                ) {
                                    Icon(picture, contentDescription = m, tint = ink, modifier = Modifier.size(32.dp))
                                    Text(m, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(best?.summary?.substringAfter(" · ")?.substringBefore(" · ")?.replace(" min", "")?.replace(" h ", "h ") ?: "—", color = ink, fontSize = 12.sp)
                                }
                            }
                        }
                        active?.let { trip ->
                            val stops = trip.legs.sumOf { (JSONArray(it.stops).length() - 2).coerceAtLeast(0) }
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFFD9F79A)).padding(vertical = 18.dp)) {
                                listOf("Arrivo" to trip.summary.substringBefore(" · ").substringAfter("– "), "Fermate" to "$stops", "Cambi" to "${trip.transfers}").forEach { (name, value) ->
                                    Column(Modifier.weight(1f), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                        Text(name, color = Color(0xFF111111), fontSize = 13.sp)
                                        Text(value, color = Color(0xFF111111), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        Button(onClick = { search() }, enabled = !loading, modifier = Modifier.fillMaxWidth().height(54.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)) {
                            Text("Cerca percorso", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                        if (message.isNotBlank()) Text(message, color = Grey)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Standard", "Più veloce", "Meno cambi").forEach { name ->
                                FilterChip(selected = sort == name, onClick = { sort = name; selected = null }, label = { Text(name) })
                            }
                        }
                        ordered.forEach { trip -> MaterialTheme(colorScheme = BlackLime) { CompositionLocalProvider(LocalContentColor provides Color.White) { TripCard(trip, trip == active, isFavourite(), { toggleFavourite() }, {
                            selected = trip
                            navTrip = trip
                            if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
                                askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }) { selected = trip } } } }
                    
                        Spacer(Modifier.height(120.dp))
                    }
                }
            ) {
                Box(Modifier.fillMaxSize()) {
                MapCard(night, navTrip, { navTrip = null }, active, near, fromPlace, toPlace, { mapCenter = it }) { isFrom, lat, lon, name ->
                    val p = Place(name, "$lat,$lon", "", lat, lon)
                    if (isFrom) setFrom(p) else setTo(p)
                }
                if (navTrip == null) FilledIconButton(
                    onClick = { night = !night; settings.edit().putBoolean("notte2", night).apply() },
                    modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(14.dp).size(52.dp)
                ) { Icon(if (night) Icons.Default.LightMode else Icons.Default.DarkMode, contentDescription = "Giorno o notte") }
                }
            } else Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(if (tab == "Cerca") "Dove andiamo?" else tab, fontSize = 30.sp, fontWeight = FontWeight.Black)
                when (tab) {
                    "Viaggi" -> {
                        listOf("★ Preferiti" to favourites, "Recenti" to saved).forEach { (title, json) ->
                        val list = JSONArray(json)
                        Text(title, fontWeight = FontWeight.Bold)
                        if (list.length() == 0) Text("Ancora nessuna tratta.", color = Grey)
                        for (i in 0 until list.length()) {
                            val r = list.getJSONObject(i)
                            OutlinedButton(onClick = {
                                setFrom(Place(r.getString("a"), r.getString("aq")))
                                setTo(Place(r.getString("b"), r.getString("bq")))
                                message = "Premi Cerca percorso per orari aggiornati."
                                tab = "Cerca"
                            }, modifier = Modifier.fillMaxWidth()) { Text(r.getString("a") + " → " + r.getString("b")) }
                        }
                        }
                    }
                    "Avvisi" -> {
                        val alerts = trips.flatMap { it.legs }
                            .filter { it.title.contains("(+") || it.detail.contains("(+") || it.warning.replace("Solo orario programmato", "").isNotBlank() }
                            .distinct()
                        if (alerts.isEmpty()) Text("Nessun avviso nell'ultima ricerca. Non tutti gli operatori li pubblicano.", color = Grey)
                        alerts.forEach { Text(it.title + "\n" + it.detail.substringBefore("\n") + "\n" + it.warning) }
                    }
                    else -> {
                        AboutAndLegal()
                        OutlinedButton(onClick = { saved = "[]"; prefs.edit().remove("recenti").apply() }) { Text("Cancella ricerche recenti") }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceInput(label: String, text: String, chosen: Place?, recent: List<Place>, near: String?, onText: (String) -> Unit, onPick: (Place) -> Unit) {
    var list by remember { mutableStateOf(emptyList<Place>()) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(text, chosen, near) {
        list = emptyList()
        error = ""
        if (chosen == null && text.trim().length >= 3) {
            delay(250)
            try {
                list = searchPlaces(text, near)
                if (list.isEmpty()) error = "Nessun luogo trovato. Aggiungi la città."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Suggerimenti non disponibili: ${e.message}"
            }
        }
    }
    OutlinedTextField(value = text, onValueChange = onText, label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth())
    if (error.isNotEmpty()) Text(error, color = Grey, fontSize = 12.sp)
    val shown = if (chosen == null && text.isBlank()) recent else list
    shown.forEach { p ->
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable { onPick(p) }.padding(10.dp)) {
            Text(p.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(p.detail.ifBlank { "🕘 Recente" }, color = Grey, fontSize = 12.sp)
        }
    }
}

@Composable
private fun TripCard(trip: Trip, active: Boolean, favourite: Boolean, onFavourite: () -> Unit, onStart: () -> Unit, onSelect: () -> Unit) {
    val uri = LocalUriHandler.current
    var open by remember(trip) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(if (active) (if (MaterialTheme.colorScheme.background == Color.White) Color(0xFFEEF8CC) else Color(0xFF2E351D)) else MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onSelect).padding(16.dp)) {
        Text(trip.summary.substringAfter(" · ").substringBefore(" · "), fontSize = 34.sp, fontWeight = FontWeight.Medium)
        Text(trip.summary.substringBefore(" · ") + " · " + trip.summary.substringAfterLast(" · "), color = Grey, fontSize = 14.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            trip.legs.forEach { leg ->
                val walk = leg.badge == "🚶"
                Text(leg.badge, color = if (walk) Color.Gray else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = leg.url.startsWith("http")) { runCatching { uri.openUri(leg.url) } }.background(if (walk) Color.Transparent else Color(android.graphics.Color.parseColor(leg.color))).padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
        if (open) trip.legs.forEach { leg ->
            val tint = Color(android.graphics.Color.parseColor(leg.color))
            Row(Modifier.height(IntrinsicSize.Min).padding(bottom = 6.dp)) {
                Box(Modifier.width(6.dp).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(tint))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(leg.title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(leg.detail, color = Grey, fontSize = 13.sp)
                    if (leg.warning.isNotBlank()) Text(leg.warning, color = if (MaterialTheme.colorScheme.background == Color.White) Color(0xFF92400E) else Color(0xFFFFC266), fontSize = 12.sp)
                }
            }
        }
        TextButton(onClick = onFavourite) { Text(if (favourite) "★ Tratta preferita" else "☆ Salva tra i preferiti") }
        val fares = trip.legs.mapNotNull { it.price }
        val others = trip.legs.count { it.badge != "🚶" && it.price == null }
        Text(if (fares.isEmpty()) "Prezzo non calcolabile: tocca il mezzo per il sito"
            else "Stima treni: " + String.format(Locale.ITALIAN, "%.2f €", fares.sum()) + (if (others > 0) " + altre tratte escluse" else ""),
            fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (open) {
            trip.legs.filter { it.badge != "🚶" }.forEach { Timeline(it) }
            trip.legs.filter { it.number.isNotBlank() }.forEach { Tracker(it) }
        }
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("▶ Avvia navigazione", fontWeight = FontWeight.Bold) }
        TextButton(onClick = { open = !open; onSelect() }) { Text(if (open) "Nascondi dettagli" else "Fermate e dettagli") }
    }
}

@Composable
private fun Timeline(leg: Leg) {
    val tint = Color(0xFFC9F73A)
    val stops = JSONArray(leg.timeline)
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(15000); now = System.currentTimeMillis() } }
    val count = stops.length()
    if (count == 0) return
    fun at(i: Int, first: String, second: String): Long = stops.getJSONObject(i).let { it.optLong(first + "Ms", it.optLong(second + "Ms")) }
    var last = -1
    for (i in 0 until count) if (at(i, "dep", "arr") in 1..now) last = i
    val part = if (last < 0 || last >= count - 1) 0f else {
        val begin = at(last, "dep", "arr")
        ((now - begin).toFloat() / (at(last + 1, "arr", "dep") - begin).coerceAtLeast(1)).coerceIn(0f, 1f)
    }
    val done = if (count < 2) 0f else ((last.coerceAtLeast(0) + part) / (count - 1))
    Column(Modifier.padding(top = 10.dp)) {
        Text(leg.badge, color = tint, fontWeight = FontWeight.Bold)
        LinearProgressIndicator(progress = { done }, color = tint, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).height(8.dp))
        for (i in 0 until count) {
            val stop = stops.getJSONObject(i)
            val passed = i <= last
            val key = if (stop.has("arr") && i > 0) "arr" else "dep"
            Row(Modifier.height(IntrinsicSize.Min)) {
                Column(Modifier.width(18.dp).fillMaxHeight(), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    Box(Modifier.size(14.dp).clip(RoundedCornerShape(7.dp)).background(if (passed) tint else Color.Gray))
                    if (i < count - 1) Column(Modifier.width(6.dp).weight(1f).background(Color.Gray)) {
                        val fill = if (i < last) 1f else if (i == last) part else 0f
                        if (fill > 0f) Box(Modifier.fillMaxWidth().fillMaxHeight(fill).background(tint))
                    }
                }
                Column(Modifier.weight(1f).padding(start = 10.dp, bottom = 14.dp)) {
                    Text(stop.optString("n"), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    val late = if (stop.has(key + "Late")) stop.getInt(key + "Late") else null
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.Black).padding(8.dp)) {
                        val third = if (stop.optBoolean(key + "Real")) "Effettivo" else if (late == null) "Orario" else if (passed) "Stimato" else "Nuovo"
                        listOf(
                            "Previsto" to stop.optString(key + "Plan", stop.optString(key)),
                            (if ((late ?: 0) < 0) "Anticipo" else "Ritardo") to (late?.let { if (it > 0) "+$it min" else "$it min" } ?: "n.d."),
                            third to stop.optString(key)
                        ).forEachIndexed { n, (label, value) ->
                            Column(Modifier.weight(1f), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                Text(label, color = Color(0xFFC9F73A), fontSize = 11.sp)
                                Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                    color = if (n == 1 && late != null) (if (late > 0) Color(0xFFFFB547) else Color(0xFFC9F73A)) else Color.White)
                            }
                        }
                    }
                    if (stop.optString("trk").isNotBlank()) Text("Binario / banchina " + stop.getString("trk"), color = Grey, fontSize = 12.sp)
                    if (i == last && i < count - 1) Text("In viaggio verso " + stops.getJSONObject(i + 1).optString("n") + " (posizione stimata)", color = tint, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun Tracker(leg: Leg) {
    val scope = rememberCoroutineScope()
    var status by remember(leg) { mutableStateOf("") }
    var stops by remember(leg) { mutableStateOf("") }
    OutlinedButton(onClick = {
        status = "Cerco il treno…"
        scope.launch {
            try {
                val result = trackTrain(leg.number, leg.boarding)
                status = result.first
                stops = result.second
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = "Tracciamento non disponibile: ${e.message}"
            }
        }
    }) { Text("📍 Traccia il treno ${leg.number} (ViaggiaTreno)") }
    if (status.isNotBlank()) Text(status, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    if (stops.isNotBlank()) Timeline(leg.copy(timeline = stops))
}

private class MapBridge(
    val pick: (Boolean, Double, Double, String) -> Unit,
    val street: (Double, Double) -> Unit,
    val loaded: () -> Unit,
    val area: (Double, Double, Double, Double) -> Unit,
    val stop: (String) -> Unit,
    val live: (Double, Double, Double, Double, Int) -> Unit,
    val route: (String) -> Unit,
    val navEnd: () -> Unit,
    val site: (String) -> Unit,
    val position: () -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    @JavascriptInterface
    fun point(isFrom: Boolean, lat: Double, lon: Double, name: String) { main.post { pick(isFrom, lat, lon, name) } }
    @JavascriptInterface
    fun address(lat: Double, lon: Double) { main.post { street(lat, lon) } }
    @JavascriptInterface
    fun ready() { main.post { loaded() } }
    @JavascriptInterface
    fun bounds(south: Double, west: Double, north: Double, east: Double) { main.post { area(south, west, north, east) } }
    @JavascriptInterface
    fun departuresOf(id: String) { main.post { stop(id) } }
    @JavascriptInterface
    fun moving(south: Double, west: Double, north: Double, east: Double, zoom: Int) { main.post { live(south, west, north, east, zoom) } }
    @JavascriptInterface
    fun stopNavigation() { main.post { navEnd() } }
    @JavascriptInterface
    fun askPosition() { main.post { position() } }
    @JavascriptInterface
    fun openSite(url: String) { main.post { site(url) } }
    @JavascriptInterface
    fun routeOf(id: String) { main.post { route(id) } }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun MapCard(night: Boolean, navTrip: Trip?, onStop: () -> Unit, trip: Trip?, near: String?, from: Place?, to: Place?, onCenter: (String) -> Unit, onPick: (Boolean, Double, Double, String) -> Unit) {
    val context = LocalContext.current
    val web = remember { arrayOfNulls<WebView>(1) }
    val points = JSONObject().put("a", lonLat(from)).put("b", lonLat(to)).toString()
    val latestPoints by rememberUpdatedState(points)
    val me = remember { arrayOfNulls<Location>(1) }
    fun pushMe() { me[0]?.let { web[0]?.evaluateJavascript("if(window.setMe)setMe(${it.longitude},${it.latitude},${if (it.hasBearing()) it.bearing else -1f})", null) } }
    var permissionAnswer by remember { mutableStateOf(0) }
    val allowed = permissionAnswer >= 0 && context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    DisposableEffect(Unit) {
        val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        var sent = 0L
        val compass = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val now = System.currentTimeMillis()
                if (now - sent < 150) return
                sent = now
                val raw = FloatArray(9)
                val turned = FloatArray(9)
                val angles = FloatArray(3)
                SensorManager.getRotationMatrixFromVector(raw, event.values)
                @Suppress("DEPRECATION")
                val rotation = (context as? ComponentActivity)?.windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0
                val (x, y) = when (rotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(raw, x, y, turned)
                SensorManager.getOrientation(turned, angles)
                val north = me[0]?.let { GeomagneticField(it.latitude.toFloat(), it.longitude.toFloat(), it.altitude.toFloat(), now).declination } ?: 0f
                val heading = (Math.toDegrees(angles[0].toDouble()) + north + 360) % 360
                web[0]?.evaluateJavascript("if(window.setHeading)setHeading($heading)", null)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)?.let { sensors.registerListener(compass, it, SensorManager.SENSOR_DELAY_UI) }
        onDispose { sensors.unregisterListener(compass) }
    }
    DisposableEffect(allowed) {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val old = me[0]
                if (old != null && location.accuracy > 60f && old.accuracy < location.accuracy && location.time - old.time < 10000) return
                me[0] = location
                pushMe()
            }
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("Richiesto su Android vecchi")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        if (allowed) listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).forEach { provider ->
            runCatching { manager.requestLocationUpdates(provider, 1000L, 0f, listener, Looper.getMainLooper()) }
        }
        onDispose { manager.removeUpdates(listener) }
    }
    val current by rememberUpdatedState(onPick)
    val center by rememberUpdatedState(onCenter)
    val scope = rememberCoroutineScope()
    val legs = JSONArray()
    trip?.legs?.forEach { legs.put(JSONObject().put("p", it.points).put("n", it.precision).put("c", it.color).put("s", JSONArray(it.stops))) }
    val start = remember(night) { near?.split(",")?.let { "[${it[1]},${it[0]}]" } }
    val trip64 = legs.toString()
    val bottom = if (navTrip != null) 0 else minOf(250, androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp / 3)
    val latestBottom by rememberUpdatedState(bottom)
    val navJson = JSONArray().also { arr -> navTrip?.legs?.forEach { arr.put(JSONObject(it.nav)) } }.toString()
    val latestNav by rememberUpdatedState(navJson)
    val stopNav by rememberUpdatedState(onStop)
    val siteOpener = LocalUriHandler.current
    val askHere = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) { permissionAnswer++ }
        else { web[0]?.evaluateJavascript("status('Permesso di posizione negato. Puoi attivarlo nelle impostazioni.')", null) }
    }
    val centre by rememberUpdatedState({
        if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            web[0]?.evaluateJavascript("status('Cerco la posizione: controlla che il GPS sia attivo.')", null)
        } else {
            askHere.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    })
    val latestTrip by rememberUpdatedState(trip64)
    val html = mapHtml(start ?: "[12.5,42]", if (start == null) "4.5" else "15", "liberty")
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val view = WebView(ctx)
            view.layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
            view.settings.javaScriptEnabled = true
            view.settings.domStorageEnabled = true
            var asked = 0
            var applied = 0
            view.addJavascriptInterface(MapBridge(
                { f, lat, lon, name -> current(f, lat, lon, name) },
                { lat, lon ->
                    scope.launch {
                        val name = try { streetName(lat, lon) }
                        catch (x: CancellationException) { throw x }
                        catch (x: Exception) { "Via non disponibile" }
                        view.evaluateJavascript("showAddress(" + JSONObject.quote(name) + ")", null)
                    }
                },
                {
                    view.evaluateJavascript("setInsets($latestBottom);setPoints($latestPoints);setTrip($latestTrip);setNav($latestNav)", null)
                    pushMe()
                },
                { south, west, north, east ->
                    center("${(south + north) / 2},${(west + east) / 2}")
                    if (north - south < 0.08) scope.launch {
                        try {
                            view.evaluateJavascript("showStops(" + nearbyStops(south, west, north, east) + ")", null)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            view.evaluateJavascript("failed(" + JSONObject.quote("Fermate non disponibili: ${e.message}") + ")", null)
                        }
                    }
                },
                { id ->
                    scope.launch {
                        val text = try {
                            departures(id)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            "[]"
                        }
                        view.evaluateJavascript("showTimes(" + text + ")", null)
                    }
                },
                { so, w, no, e, z ->
                    val number = ++asked
                    scope.launch {
                        try {
                            val found = vehicles(so, w, no, e, z)
                            if (number > applied) {
                                applied = number
                                view.evaluateJavascript("showVehicles($found);vehiclesOk($found.length)", null)
                            }
                        }
                        catch (x: CancellationException) { throw x }
                        catch (x: Exception) { view.evaluateJavascript("failed(" + JSONObject.quote("Mezzi non disponibili: ${x.message}") + ")", null) }
                    }
                },
                { id ->
                    scope.launch {
                        try { view.evaluateJavascript("showRoute(" + tripRoute(id) + ")", null) }
                        catch (x: CancellationException) { throw x }
                        catch (x: Exception) { android.util.Log.w("ItaliaMove", "Tratta", x) }
                    }
                }
,
                { stopNav() },
                { url -> if (url.startsWith("http")) runCatching { siteOpener.openUri(url) } },
                { centre() }
            ), "Android")
            web[0] = view
            view.setOnTouchListener { v, _ -> v.parent.requestDisallowInterceptTouchEvent(true); false }
            view
        },
        update = { view ->
            if (view.tag != html) {
                view.tag = html
                view.loadDataWithBaseURL("https://github.com/riki89-hub/italia-move", html, "text/html", "UTF-8", null)
            }
            view.evaluateJavascript("if(window.setInsets)setInsets($bottom)", null)
            view.evaluateJavascript("if(window.setTrip){setPoints($points);setTrip($trip64);setNav($navJson)}", null)
        }
    )
}

private fun lonLat(p: Place?): Any {
    if (p == null) return JSONObject.NULL
    val parts = p.query.split(",")
    val lat = p.lat ?: parts.getOrNull(0)?.toDoubleOrNull()
    val lon = p.lon ?: parts.getOrNull(1)?.toDoubleOrNull()
    return if (lat == null || lon == null) JSONObject.NULL else JSONArray().put(lon).put(lat)
}

private fun mapHtml(center: String, zoom: String, look: String) = """
<!doctype html><html><head>
<meta name="viewport" content="width=device-width, initial-scale=1">
<link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/maplibre-gl@4.7.1/dist/maplibre-gl.css">
<script src="https://cdn.jsdelivr.net/npm/maplibre-gl@4.7.1/dist/maplibre-gl.js"></script>
<style>html,body,#m{height:100%;margin:0}body{font-family:sans-serif}.maplibregl-popup-content{border-radius:18px;padding:14px;box-shadow:0 6px 24px #0003;min-width:190px}button{display:block;width:100%;margin:6px 0;padding:12px;border:0;border-radius:24px;background:#2F7084;color:#fff;font-size:15px;font-weight:bold}button+button{background:#C0563F}.t{max-height:220px;overflow:auto}.r{display:flex;gap:8px;align-items:center;padding:5px 0}.g,.v{color:#fff;border-radius:6px;padding:3px 7px;font-weight:bold;white-space:nowrap}.v{border:2px solid #fff;border-radius:14px;font-size:12px}.card{position:fixed;top:12px;left:12px;right:12px;max-width:420px;background:#fff;color:#111;border-radius:18px;padding:14px;box-shadow:0 6px 24px #0004;z-index:9}.i{white-space:pre-line;margin:6px 0 10px}.x{float:right;font-size:20px;padding:0 6px}.me{width:18px;height:18px;border-radius:50%;background:#1A73E8;border:3px solid #fff;box-shadow:0 0 0 8px #1a73e833}button.go{position:fixed;right:12px;top:12px;width:48px;height:48px;border-radius:24px;background:#fff;color:#1A73E8;font-size:24px;box-shadow:0 2px 8px #0004;padding:0}.maplibregl-popup-content{background:#333333;color:#fff}.maplibregl-popup-tip{border-top-color:#333333!important;border-bottom-color:#333333!important}button{background:#C9F73A;color:#111}button+button{background:#fff;color:#111}.card{background:#d9f79a;color:#111;border-radius:28px}button.go{background:#333333;color:#C9F73A}.nav{position:fixed;left:10px;right:70px;top:10px;background:#111;color:#fff;border-radius:22px;padding:14px;z-index:8}.nav .big{font-size:20px;font-weight:bold}.nav .sub{color:#C9F73A;margin:4px 0}.nav button{display:inline-block;width:auto;padding:8px 16px;margin:4px 8px 0 0}.card button.site{float:right;width:auto;margin:0 8px 0 0;padding:6px 14px;background:#111;color:#C9F73A}.nav,.foot,.card,.maplibregl-popup-content,button.go{backdrop-filter:blur(18px) saturate(1.8);-webkit-backdrop-filter:blur(18px) saturate(1.8);border:1px solid #ffffff66;border-radius:30px}
.nav{right:10px;left:10px;background:#111111b3;padding:16px 16px 14px 76px}.turn{position:absolute;left:18px;top:18px;font-size:44px;color:#C9F73A}
.card{background:#d9f79ac7}.maplibregl-popup-content{background:#222222c4}button.go{background:#222222b3;top:auto;bottom:270px}button{border-radius:30px}
.foot{position:fixed;left:14px;right:14px;bottom:18px;display:flex;justify-content:space-around;text-align:center;background:#d9f79ab8;color:#111;padding:14px;z-index:8}.foot small{display:block}.foot b{font-size:22px}
button.again{position:fixed;left:14px;bottom:110px;width:auto;padding:10px 18px;display:none;z-index:8}
.me{width:22px;height:22px;border-radius:50%;background:#1A73E8;border:4px solid #fff;box-shadow:0 0 0 10px #1a73e82e}
.me.dir::before{content:'';position:absolute;left:-29px;top:-52px;width:72px;height:56px;background:linear-gradient(#1a73e800,#1a73e899);clip-path:polygon(0 0,100% 0,50% 100%)}
.me.dir::after{content:'';position:absolute;left:0;top:-13px;border:7px solid transparent;border-top:0;border-bottom:11px solid #1A73E8}
.card{right:auto;width:320px;max-width:85%;background:#fffffff0}.card .t{max-height:62vh}.tl{position:relative;border-left:3px solid #2F7084;margin-left:6px;padding:0 0 12px 16px}.tl::before{content:"";position:absolute;left:-7px;top:3px;width:11px;height:11px;border-radius:6px;background:#2F7084}.nm{font-weight:bold}.tm{font-size:13px;color:#666}.veil{position:fixed;inset:0;background:#0008;z-index:20;display:flex;align-items:center;justify-content:center}.modal{width:88%;max-width:420px;max-height:88%;overflow:auto;background:#fff;color:#111;border-radius:30px;padding:20px}.mt{font-size:19px;font-weight:bold}.modal .list{max-height:36vh;overflow:auto}.modal .r{display:flex;gap:10px;align-items:center;padding:6px 0}.mid{flex:1}.when{text-align:right;font-size:13px}.modal button.plain{background:#fff;color:#2F7084;border:1px solid #ddd}.two{display:flex;gap:8px}.two button{flex:1}@media(max-width:600px){.card{left:10px;right:10px;width:auto;max-width:none;top:80px}.nav{padding-left:58px}.turn{font-size:30px;left:14px}.nav .big{font-size:16px}.foot b{font-size:17px}.modal{width:94%;padding:16px}button.go{bottom:auto;top:80px}}@media(max-height:520px){button.go{bottom:auto;top:80px}button.again{bottom:90px}}.chip{position:fixed;left:12px;top:12px;max-width:70%;background:#111d;color:#fff;border-radius:20px;padding:9px 14px;font-size:13px;z-index:7;display:none}:root{--sheet:200px}.veil{box-sizing:border-box;padding:10px 0 calc(var(--sheet) + 10px)}.modal{max-height:100%;box-sizing:border-box}
.mh{position:sticky;top:-16px;background:#fff;display:flex;align-items:center;gap:10px;padding:6px 0;z-index:2}.mh .mt{flex:1}.modal button.cross{width:44px;height:44px;flex:none;margin:0;padding:0;border-radius:22px;background:#eee;color:#111;font-size:20px}
.card{max-height:calc(100% - var(--sheet) - 96px);overflow:auto}.x{min-width:40px;min-height:40px;text-align:center}button.go{top:auto;bottom:calc(var(--sheet) + 12px)}
@media(max-width:600px){.maplibregl-popup{position:fixed!important;top:auto!important;left:12px!important;right:12px;bottom:calc(var(--sheet) + 10px);transform:none!important;max-width:none!important;z-index:15}.maplibregl-popup-tip{display:none}.maplibregl-popup-content{max-height:45vh;overflow:auto}button.go{top:auto;bottom:calc(var(--sheet) + 12px)}.modal .list{max-height:24vh}.card .t{max-height:none}}
@media(max-height:520px){button.go{top:80px;bottom:auto}}.card{transition:transform .25s}.card.away{transform:translateX(-120%)}.card button.hide{width:auto;margin:0 0 8px;padding:8px 14px;background:#111;color:#C9F73A}button.tab{position:fixed;left:0;top:40%;width:auto;padding:14px 16px;border-radius:0 26px 26px 0;display:none;z-index:10}.gr{display:flex;text-align:center;background:#eee;color:#111;border-radius:14px;padding:6px 2px;margin:4px 0}.gr div{flex:1}.gr small{display:block;font-size:11px;color:#555}.pb{height:8px;background:#ccc;border-radius:4px;margin:8px 0 12px}.pb div{height:8px;border-radius:4px;background:#2F7084}.tl{border-left-color:#bbb}.tl:not(.on)::before{background:#bbb}.tl i{position:absolute;left:-3px;top:0;width:3px;background:#2F7084}.pin{background:#111;color:#C9F73A}input{width:100%;box-sizing:border-box;padding:11px;border-radius:20px;border:1px solid #999;font-size:15px;margin-top:6px}.gr{background:#000;color:#fff;border:1px solid #C9F73A55}.gr small{color:#C9F73A}.card,.modal,.maplibregl-popup-content{background:#111;color:#fff;border:1px solid #C9F73A66}.mh{background:#111}.tm,.modal .tm,.card .tm{color:#bbb}.pb{background:#333}.pb div,.tl i,.tl.on::before{background:#C9F73A}.tl{border-left-color:#444}.tl:not(.on)::before{background:#555}.modal button.plain{background:#000;color:#C9F73A;border-color:#C9F73A55}.modal button.cross{background:#222;color:#fff}.maplibregl-popup-tip{border-top-color:#111!important;border-bottom-color:#111!important}input{background:#000;color:#fff;border-color:#C9F73A}</style></head><body><div id="m"></div><script>
if(!window.maplibregl)document.getElementById('m').textContent='Mappa non caricata: controlla la connessione.';
var map=new maplibregl.Map({container:'m',style:'https://tiles.openfreemap.org/styles/$look',center:$center,zoom:$zoom,pitch:0,fadeDuration:0,clickTolerance:12,pixelRatio:Math.min(window.devicePixelRatio||1,1.5),dragRotate:false,pitchWithRotate:false});
var near=[],timer,box2;
function showStops(a){near=a;var s=map.getSource('near');if(s)s.setData(geo(a))}
function geo(a){return{type:'FeatureCollection',features:a.map(function(x){return{type:'Feature',properties:{n:x.n,id:x.id,k:x.k},geometry:{type:'Point',coordinates:[x.o,x.a]}}})}}
function el(tag,cls,text){var e=document.createElement(tag);if(cls)e.className=cls;if(text)e.textContent=text;return e}
function grid(plan,d,now,label){var g=el('div','gr'),known=d!==undefined&&d!==null;
[['Previsto',plan||'–'],[known&&d<0?'Anticipo':'Ritardo',known?(d>0?'+':'')+d+' min':'n.d.'],[known?label:'Orario',now||'–']].forEach(function(c,n){var e=el('div','');e.appendChild(el('small','',c[0]));var v=el('b','',c[1]);if(n==1&&known)v.style.color=d>0?'#FFB547':'#C9F73A';e.appendChild(v);g.appendChild(e)});return g}
var pins=[],store=[];try{store=JSON.parse(localStorage.getItem('punti')||'[]')}catch(e){}
function keep(){try{localStorage.setItem('punti',JSON.stringify(store))}catch(e){status('Impossibile salvare il punto')}drawPins()}
function drawPins(){pins.forEach(function(m){m.remove()});pins=store.map(function(p,i){var e=el('div','v pin','★ '+p.n);
e.onclick=function(ev){ev.stopPropagation();var b=el('div','');b.appendChild(el('b','',p.n));var pop=new maplibregl.Popup().setLngLat([p.o,p.a]).setDOMContent(b).addTo(map);
[['● Parti da qui',true],['⚑ Arriva qui',false]].forEach(function(c){var x=el('button','',c[0]);x.onclick=function(){Android.point(c[1],p.a,p.o,p.n);pop.remove()};b.appendChild(x)});
var del=el('button','','Elimina punto');del.onclick=function(){store.splice(i,1);pop.remove();keep()};b.appendChild(del)};
return new maplibregl.Marker({element:e,anchor:'bottom'}).setLngLat([p.o,p.a]).addTo(map)})}
function showTimes(a){if(!box2)return;box2.textContent=a.length?'':'Nessun passaggio disponibile.';
a.forEach(function(x){var r=el('div','r'),g=el('span','g',x.l);g.style.background=x.c;r.appendChild(g);
var mid=el('div','mid');mid.appendChild(el('b','',x.h));mid.appendChild(el('div','tm',x.o));r.appendChild(mid);
box2.appendChild(r);box2.appendChild(grid(x.s||x.t,x.d===null?undefined:x.d,x.t,'Nuovo'));if(x.r&&x.r!=x.t)box2.appendChild(el('div','tm','Arrivo '+x.r))})}
function showStop(f){var id=f.properties.id,c=f.geometry.coordinates,name=f.properties.n;
var veil=el('div','veil'),m=el('div','modal');veil.appendChild(m);
function close(){veil.remove();box2=null}veil.onclick=function(e){if(e.target==veil)close()};
var head_=el('div','mh'),cross=el('button','cross','✕');cross.onclick=close;head_.appendChild(el('div','mt',name));head_.appendChild(cross);m.appendChild(head_);m.appendChild(el('div','tm',id));m.appendChild(el('div','tm','Partenze e arrivi'));
var list=el('div','list','Carico…');m.appendChild(list);box2=list;Android.departuresOf(id);
var full=el('button','plain','🕘 Orario completo');full.onclick=function(){box2=list;list.textContent='Carico…';Android.departuresOf(id+'|full')};m.appendChild(full);
m.appendChild(el('div','tm','Usa questa fermata come:'));var two=el('div','two');
[['↑ Partenza',true],['Arrivo ↓',false]].forEach(function(o){var b=el('button','plain',o[0]);b.onclick=function(){Android.point(o[1],c[1],c[0],name);close()};two.appendChild(b)});m.appendChild(two);
var x=el('button','plain','✕ Chiudi');x.onclick=close;m.appendChild(x);document.body.appendChild(veil)}
var cars=[],wait;
var marks={};
function showVehicles(a){var old=marks,by={};marks={};
a.forEach(function(v){var q=dec(v.p,5),len=[],tot=0;if(q.length<2)return;
for(var i=1;i<q.length;i++){var d=Math.hypot(q[i][0]-q[i-1][0],q[i][1]-q[i-1][1]);len.push(d);tot+=d}
v.q=q;v.len=len;v.tot=tot;(by[v.id]=by[v.id]||[]).push(v)});
cars=Object.keys(by).slice(0,80).map(function(k){var segs=by[k].sort(function(x,y){return x.d-y.d});return{id:k,segs:segs}});
cars.forEach(function(c){var m=old[c.id],v=c.segs[0];if(m){delete old[c.id]}else{var e=el('div','v',v.l);e.style.background=v.c;
e.onclick=function(ev){ev.stopPropagation();Android.routeOf(c.id)};m=new maplibregl.Marker({element:e}).setLngLat(v.q[0]).addTo(map)}marks[c.id]=m});
Object.keys(old).forEach(function(k){old[k].remove()});move()}
function move(){var now=Date.now();cars.forEach(function(c){var v=c.segs[0];
c.segs.forEach(function(x){if(x.d<=now)v=x});
var f=Math.min(1,Math.max(0,(now-v.d)/(v.a-v.d||1))),t=f*v.tot,i;
for(i=0;i<v.len.length-1&&t>v.len[i];i++)t-=v.len[i];var k=v.len[i]?t/v.len[i]:0,q=v.q;
marks[c.id].setLngLat([q[i][0]+(q[i+1][0]-q[i][0])*k,q[i][1]+(q[i+1][1]-q[i][1])*k])})}
setInterval(move,250);
var lastKey='',lastAt=0,chip;
function status(t){if(!chip){chip=el('div','chip');document.body.appendChild(chip)}chip.textContent=t;chip.style.display=t&&!bar?'block':'none'}
function hint(){var z=map.getZoom();status(z<11?'Ingrandisci: per ora solo traghetti, niente fermate':z<13?'Ingrandisci per vedere fermate e banchine':'')}
function vehiclesOk(n){hint();if(!n&&map.getZoom()>=13)status('Nessun mezzo con orari in corso in questa zona')}
function failed(t){lastKey='';status(t+' · riprovo tra poco')}
function live(){clearTimeout(wait);wait=setTimeout(function(){if(!ready)return;var c=map.getCenter(),z=Math.floor(map.getZoom());hint();
if(z<7){showVehicles([]);return}
var key=z+' '+c.lat.toFixed(2)+' '+c.lng.toFixed(2);if(key==lastKey&&Date.now()-lastAt<25000)return;lastKey=key;lastAt=Date.now();
var h=Math.min(4,500/Math.pow(2,z));Android.moving(c.lat-h,c.lng-h*1.4,c.lat+h,c.lng+h*1.4,z)},700)}
setInterval(function(){live();if(ready)area()},30000);
var go=el('button','go','◎');go.onclick=function(){if(mePos)map.flyTo({center:mePos,zoom:15});else{wantMe=true;Android.askPosition()}};document.body.appendChild(go);
function showNote(){var n=el('div','card','Posizione non ancora disponibile: attiva il GPS e tocca «La mia posizione» nel pannello.');document.body.appendChild(n);setTimeout(function(){n.remove()},3500)}
var card,tab;
function clearRoute(){['rt','rs'].forEach(function(id){if(map.getLayer(id))map.removeLayer(id);if(map.getSource(id))map.removeSource(id)});
stopLayers=stopLayers.filter(function(x){return x!='rs'});if(card)card.remove();if(tab)tab.remove()}
var ends=[],flags=[],meMark,mePos,addr,addrText='';
function setPoints(p){flags.forEach(function(m){m.remove()});flags=[];
[[p.a||ends[0],'Partenza','#C9F73A'],[p.b||ends[1],'Arrivo','#FFFFFF']].forEach(function(f){if(!f[0])return;
var e=el('div','v',f[1]);e.style.background=f[2];e.style.color='#111';flags.push(new maplibregl.Marker({element:e,anchor:'bottom'}).setLngLat(f[0]).addTo(map))})}
var nav=[],leg=0,step=0,bar,navKey='[]';
function metres(a,o,b,p){var x=(p-o)*Math.cos(a*Math.PI/180),y=b-a;return Math.hypot(x,y)*111320}
function setNav(n){var k=JSON.stringify(n);if(k==navKey)return;navKey=k;nav=n;leg=0;step=0;if(bar){bar.remove();foot.remove();again.remove();bar=null;map.easeTo({pitch:0,bearing:0,padding:{top:0,bottom:0,left:0,right:0}})}if(!n.length)return;
follow=true;path=[];pending.forEach(function(l){path=path.concat(dec(l.p,l.n))});
bar=el('div','nav');bar.appendChild(el('div','big'));bar.appendChild(el('div','sub'));
var next=el('button','','Avanti ▶');next.onclick=function(){leg=Math.min(leg+1,nav.length-1);step=0;guide()};bar.appendChild(next);
var end=el('button','','Chiudi');end.onclick=function(){Android.stopNavigation()};bar.appendChild(end);arrow=el('div','turn','↑');bar.appendChild(arrow);document.body.appendChild(bar);
foot=el('div','foot');['Arrivo','Distanza','Tempo'].forEach(function(t){var c=el('div','');c.appendChild(el('small','',t));c.appendChild(el('b','','–'));foot.appendChild(c)});document.body.appendChild(foot);
again=el('button','again','◎ Ricentra');again.onclick=function(){follow=true;again.style.display='none';camera(500)};document.body.appendChild(again);
if(mePos)setMe(mePos[0],mePos[1],-1);guide()}
var turns={LEFT:'gira a sinistra',RIGHT:'gira a destra',SLIGHTLY_LEFT:'tieni la sinistra',SLIGHTLY_RIGHT:'tieni la destra',HARD_LEFT:'svolta netta a sinistra',HARD_RIGHT:'svolta netta a destra',CONTINUE:'continua dritto',DEPART:'parti',UTURN_LEFT:'torna indietro',UTURN_RIGHT:'torna indietro'};
function guide(){if(!bar)return;var l=nav[leg];if(!l)return;
var left=mePos?metres(mePos[1],mePos[0],l.a,l.o):null;
if(left!==null&&left<(l.walk?25:150)&&leg<nav.length-1){leg++;step=0;return guide()}
var big,small;
if(l.walk){big='Cammina verso '+l.to;small=left===null?'Attendo il GPS…':Math.round(left)+' m';
var s=l.steps[step+1];if(s&&s.p&&mePos){var q=dec(s.p,s.n)[0],m=metres(mePos[1],mePos[0],q[1],q[0]);
big='Tra '+Math.round(m)+' m '+(turns[s.d]||'prosegui')+(s.s?' in '+s.s:'');small='Destinazione: '+l.to+(left===null?'':' · '+Math.round(left)+' m');
if(m<15){step++;return guide()}}
if(leg==nav.length-1&&left!==null&&left<25){big='Sei arrivato';small=l.to}}
else{big=l.line+' alle '+l.at;small='Sali a '+l.from+' · scendi a '+l.to+' ('+l.count+' fermate, '+l.end+')'}
var w=l.walk?l.steps[step+1]:null,d=w?w.d:'';arrow.textContent=d.indexOf('LEFT')>=0?'↰':d.indexOf('RIGHT')>=0?'↱':'↑';
bar.children[0].textContent=big;bar.children[1].textContent=small}
var head=null,follow=true,shown=null,path=[],foot,arrow,again;
map.on('dragstart',function(){follow=false;if(again)again.style.display='block'});
function snap(q){var best=null,bd=30,idx=0,all=1e9;for(var i=1;i<path.length;i++){var a=path[i-1],b=path[i],k=Math.cos(q[1]*Math.PI/180),
ax=a[0]*k,dx=b[0]*k-ax,dy=b[1]-a[1],t=Math.max(0,Math.min(1,((q[0]*k-ax)*dx+(q[1]-a[1])*dy)/(dx*dx+dy*dy||1))),c=[a[0]+(b[0]-a[0])*t,a[1]+dy*t],d=metres(q[1],q[0],c[1],c[0]);
if(d<all){all=d;idx=i}if(d<bd){bd=d;best=c}}return{p:best||q,i:idx}}
function camera(ms){if(!bar||!follow||!shown)return;map.easeTo({center:shown,bearing:head===null?map.getBearing():head,zoom:17.5,pitch:60,duration:ms,padding:{top:260,bottom:40,left:0,right:0}})}
function setHeading(h){if(head!==null&&Math.abs(((h-head+540)%360)-180)<3)return;head=h;if(meMark){meMark.setRotation(h);meMark.getElement().classList.add('dir')}camera(200)}
function footer(i){if(!foot)return;var left=metres(shown[1],shown[0],path.length?path[i][1]:shown[1],path.length?path[i][0]:shown[0]);for(var j=i+1;j<path.length;j++)left+=metres(path[j-1][1],path[j-1][0],path[j][1],path[j][0]);
var end=nav[nav.length-1].end||'00:00',t=end.split(':'),n=new Date(),min=(t[0]*60+ +t[1]-n.getHours()*60-n.getMinutes()+1440)%1440;if(min>720)min=0;
[end,left>999?(left/1000).toFixed(1)+' km':Math.round(left)+' m',min+' min'].forEach(function(v,k){foot.children[k].lastChild.textContent=v})}
var wantMe=false;
function setMe(o,a,h){mePos=[o,a];if(wantMe){wantMe=false;map.flyTo({center:mePos,zoom:15})}var s=bar?snap(mePos):{p:mePos,i:0};shown=s.p;if(head===null&&h>=0)head=h;
if(!meMark){meMark=new maplibregl.Marker({element:el('div','me'),rotationAlignment:'map',pitchAlignment:'map'}).setLngLat(shown).addTo(map);if(!lastTrip||lastTrip=='[]')map.jumpTo({center:mePos,zoom:15})}else meMark.setLngLat(shown);
if(bar){guide();footer(s.i);camera(900)}}
function showAddress(t){addrText=t;if(addr)addr.textContent=t}
function showRoute(r){var box=el('div','t');box.appendChild(el('b','',r.title));box.appendChild(el('div','i',r.info));
box.appendChild(el('b','','Fermate'));var now=Date.now(),last=-1,ms=function(x,a,b){return x[a+'Ms']||x[b+'Ms']||0};
r.s.forEach(function(x,i){var t=ms(x,'dep','arr');if(t&&t<=now)last=i});
var part=0;if(last>=0&&last<r.s.length-1){var t0=ms(r.s[last],'dep','arr');part=Math.max(0,Math.min(1,(now-t0)/(ms(r.s[last+1],'arr','dep')-t0||1)))}
var pb=el('div','pb'),pf=el('div','');pf.style.width=(r.s.length>1?(Math.max(last,0)+part)/(r.s.length-1)*100:0)+'%';pb.appendChild(pf);box.appendChild(pb);
r.s.forEach(function(x,i){var k=(x.arr&&i>0)?'arr':'dep',d=x[k+'Late'],row=el('div','tl'),fill=el('i','');fill.style.height=(i<last?100:i==last?part*100:0)+'%';row.appendChild(fill);if(i<=last)row.classList.add('on');
row.appendChild(el('div','nm',x.n));row.appendChild(grid(x[k+'Plan']||x[k],d,x[k],i<=last?'Stimato':'Nuovo'));
if(x.trk)row.appendChild(el('div','tm','Binario / banchina '+x.trk));box.appendChild(row)});
if(card)card.remove();card=el('div','card');var x=el('span','x','✕');x.onclick=clearRoute;card.appendChild(x);
if(r.url&&r.url.indexOf('http')==0){var w=el('button','site','Sito ↗');w.onclick=function(){Android.openSite(r.url)};card.appendChild(w)}card.appendChild(box);document.body.appendChild(card);
if(tab)tab.remove();tab=el('button','tab','Info ›');tab.onclick=function(){card.classList.remove('away');tab.style.display='none'};document.body.appendChild(tab);
var hide=el('button','hide','‹ Nascondi info');hide.onclick=function(){card.classList.add('away');tab.style.display='block'};card.insertBefore(hide,card.firstChild);
var line=dec(r.p,r.n),area_=new maplibregl.LngLatBounds();line.forEach(function(q){area_.extend(q)});
if(line.length)map.fitBounds(area_,{padding:{top:70,left:innerWidth>600?360:30,right:30,bottom:sheet+30}});
var p=dec(r.p,r.n),data={type:'Feature',properties:{},geometry:{type:'LineString',coordinates:p}};
if(map.getSource('rt')){map.getSource('rt').setData(data);map.getSource('rs').setData(geo(r.s))}else{
map.addSource('rt',{type:'geojson',data:data});map.addLayer({id:'rt',type:'line',source:'rt',paint:{'line-color':'#2F7084','line-width':5}});
map.addSource('rs',{type:'geojson',data:geo(r.s)});map.addLayer({id:'rs',type:'circle',source:'rs',paint:{'circle-radius':5,'circle-color':'#fff','circle-stroke-width':3,'circle-stroke-color':'#2F7084'}});
if(stopLayers.indexOf('rs')<0)stopLayers.push('rs')}}
function area(){clearTimeout(timer);timer=setTimeout(function(){var b=map.getBounds(),c=map.getCenter(),d=0.025;
if(map.getZoom()>=13)Android.bounds(Math.max(b.getSouth(),c.lat-d),Math.max(b.getWest(),c.lng-d),Math.min(b.getNorth(),c.lat+d),Math.min(b.getEast(),c.lng+d))},700)}
map.on('moveend',function(){area();live()});
function dec(s,n){var f=Math.pow(10,n),o=[],i=0,a=0,b=0;
function num(){var r=0,h=0,c;do{c=s.charCodeAt(i++)-63;r|=(c&31)<<h;h+=5}while(c>=32);return r&1?~(r>>1):r>>1}
while(i<s.length){a+=num();b+=num();o.push([b/f,a/f])}return o}
var stopLayers=[];
var sheet=200;function setInsets(n){sheet=n;document.documentElement.style.setProperty('--sheet',n+'px')}
var ready=false,pending=[],lastTrip='',tripIds=[];
function setTrip(legs){pending=legs;if(!ready)return;var key=JSON.stringify(legs);if(key==lastTrip)return;lastTrip=key;
tripIds.forEach(function(id){if(map.getLayer('b'+id))map.removeLayer('b'+id);if(map.getLayer(id))map.removeLayer(id);if(map.getSource(id))map.removeSource(id)});
stopLayers=stopLayers.filter(function(x){return tripIds.indexOf(x)<0});tripIds=[];ends=[];
var box=new maplibregl.LngLatBounds(),found=false;
legs.forEach(function(l,i){var p=dec(l.p,l.n);if(!p.length)return;found=true;p.forEach(function(x){box.extend(x)});if(!ends[0])ends[0]=p[0];ends[1]=p[p.length-1];
var c='c'+i,st='s'+i;tripIds.push(c,st);
map.addSource(c,{type:'geojson',data:{type:'Feature',properties:{},geometry:{type:'LineString',coordinates:p}}});
map.addLayer({id:'b'+c,type:'line',source:c,layout:{'line-cap':'round','line-join':'round'},paint:{'line-color':'#fff','line-width':10}},'near');
var paint={'line-color':l.c,'line-width':6};if(l.c=='#9E9E9E')paint['line-dasharray']=[1,1.5];
map.addLayer({id:c,type:'line',source:c,layout:{'line-join':'round'},paint:paint},'near');
map.addSource(st,{type:'geojson',data:geo(l.s)});
map.addLayer({id:st,type:'circle',source:st,paint:{'circle-radius':5,'circle-color':'#fff','circle-stroke-width':3,'circle-stroke-color':l.c}},'near');
stopLayers.push(st)});
if(found)map.fitBounds(box,{padding:{top:50,left:40,right:40,bottom:sheet+30},duration:500})}
map.on('load',function(){
map.addSource('near',{type:'geojson',data:geo(near)});
var colors=['match',['get','k'],'T','#D32F2F','M','#7B1FA2','N','#00838F','Tr','#2EAD4B','F','#8D6E63','#2F7084'];
var big=['match',['get','k'],['T','M','N','F'],true,false];
map.addLayer({id:'near',type:'circle',source:'near',minzoom:13,paint:{'circle-radius':['case',big,13,6],'circle-color':colors,'circle-stroke-width':['case',big,4,2],'circle-stroke-color':['match',['get','k'],'T','#FFD54F','#fff']}});
map.addLayer({id:'nt',type:'symbol',source:'near',minzoom:13,layout:{'text-field':['get','k'],'text-font':['Noto Sans Bold'],'text-size':['case',big,12,0.1],'text-allow-overlap':true},paint:{'text-color':'#fff'}});
map.addLayer({id:'nn',type:'symbol',source:'near',minzoom:13,filter:big,layout:{'text-field':['get','n'],'text-font':['Noto Sans Bold'],'text-size':12,'text-offset':[0,1.6],'text-anchor':'top'},paint:{'text-color':colors,'text-halo-color':'#fff','text-halo-width':2}});
map.addLayer({id:'ferry',type:'line',source:'openmaptiles','source-layer':'transportation',filter:['==',['get','class'],'ferry'],paint:{'line-color':'#5B9AA8','line-width':1,'line-opacity':0.35,'line-dasharray':[2,3]}});
map.addSource('veh',{type:'geojson',data:{type:'FeatureCollection',features:[]}});
map.addLayer({id:'veh',type:'circle',source:'veh',paint:{'circle-radius':11,'circle-color':['get','c'],'circle-stroke-width':2,'circle-stroke-color':'#fff'}});
map.addLayer({id:'vehl',type:'symbol',source:'veh',minzoom:10,layout:{'text-field':['get','l'],'text-font':['Noto Sans Bold'],'text-size':12,'text-offset':[0,1.4],'text-anchor':'top'},paint:{'text-color':['get','c'],'text-halo-color':'#fff','text-halo-width':2}});
ready=true;setTrip(pending);
area();live();
});
map.on('click',function(e){
var v=map.getLayer('veh')?map.queryRenderedFeatures([[e.point.x-18,e.point.y-18],[e.point.x+18,e.point.y+18]],{layers:['veh']}):[];
if(v.length){Android.routeOf(v[0].properties.id);return}
var hitStop=map.getLayer('near')?map.queryRenderedFeatures([[e.point.x-22,e.point.y-22],[e.point.x+22,e.point.y+22]],{layers:['near']}):[];
if(hitStop.length){showStop(hitStop[0]);return}
var box0=document.createElement('div'),el2;
var close=map.getLayer('near')?map.queryRenderedFeatures([[e.point.x-22,e.point.y-22],[e.point.x+22,e.point.y+22]],{layers:['near']}):[];
var hit=!close.length&&stopLayers.length?map.queryRenderedFeatures(e.point,{layers:stopLayers}):[];
if(hit.length){box0.textContent=hit[0].properties.n}else{
if(close.length){var h=document.createElement('b');h.textContent=close[0].properties.n;box0.appendChild(h);
var q=document.createElement('button');q.textContent='Prossimi passaggi';var out=document.createElement('div');out.className='t';
q.onclick=function(){box2=out;out.textContent='Carico…';Android.departuresOf(close[0].properties.id)};box0.appendChild(q);box0.appendChild(out)}
[['● Parti da qui',true],['⚑ Arriva qui',false]].forEach(function(o){var b=document.createElement('button');b.textContent=o[0];
b.onclick=function(){Android.point(o[1],e.lngLat.lat,e.lngLat.lng,addrText||'Punto sulla mappa');popup.remove()};box0.appendChild(b)})}
if(!hit.length&&!close.length){addr=el('b','','Cerco la via…');addrText='';el2=addr;box0.insertBefore(el2,box0.firstChild);Android.address(e.lngLat.lat,e.lngLat.lng)}
if(!hit.length){var nm=el('input','');nm.placeholder='Nome del punto';var sv=el('button','','★ Salva punto');box0.appendChild(nm);box0.appendChild(sv);
sv.onclick=function(){store.push({n:nm.value.trim()||addrText||'Punto salvato',a:e.lngLat.lat,o:e.lngLat.lng});keep();popup.remove()}}
var popup=new maplibregl.Popup().setLngLat(e.lngLat).setDOMContent(box0).addTo(map);
});
drawPins();Android.ready();
</script></body></html>
"""

private fun addRecent(json: String, a: Place, b: Place): String {
    val old = JSONArray(json)
    val new = JSONArray().put(JSONObject().put("a", a.label).put("aq", a.query).put("b", b.label).put("bq", b.query))
    for (i in 0 until old.length()) {
        val r = old.getJSONObject(i)
        if (new.length() < 5 && (r.getString("aq") != a.query || r.getString("bq") != b.query)) new.put(r)
    }
    return new.toString()
}

@SuppressLint("MissingPermission")
private fun currentLocation(context: Context, done: (Location?) -> Unit) {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
    if (providers.isEmpty()) {
        done(null)
        return
    }
    val handler = Handler(Looper.getMainLooper())
    var finished = false
    val listeners = mutableListOf<LocationListener>()
    fun finish(loc: Location?) {
        if (finished) return
        finished = true
        handler.removeCallbacksAndMessages(null)
        listeners.forEach { manager.removeUpdates(it) }
        done(loc)
    }
    providers.forEach { provider ->
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) = finish(location)
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("Richiesto su Android vecchi")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        listeners.add(listener)
        runCatching { manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper()) }
    }
    handler.postDelayed({ finish(null) }, 20000)
}
