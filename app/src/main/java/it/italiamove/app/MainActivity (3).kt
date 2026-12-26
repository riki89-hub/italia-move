package it.italiamove.app

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import android.Manifest
import android.annotation.SuppressLint
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Context
import android.webkit.WebView
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

private val Ink = Color(0xFF07152B)
private val Blue = Color(0xFF1677FF)
private val Cyan = Color(0xFF20D5F2)
private val Muted = Color(0xFF71829B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ItaliaMoveApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItaliaMoveApp() {
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var modes by remember { mutableStateOf(setOf("Treno", "Bus", "Metro", "Tram", "Nave")) }
    var message by remember { mutableStateOf("") }
    var dateLabel by remember { mutableStateOf("Oggi") }
    var timeLabel by remember { mutableStateOf("Adesso") }
    var tab by remember { mutableStateOf("Home") }
    val context = LocalContext.current
    var fromPlace by remember { mutableStateOf<Place?>(null) }
    var toPlace by remember { mutableStateOf<Place?>(null) }
    var trips by remember { mutableStateOf(emptyList<Trip>()) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun locate() {
        message = "Cerco la tua posizione…"
        currentLocation(context) { loc ->
            if (loc == null) { message = "Posizione non disponibile. Attiva il GPS e riprova." }
            else {
                val here = Place("La mia posizione", "${loc.latitude},${loc.longitude}")
                fromPlace = here
                from = here.label
                trips = emptyList()
                message = "Posizione trovata."
            }
        }
    }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) { locate() } else { message = "Permesso di posizione negato." }
    }
    var selected by remember(trips) { mutableStateOf(trips.firstOrNull()) }
    val prefs = remember { context.getSharedPreferences("viaggi", Context.MODE_PRIVATE) }
    var saved by remember { mutableStateOf(prefs.getString("recenti", "[]") ?: "[]") }
    val calendar = remember { Calendar.getInstance() }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Blue, secondary = Cyan, background = Ink,
        surface = Color(0xFF10243F), onPrimary = Color.White,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Scaffold(
            containerColor = Ink,
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF091A32)) {
                    listOf("Home", "Viaggi", "Avvisi", "Profilo").forEach { item ->
                        val icon = when (item) {
                            "Home" -> Icons.Default.Home
                            "Viaggi" -> Icons.Default.Luggage
                            "Avvisi" -> Icons.Default.Notifications
                            else -> Icons.Default.Person
                        }
                        NavigationBarItem(
                            selected = tab == item, onClick = { tab = item },
                            icon = { Icon(icon, contentDescription = item) },
                            label = { Text(item) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Cyan, selectedTextColor = Cyan,
                                indicatorColor = Color(0xFF153A68),
                                unselectedIconColor = Color(0xFF9BAAC0),
                                unselectedTextColor = Color(0xFF9BAAC0)
                            )
                        )
                    }
                }
            }
        ) { padding ->
            if (tab != "Home") {
                Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(tab, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    when (tab) {
                        "Viaggi" -> {
                            val list = JSONArray(saved)
                            if (list.length() == 0) Text("Qui compaiono le ultime ricerche.", color = Color.White)
                            for (i in 0 until list.length()) {
                                val r = list.getJSONObject(i)
                                OutlinedButton(onClick = {
                                    val a = Place(r.getString("a"), r.getString("aq"))
                                    val b = Place(r.getString("b"), r.getString("bq"))
                                    fromPlace = a; from = a.label; toPlace = b; to = b.label
                                    trips = emptyList(); message = "Premi Cerca percorso per orari aggiornati."; tab = "Home"
                                }, modifier = Modifier.fillMaxWidth()) { Text(r.getString("a") + " → " + r.getString("b")) }
                            }
                        }
                        "Avvisi" -> {
                            val alerts = trips.flatMap { it.legs }
                                .filter { it.title.contains("(+") || it.detail.contains("(+") || it.warning.replace("Solo orario programmato", "").isNotBlank() }
                                .distinct()
                            if (alerts.isEmpty()) Text("Nessun avviso nell'ultima ricerca. Non tutti gli operatori li pubblicano.", color = Color.White)
                            alerts.forEach { Text(it.title + "\n" + it.detail + "\n" + it.warning, color = Color.White, fontSize = 13.sp) }
                        }
                        else -> {
                            Text("ITALIA MOVE usa i dati di Transitous (transitous.org/sources) e le mappe © OpenStreetMap. Le ricerche recenti restano salvate sul telefono.", color = Color.White)
                            OutlinedButton(onClick = { saved = "[]"; prefs.edit().remove("recenti").apply() }) { Text("Cancella ricerche recenti") }
                        }
                    }
                }
            } else Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(17.dp)
            ) {
                Column(
                    Modifier.fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xFF123D70), Ink)))
                        .padding(start = 21.dp, end = 21.dp, top = 23.dp, bottom = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(47.dp).clip(RoundedCornerShape(15.dp))
                                .background(Brush.linearGradient(listOf(Blue, Cyan))),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Default.Route, null, tint = Color.White, modifier = Modifier.size(28.dp)) }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Row {
                                Text("ITALIA ", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black)
                                Text("MOVE", color = Cyan, fontSize = 23.sp, fontWeight = FontWeight.Black)
                            }
                            Text("TUTTI I MEZZI. UN SOLO VIAGGIO.", color = Color(0xFFB8D5F4), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        }
                        IconButton(onClick = { tab = "Profilo" }) {
                            Icon(Icons.Default.AccountCircle, "Profilo", tint = Color.White, modifier = Modifier.size(29.dp))
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Viaggia, ovunque in Italia.", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Un solo viaggio. Tutti i collegamenti.", color = Color(0xFFC5D9F1), fontSize = 14.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Tag(Icons.Default.Bolt, "Più veloce")
                        Tag(Icons.Default.Public, "Italia")
                        Tag(Icons.Default.Savings, "Gratis")
                    }
                }

                Column(Modifier.padding(horizontal = 15.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF9FBFF)),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Pianifica il viaggio", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Surface(color = Color(0xFFE7F1FF), shape = CircleShape) {
                                    Text("FASTEST", color = Blue, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }
                            PlaceField("PARTENZA", from, { from = it; fromPlace = null; trips = emptyList() }, "Da dove parti?", Icons.Default.MyLocation, Blue)
                            Suggestions(from, fromPlace) { fromPlace = it; from = it.label }
                            TextButton(onClick = {
                                askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            }) { Text("Usa la mia posizione (GPS)") }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                IconButton(
                                    onClick = { val old = from; from = to; to = old; val p = fromPlace; fromPlace = toPlace; toPlace = p; trips = emptyList() },
                                    modifier = Modifier.offset(y = (-7).dp).size(39.dp)
                                        .clip(CircleShape).background(Blue)
                                ) { Icon(Icons.Default.SwapVert, "Inverti località", tint = Color.White) }
                            }
                            PlaceField("DESTINAZIONE", to, { to = it; toPlace = null; trips = emptyList() }, "Dove vuoi arrivare?", Icons.Default.Place, Color(0xFFEF476F))
                            Suggestions(to, toPlace) { toPlace = it; to = it.label }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DateTile(Icons.Default.CalendarMonth, dateLabel, Modifier.weight(1f)) {
                                    DatePickerDialog(context, { _, y, m, d ->
                                        calendar.set(y, m, d)
                                        dateLabel = SimpleDateFormat("dd MMM", Locale.ITALIAN).format(calendar.time)
                                    }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show()
                                }
                                DateTile(Icons.Default.Schedule, timeLabel, Modifier.weight(1f)) {
                                    TimePickerDialog(context, { _, h, m ->
                                        calendar.set(Calendar.HOUR_OF_DAY, h)
                                        calendar.set(Calendar.MINUTE, m)
                                        timeLabel = String.format(Locale.ITALIAN, "%02d:%02d", h, m)
                                    }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true).show()
                                }
                            }
                            Button(
                                enabled = !loading,
                                onClick = {
                                    val a = fromPlace
                                    val b = toPlace
                                    trips = emptyList()
                                    if (a == null || b == null) message = "Scegli partenza e destinazione tra i suggerimenti."
                                    else if (modes.isEmpty()) message = "Seleziona almeno un mezzo."
                                    else {
                                        loading = true
                                        message = "Cerco i collegamenti…"
                                        val time = if (dateLabel == "Oggi" && timeLabel == "Adesso") null else calendar.time
                                        scope.launch {
                                            try {
                                                val found = planTrips(a, b, modes, time)
                                                if (a == fromPlace && b == toPlace) {
                                                    trips = found
                                                    saved = addRecent(saved, a, b)
                                                    prefs.edit().putString("recenti", saved).apply()
                                                    message = if (found.isEmpty()) "Nessun collegamento trovato." else "Dati: Transitous (transitous.org/sources) e © OpenStreetMap."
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
                                },
                                modifier = Modifier.fillMaxWidth().height(55.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Blue)
                            ) {
                                Icon(Icons.Default.Search, null)
                                Spacer(Modifier.width(8.dp))
                                Text("CERCA PERCORSO", fontWeight = FontWeight.ExtraBold, letterSpacing = .6.sp)
                                Spacer(Modifier.width(5.dp))
                                Icon(Icons.Default.ArrowForward, null)
                            }
                        }
                    }

                    if (message.isNotBlank()) {
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF142D4B)), shape = RoundedCornerShape(15.dp)) {
                            Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Info, null, tint = Cyan)
                                Spacer(Modifier.width(9.dp))
                                Text(message, color = Color.White, fontSize = 12.sp)
                            }
                        }
                    }

                    Text("Grigio: a piedi · Arancio: bus · Blu: treno · Rosso: metro · Verde: tram · Azzurro: nave", color = Color.White, fontSize = 11.sp)
                    MapCard(selected)
                    trips.forEach { trip -> Box(Modifier.clickable { selected = trip }) { TripCard(trip) } }

                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("Scegli i mezzi", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("Personalizza i collegamenti da includere", color = Color(0xFF91A6C1), fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "Treno" to Icons.Default.Train,
                                "Bus" to Icons.Default.DirectionsBus,
                                "Metro" to Icons.Default.Subway,
                                "Tram" to Icons.Default.Tram,
                                "Nave" to Icons.Default.DirectionsBoat
                            ).forEach { (name, icon) ->
                                val active = name in modes
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(13.dp))
                                        .background(if (active) Color(0xFF123D70) else Color(0xFF10243F))
                                        .border(1.dp, if (active) Blue else Color(0xFF263D5B), RoundedCornerShape(13.dp))
                                        .clickable { modes = if (active) modes - name else modes + name }
                                        .padding(vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(icon, null, tint = if (active) Cyan else Color(0xFF8DA2BD), modifier = Modifier.size(22.dp))
                                    Text(name, color = if (active) Color.White else Color(0xFF9FB0C6), fontSize = 9.sp)
                                }
                            }
                        }
                    }


                    Text("ITALIA MOVE · 0.2.0 · Interfaccia in evoluzione", color = Color(0xFF7186A2), fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun Tag(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    Surface(color = Color(0x3320D5F2), shape = RoundedCornerShape(30.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x5548DDF5))) {
        Row(Modifier.padding(horizontal = 9.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Cyan, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PlaceField(label: String, value: String, onChange: (String) -> Unit, hint: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Color.White)
            .border(1.dp, Color(0xFFDCE6F3), RoundedCornerShape(15.dp)).padding(11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = Color(0xFF6D7F98), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            androidx.compose.foundation.text.BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) Text(hint, color = Color(0xFF9AA9BC), fontSize = 14.sp)
                        inner()
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun DateTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.clip(RoundedCornerShape(13.dp)).background(Color(0xFFEEF4FC)).clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Blue, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.weight(1f))
        Icon(Icons.Default.ExpandMore, null, tint = Muted, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun MapCard(trip: Trip?) {
    val legs = JSONArray()
    trip?.legs?.forEach { legs.put(JSONObject().put("p", it.points).put("n", it.precision).put("c", it.color).put("s", JSONArray(it.stops))) }
    val html = mapHtml(legs.toString())
    Card(shape = RoundedCornerShape(21.dp), modifier = Modifier.fillMaxWidth().height(320.dp)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = android.view.ViewGroup.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    settings.javaScriptEnabled = true
                    setOnTouchListener { v, _ -> v.parent.requestDisallowInterceptTouchEvent(true); false }
                }
            },
            update = { view ->
                if (view.tag != html) {
                    view.tag = html
                    view.loadDataWithBaseURL("https://github.com/riki89-hub/italia-move", html, "text/html", "UTF-8", null)
                }
            }
        )
    }
}

private fun mapHtml(legs: String) = """
<!doctype html><html><head>
<meta name="viewport" content="width=device-width, initial-scale=1">
<link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.min.css">
<script src="https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.min.js"></script>
<style>html,body,#m{height:100%;margin:0}</style></head><body><div id="m"></div><script>
if(!window.L)document.getElementById('m').textContent='Mappa non caricata: controlla la connessione.';
var map=L.map('m').setView([42,12.5],5);
L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'© OpenStreetMap'}).addTo(map);
function dec(s,n){var f=Math.pow(10,n),o=[],i=0,a=0,b=0;
function num(){var r=0,h=0,c;do{c=s.charCodeAt(i++)-63;r|=(c&31)<<h;h+=5}while(c>=32);return r&1?~(r>>1):r>>1}
while(i<s.length){a+=num();b+=num();o.push([a/f,b/f])}return o}
var all=[];
$legs.forEach(function(l){var p=dec(l.p,l.n);if(!p.length)return;
L.polyline(p,{color:l.c,weight:6,dashArray:l.c=='#9E9E9E'?'4 9':null}).addTo(map);all=all.concat(p);
l.s.forEach(function(x){var e=document.createElement('span');e.textContent=x.n;L.circleMarker([x.a,x.o],{radius:5,color:l.c,fillColor:'#fff',fillOpacity:1}).bindPopup(e).addTo(map)})});
if(all.length){map.fitBounds(all,{padding:[20,20]});L.marker(all[0]).addTo(map);L.marker(all[all.length-1]).addTo(map)}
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

@Composable
private fun Feature(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF173B5D)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Cyan, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Color(0xFF91A6C1), fontSize = 10.sp)
        }
    }
}

@Composable
private fun Suggestions(text: String, chosen: Place?, onPick: (Place) -> Unit) {
    var list by remember { mutableStateOf(emptyList<Place>()) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(text, chosen) {
        list = emptyList()
        error = ""
        if (chosen == null && text.length >= 3) {
            delay(500)
            try {
                list = searchPlaces(text)
                if (list.isEmpty()) error = "Nessun luogo trovato. Aggiungi la città."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Suggerimenti non disponibili: ${e.message}"
            }
        }
    }
    if (error.isNotEmpty()) Text(error, color = Ink, fontSize = 12.sp)
    list.forEach { p ->
        Text(p.label, color = Ink, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().clickable { onPick(p) }.padding(10.dp))
    }
}

@Composable
private fun TripCard(trip: Trip) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF10243F)), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(trip.summary, color = Cyan, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            trip.legs.forEach { leg ->
                val tint = Color(android.graphics.Color.parseColor(leg.color))
                Column {
                    Box(Modifier.width(48.dp).height(5.dp).background(tint))
                    Text(leg.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(leg.detail, color = Color(0xFFB8CBE0), fontSize = 12.sp)
                    if (leg.warning.isNotBlank()) Text(leg.warning, color = Color(0xFFFFB4AB), fontSize = 11.sp)
                }
            }
        }
    }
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
