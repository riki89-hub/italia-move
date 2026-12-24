package it.italiamove.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val Navy = Color(0xFF101B32)
private val Blue = Color(0xFF2457E6)
private val Pale = Color(0xFFF3F6FC)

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
    var server by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("Inserisci partenza e destinazione. Il motore nazionale sarà collegato al server nella prossima fase.") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Blue,
            secondary = Color(0xFF13A88A),
            background = Pale,
            surface = Color.White
        )
    ) {
        Scaffold(containerColor = Pale) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Train, contentDescription = null, tint = Blue, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("ITALIA MOVE", color = Navy, fontSize = 25.sp, fontWeight = FontWeight.Black)
                        Text("TUTTI I MEZZI. UN SOLO VIAGGIO.", color = Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = Navy),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Viaggia in tutta Italia", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("Trova la combinazione più veloce tra treni, autobus, metro e tram.", color = Color(0xFFD8E1F5))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AssistChip(onClick = {}, label = { Text("Priorità: più veloce") })
                            Spacer(Modifier.width(8.dp))
                            AssistChip(onClick = {}, label = { Text("Gratuita") })
                        }
                    }
                }

                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = from, onValueChange = { from = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Partenza") },
                            placeholder = { Text("Es. Bari Centrale") },
                            leadingIcon = { Icon(Icons.Default.LocationOn, null) },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = to, onValueChange = { to = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Destinazione") },
                            placeholder = { Text("Es. Roma Termini") },
                            leadingIcon = { Icon(Icons.Default.LocationOn, null) },
                            singleLine = true
                        )
                        Button(
                            onClick = {
                                if (from.isBlank() || to.isBlank()) {
                                    result = "Inserisci sia la partenza sia la destinazione."
                                } else if (server.isBlank()) {
                                    result = "Il progetto Android è pronto. Per calcolare itinerari reali occorre prima configurare il server ITALIA MOVE con i feed ufficiali dei trasporti. Non mostriamo percorsi inventati."
                                } else {
                                    loading = true
                                    result = "Ricerca in corso…"
                                    scope.launch {
                                        result = requestRoute(server, from, to)
                                        loading = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                            enabled = !loading,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (loading) CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White)
                            else {
                                Text("TROVA IL VIAGGIO PIÙ VELOCE", fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.Default.ArrowForward, null)
                            }
                        }
                    }
                }

                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Collegamento al motore", fontWeight = FontWeight.Bold, color = Navy)
                        Text("Indirizzo del server (da configurare)", fontSize = 12.sp, color = Color.Gray)
                        OutlinedTextField(
                            value = server,
                            onValueChange = { server = it.trim() },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("https://tuo-server.it") },
                            singleLine = true
                        )
                        Text("Non inserire un indirizzo casuale: il server deve esporre l'API descritta nel progetto.", fontSize = 11.sp, color = Color.Gray)
                    }
                }

                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Stato del progetto", fontWeight = FontWeight.Bold, color = Navy)
                        StatusLine("App Android", "Interfaccia iniziale pronta", Color(0xFF138A62))
                        StatusLine("Motore itinerari", "Da collegare al server", Color(0xFFD18A18))
                        StatusLine("Dati in tempo reale", "Da integrare per operatore", Color(0xFFD18A18))
                        StatusLine("Copertura nazionale", "Da completare e verificare", Color(0xFFD18A18))
                    }
                }

                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Risultato", fontWeight = FontWeight.Bold, color = Navy)
                        Spacer(Modifier.height(8.dp))
                        Text(result, color = Color(0xFF35415A))
                    }
                }
                Text("ITALIA MOVE · versione 0.1.0 · Dati e percorsi non ancora attivi", color = Color.Gray, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun StatusLine(label: String, status: String, color: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = Navy, fontSize = 13.sp)
        Text(status, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

private suspend fun requestRoute(baseUrl: String, origin: String, destination: String): String =
    withContext(Dispatchers.IO) {
        try {
            val clean = baseUrl.trimEnd('/')
            val connection = (URL("$clean/api/route").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val body = JSONObject()
                .put("origin", origin)
                .put("destination", destination)
                .put("priority", "fastest")
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val response = stream.bufferedReader().use { it.readText() }
            connection.disconnect()
            if (response.isBlank()) "Il server ha restituito una risposta vuota."
            else response
        } catch (e: Exception) {
            "Impossibile raggiungere il server: ${e.localizedMessage ?: "errore di rete"}"
        }
    }
