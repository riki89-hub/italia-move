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
import kotlinx.coroutines.Job
import androidx.compose.ui.platform.LocalUriHandler
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private val Ink = Color(0xFF111827)
private val Grey = Color(0xFF6B7280)
private val Blue = Color(0xFF2F7084)
private val Soft = Color(0xFFF3F4F6)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ItaliaMoveApp() }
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
    var modes by remember { mutableStateOf(setOf("Treno", "Bus", "Metro", "Tram", "Nave")) }
    var chosenTime by remember { mutableStateOf(false) }
    var timeText by remember { mutableStateOf("Parti adesso") }
    var near by remember { mutableStateOf<String?>(null) }
    val settings = remember { context.getSharedPreferences("opzioni", Context.MODE_PRIVATE) }
    var night by remember { mutableStateOf(settings.getBoolean("notte2", true)) }
    var mapCenter by remember { mutableStateOf<String?>(null) }
    var sort by remember { mutableStateOf("Più veloce") }
    var navTrip by remember(trips) { mutableStateOf<Trip?>(null) }
    val calendar = remember { Calendar.getInstance() }
    val prefs = remember { context.getSharedPreferences("viaggi", Context.MODE_PRIVATE) }
    var saved by remember { mutableStateOf(prefs.getString("recenti", "[]") ?: "[]") }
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
            background = Color(0xFF161616), surface = Color(0xFF161616), surfaceVariant = Color(0xFF484848), surfaceContainerHighest = Color(0xFF464646), onSurfaceVariant = Color(0xFFA5A5A5), outline = Color(0xFF555555), onBackground = Color.White, onSurface = Color.White)
        else lightColorScheme(primary = Color(0xFF4F6B00), secondaryContainer = lime, background = Color.White, surface = Color.White, surfaceVariant = Soft, onBackground = Ink, onSurface = Ink)
    MaterialTheme(colorScheme = colors) {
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
                            "Meno cambi" -> trips.sortedWith(compareBy<Trip> { it.transfers }.thenBy { it.arrival })
                            "Meno a piedi" -> trips.sortedWith(compareBy<Trip> { it.walk }.thenBy { it.arrival })
                            else -> trips.sortedBy { it.arrival }
                        }
                        val active = selected ?: ordered.firstOrNull()
                                    if (tab == "Cerca") BottomSheetScaffold(
                modifier = Modifier.padding(padding),
                sheetPeekHeight = 250.dp,
                sheetContainerColor = if (night) Color(0xFF333333) else Color.White,
                sheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                sheetContentColor = colors.onBackground,
                sheetContent = {
                    Column(Modifier.fillMaxWidth().heightIn(max = 600.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(onClick = { night = !night; settings.edit().putBoolean("notte2", night).apply() }) {
                            Text(if (night) "☀️ Modalità giorno" else "🌙 Modalità notte")
                        }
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Treno" to "🚆", "Bus" to "🚌", "Metro" to "🚇", "Tram" to "🚊", "Nave" to "⛴").forEach { (m, mark) ->
                                val on = m in modes
                                val ink = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                val best = trips.filter { trip -> trip.legs.any { it.badge.startsWith(mark) } }.minByOrNull { it.arrival }
                                Column(
                                    Modifier.weight(1f).height(86.dp).clip(RoundedCornerShape(22.dp))
                                        .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { modes = if (on) modes - m else modes + m },
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                                ) {
                                    Text(if (m == "Nave") "Nave" else m, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
                            listOf("Più veloce", "Meno cambi", "Meno a piedi").forEach { name ->
                                FilterChip(selected = sort == name, onClick = { sort = name; selected = null }, label = { Text(name) })
                            }
                        }
                        ordered.forEach { trip -> TripCard(trip, trip == active, {
                            selected = trip
                            navTrip = trip
                            if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
                                askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }) { selected = trip } }
                    
                        Spacer(Modifier.height(20.dp))
                    }
                }
            ) {
                MapCard(night, navTrip, { navTrip = null }, active, near, fromPlace, toPlace, { mapCenter = it }) { isFrom, lat, lon, name ->
                    val p = Place(name, "$lat,$lon", "", lat, lon)
                    if (isFrom) setFrom(p) else setTo(p)
                }
            } else Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(if (tab == "Cerca") "Dove andiamo?" else tab, fontSize = 30.sp, fontWeight = FontWeight.Black)
                when (tab) {
                    "Viaggi" -> {
                        val list = JSONArray(saved)
                        if (list.length() == 0) Text("Qui compaiono le ultime ricerche.", color = Grey)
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
                    "Avvisi" -> {
                        val alerts = trips.flatMap { it.legs }
                            .filter { it.title.contains("(+") || it.detail.contains("(+") || it.warning.replace("Solo orario programmato", "").isNotBlank() }
                            .distinct()
                        if (alerts.isEmpty()) Text("Nessun avviso nell'ultima ricerca. Non tutti gli operatori li pubblicano.", color = Grey)
                        alerts.forEach { Text(it.title + "\n" + it.detail.substringBefore("\n") + "\n" + it.warning) }
                    }
                    else -> {
                        Text("Dati: Transitous (transitous.org/sources). Mappa: OpenFreeMap, OpenMapTiles, © OpenStreetMap. Le ricerche recenti restano sul telefono.")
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
private fun TripCard(trip: Trip, active: Boolean, onStart: () -> Unit, onSelect: () -> Unit) {
    val uri = LocalUriHandler.current
    var open by remember(trip) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onSelect).padding(16.dp)) {
        Text(trip.summary.substringAfter(" · ").substringBefore(" · "), fontSize = 34.sp, fontWeight = FontWeight.Medium)
        Text(trip.summary.substringBefore(" · ") + " · " + trip.summary.substringAfterLast(" · "), color = Grey, fontSize = 14.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            trip.legs.forEach { leg ->
                val walk = leg.badge == "🚶"
                Text(leg.badge, color = if (walk) Color.Gray else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(if (walk) Color.Transparent else Color(android.graphics.Color.parseColor(leg.color))).padding(horizontal = 8.dp, vertical = 4.dp))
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
                    if (leg.warning.isNotBlank()) Text(leg.warning, color = Color(0xFFB45309), fontSize = 12.sp)
                }
            }
        }
        if (open) {
            Text("Prezzo: non disponibile nell'app, controlla sul sito dell'operatore.", color = Grey, fontSize = 12.sp)
            trip.legs.filter { it.url.startsWith("http") }.distinctBy { it.url }.forEach { leg ->
                TextButton(onClick = { runCatching { uri.openUri(leg.url) } }) { Text("Biglietti e sito: ${leg.badge}") }
            }
            if (trip.legs.any { it.train }) TextButton(onClick = { runCatching { uri.openUri("http://www.viaggiatreno.it") } }) { Text("Segui il treno su ViaggiaTreno") }
        }
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("▶ Avvia navigazione", fontWeight = FontWeight.Bold) }
        TextButton(onClick = { open = !open; onSelect() }) { Text(if (open) "Nascondi dettagli" else "Fermate e dettagli") }
    }
}

private class MapBridge(
    val pick: (Boolean, Double, Double, String) -> Unit,
    val street: (Double, Double) -> Unit,
    val loaded: () -> Unit,
    val area: (Double, Double, Double, Double) -> Unit,
    val stop: (String) -> Unit,
    val live: (Double, Double, Double, Double, Int) -> Unit,
    val route: (String) -> Unit,
    val navEnd: () -> Unit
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
    val allowed = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    DisposableEffect(allowed) {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) { me[0] = location; pushMe() }
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("Richiesto su Android vecchi")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        if (allowed) listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).forEach { provider ->
            runCatching { manager.requestLocationUpdates(provider, 1000L, 1f, listener, Looper.getMainLooper()) }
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
    val navJson = JSONArray().also { arr -> navTrip?.legs?.forEach { arr.put(JSONObject(it.nav)) } }.toString()
    val latestNav by rememberUpdatedState(navJson)
    val stopNav by rememberUpdatedState(onStop)
    val latestTrip by rememberUpdatedState(trip64)
    val html = mapHtml(start ?: "[12.5,42]", if (start == null) "4.5" else "15", "positron")
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val view = WebView(ctx)
            view.layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
            view.settings.javaScriptEnabled = true
            var vehicleJob: Job? = null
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
                    view.evaluateJavascript("setPoints($latestPoints);setTrip($latestTrip);setNav($latestNav)", null)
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
                            android.util.Log.w("ItaliaMove", "Fermate non disponibili", e)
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
                    vehicleJob?.cancel()
                    vehicleJob = scope.launch {
                        try { view.evaluateJavascript("showVehicles(" + vehicles(so, w, no, e, z) + ")", null) }
                        catch (x: CancellationException) { throw x }
                        catch (x: Exception) { android.util.Log.w("ItaliaMove", "Veicoli", x) }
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
                { stopNav() }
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
<style>html,body,#m{height:100%;margin:0}body{font-family:sans-serif}.maplibregl-popup-content{border-radius:18px;padding:14px;box-shadow:0 6px 24px #0003;min-width:190px}button{display:block;width:100%;margin:6px 0;padding:12px;border:0;border-radius:24px;background:#2F7084;color:#fff;font-size:15px;font-weight:bold}button+button{background:#C0563F}.t{max-height:220px;overflow:auto}.r{display:flex;gap:8px;align-items:center;padding:5px 0}.g,.v{color:#fff;border-radius:6px;padding:3px 7px;font-weight:bold;white-space:nowrap}.v{border:2px solid #fff;border-radius:14px;font-size:12px}.card{position:fixed;top:12px;left:12px;right:12px;max-width:420px;background:#fff;color:#111;border-radius:18px;padding:14px;box-shadow:0 6px 24px #0004;z-index:9}.i{white-space:pre-line;margin:6px 0 10px}.x{float:right;font-size:20px;padding:0 6px}.me{width:18px;height:18px;border-radius:50%;background:#1A73E8;border:3px solid #fff;box-shadow:0 0 0 8px #1a73e833}button.go{position:fixed;right:12px;top:12px;width:48px;height:48px;border-radius:24px;background:#fff;color:#1A73E8;font-size:24px;box-shadow:0 2px 8px #0004;padding:0}.maplibregl-popup-content{background:#333333;color:#fff}.maplibregl-popup-tip{border-top-color:#333333!important;border-bottom-color:#333333!important}button{background:#C9F73A;color:#111}button+button{background:#fff;color:#111}.card{background:#d9f79a;color:#111;border-radius:28px}button.go{background:#333333;color:#C9F73A}.nav{position:fixed;left:10px;right:70px;top:10px;background:#111;color:#fff;border-radius:22px;padding:14px;z-index:8}.nav .big{font-size:20px;font-weight:bold}.nav .sub{color:#C9F73A;margin:4px 0}.nav button{display:inline-block;width:auto;padding:8px 16px;margin:4px 8px 0 0}</style></head><body><div id="m"></div><script>
if(!window.maplibregl)document.getElementById('m').textContent='Mappa non caricata: controlla la connessione.';
var map=new maplibregl.Map({container:'m',style:'https://tiles.openfreemap.org/styles/$look',center:$center,zoom:$zoom,pitch:50,fadeDuration:0,pixelRatio:Math.min(window.devicePixelRatio||1,1.5),dragRotate:false,pitchWithRotate:false});
var near=[],timer,box2;
function showStops(a){near=a;var s=map.getSource('near');if(s)s.setData(geo(a))}
function geo(a){return{type:'FeatureCollection',features:a.map(function(x){return{type:'Feature',properties:{n:x.n,id:x.id,k:x.k},geometry:{type:'Point',coordinates:[x.o,x.a]}}})}}
function el(tag,cls,text){var e=document.createElement(tag);if(cls)e.className=cls;if(text)e.textContent=text;return e}
function showTimes(a){if(!box2)return;box2.textContent=a.length?'':'Nessun passaggio disponibile.';
a.forEach(function(x){var r=el('div','r');r.appendChild(el('b','',x.t));var g=el('span','g',x.l);g.style.background=x.c;r.appendChild(g);r.appendChild(el('span','',x.h));box2.appendChild(r)})}
var cars=[],wait;
var marks={};
function showVehicles(a){var old=marks;marks={};cars=a.slice(0,80).map(function(v){var q=dec(v.p,5),len=[],tot=0;
for(var i=1;i<q.length;i++){var d=Math.hypot(q[i][0]-q[i-1][0],q[i][1]-q[i-1][1]);len.push(d);tot+=d}
v.q=q;v.len=len;v.tot=tot;return v}).filter(function(v){return v.q.length>1});
cars.forEach(function(v){var m=old[v.id];if(m){delete old[v.id]}else{var e=el('div','v',v.l);e.style.background=v.c;
e.onclick=function(ev){ev.stopPropagation();Android.routeOf(v.id)};m=new maplibregl.Marker({element:e}).setLngLat(v.q[0]).addTo(map)}marks[v.id]=m});
Object.keys(old).forEach(function(k){old[k].remove()});move()}
function move(){if(document.hidden)return;var now=Date.now();cars.forEach(function(v){marks[v.id].getElement().style.display=(now<v.d||now>v.a)?'none':'';var f=Math.min(1,Math.max(0,(now-v.d)/(v.a-v.d||1))),t=f*v.tot,i;
for(i=0;i<v.len.length-1&&t>v.len[i];i++)t-=v.len[i];var k=v.len[i]?t/v.len[i]:0,q=v.q;
marks[v.id].setLngLat([q[i][0]+(q[i+1][0]-q[i][0])*k,q[i][1]+(q[i+1][1]-q[i][1])*k])})}
setInterval(move,250);
function live(){clearTimeout(wait);wait=setTimeout(function(){if(!ready||document.hidden)return;var b=map.getBounds(),z=Math.floor(map.getZoom());
if(z>=7)Android.moving(b.getSouth(),b.getWest(),b.getNorth(),b.getEast(),z);else showVehicles([])},200)}
setInterval(live,15000);
var go=el('button','go','◎');go.onclick=function(){if(mePos)map.flyTo({center:mePos,zoom:15});else showNote()};document.body.appendChild(go);
function showNote(){var n=el('div','card','Posizione non ancora disponibile: attiva il GPS e tocca «La mia posizione» nel pannello.');document.body.appendChild(n);setTimeout(function(){n.remove()},3500)}
var card;
function clearRoute(){['rt','rs'].forEach(function(id){if(map.getLayer(id))map.removeLayer(id);if(map.getSource(id))map.removeSource(id)});
stopLayers=stopLayers.filter(function(x){return x!='rs'});if(card)card.remove()}
var ends=[],flags=[],meMark,mePos,addr,addrText='';
function setPoints(p){flags.forEach(function(m){m.remove()});flags=[];
[[p.a||ends[0],'Partenza','#C9F73A'],[p.b||ends[1],'Arrivo','#FFFFFF']].forEach(function(f){if(!f[0])return;
var e=el('div','v',f[1]);e.style.background=f[2];e.style.color='#111';flags.push(new maplibregl.Marker({element:e,anchor:'bottom'}).setLngLat(f[0]).addTo(map))})}
var nav=[],leg=0,step=0,bar,navKey='[]';
function metres(a,o,b,p){var x=(p-o)*Math.cos(a*Math.PI/180),y=b-a;return Math.hypot(x,y)*111320}
function setNav(n){var k=JSON.stringify(n);if(k==navKey)return;navKey=k;nav=n;leg=0;step=0;if(bar){bar.remove();bar=null}if(!n.length)return;
bar=el('div','nav');bar.appendChild(el('div','big'));bar.appendChild(el('div','sub'));
var next=el('button','','Avanti ▶');next.onclick=function(){leg=Math.min(leg+1,nav.length-1);step=0;guide()};bar.appendChild(next);
var end=el('button','','Chiudi');end.onclick=function(){Android.stopNavigation()};bar.appendChild(end);document.body.appendChild(bar);
if(mePos)map.easeTo({center:mePos,zoom:17,pitch:60});guide()}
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
bar.children[0].textContent=big;bar.children[1].textContent=small}
function setMe(o,a,h){mePos=[o,a];if(bar){var cam={center:mePos,duration:800};if(h>=0)cam.bearing=h;map.easeTo(cam);guide()}if(!meMark){meMark=new maplibregl.Marker({element:el('div','me')}).setLngLat(mePos).addTo(map);if(!lastTrip||lastTrip=='[]')map.jumpTo({center:mePos,zoom:15})}else meMark.setLngLat(mePos)}
function showAddress(t){addrText=t;if(addr)addr.textContent=t}
function showRoute(r){var box=el('div','t');box.appendChild(el('b','',r.title));box.appendChild(el('div','i',r.info));
box.appendChild(el('b','','Fermate'));r.s.forEach(function(x){box.appendChild(el('div','',x.n))});
if(card)card.remove();card=el('div','card');var x=el('span','x','✕');x.onclick=clearRoute;card.appendChild(x);card.appendChild(box);document.body.appendChild(card);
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
if(found)map.fitBounds(box,{padding:{top:50,left:40,right:40,bottom:280},duration:500})}
map.on('load',function(){
map.addSource('near',{type:'geojson',data:geo(near)});
var colors=['match',['get','k'],'T','#D32F2F','M','#7B1FA2','N','#00838F','Tr','#2EAD4B','#2F7084'];
var big=['match',['get','k'],['T','M','N'],true,false];
map.addLayer({id:'near',type:'circle',source:'near',minzoom:13,paint:{'circle-radius':['case',big,15,9],'circle-color':colors,'circle-stroke-width':['case',big,4,2],'circle-stroke-color':['match',['get','k'],'T','#FFD54F','#fff']}});
map.addLayer({id:'nt',type:'symbol',source:'near',minzoom:13,layout:{'text-field':['get','k'],'text-font':['Noto Sans Bold'],'text-size':['case',big,13,10],'text-allow-overlap':true},paint:{'text-color':'#fff'}});
map.addLayer({id:'nn',type:'symbol',source:'near',minzoom:13,filter:big,layout:{'text-field':['get','n'],'text-font':['Noto Sans Bold'],'text-size':12,'text-offset':[0,1.6],'text-anchor':'top'},paint:{'text-color':colors,'text-halo-color':'#fff','text-halo-width':2}});
map.addLayer({id:'ferry',type:'line',source:'openmaptiles','source-layer':'transportation',filter:['==',['get','class'],'ferry'],paint:{'line-color':'#5B9AA8','line-width':1,'line-opacity':0.35,'line-dasharray':[2,3]}});
map.addSource('veh',{type:'geojson',data:{type:'FeatureCollection',features:[]}});
map.addLayer({id:'veh',type:'circle',source:'veh',paint:{'circle-radius':11,'circle-color':['get','c'],'circle-stroke-width':2,'circle-stroke-color':'#fff'}});
map.addLayer({id:'vehl',type:'symbol',source:'veh',minzoom:10,layout:{'text-field':['get','l'],'text-font':['Noto Sans Bold'],'text-size':12,'text-offset':[0,1.4],'text-anchor':'top'},paint:{'text-color':['get','c'],'text-halo-color':'#fff','text-halo-width':2}});
map.addLayer({id:'3d',type:'fill-extrusion',source:'openmaptiles','source-layer':'building',minzoom:14,paint:{'fill-extrusion-color':'#dcdde1','fill-extrusion-height':['coalesce',['get','render_height'],8],'fill-extrusion-opacity':0.75}});
ready=true;setTrip(pending);
area();live();
});
map.on('click',function(e){
var v=map.getLayer('veh')?map.queryRenderedFeatures([[e.point.x-18,e.point.y-18],[e.point.x+18,e.point.y+18]],{layers:['veh']}):[];
if(v.length){Android.routeOf(v[0].properties.id);return}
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
var popup=new maplibregl.Popup().setLngLat(e.lngLat).setDOMContent(box0).addTo(map);
});
Android.ready();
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
