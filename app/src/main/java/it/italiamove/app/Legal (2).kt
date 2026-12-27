package it.italiamove.app

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val EMAIL = "riccardorobot92@gmail.com"

private const val TERMS = """Ultimo aggiornamento: 27 dicembre 2026

Usando ITALIA MOVE accetti queste condizioni.

1. Uso dell'app
L'app è gratuita, per uso personale e non commerciale. Non usarla in modo illecito, non interferire con il suo funzionamento e non sovraccaricare i servizi con richieste automatiche.

2. Disponibilità
L'app può essere aggiornata, modificata o interrotta. Non possiamo garantire che funzioni sempre e senza errori.

3. Servizi di terzi
Percorsi, mappe e informazioni arrivano da servizi esterni, soggetti alle loro condizioni. ITALIA MOVE non è affiliata a Trenitalia, FlixBus, STP o ad altri operatori.

4. Precisione dei dati
Orari, ritardi, fermate, posizioni dei mezzi e prezzi possono essere errati o incompleti. Le posizioni dei mezzi sono stimate. Verifica presso l'operatore prima di partire e non affidarti solo all'app per scelte urgenti o di sicurezza.

5. Sicurezza
Non usare la navigazione mentre guidi. Rispetta segnaletica e norme.

6. Responsabilità
Nei limiti consentiti dalla legge, il gestore non risponde di danni indiretti derivanti dall'uso dell'app. Restano fermi i tuoi diritti di consumatore e le responsabilità che la legge non permette di escludere.

7. Modifiche
Se le condizioni cambiano in modo importante, l'app ti chiederà di accettarle di nuovo.

8. Contatti
$EMAIL"""

private const val PRIVACY = """Ultimo aggiornamento: 27 dicembre 2026

NON RACCOGLIAMO I TUOI DATI.
Il gestore di ITALIA MOVE non raccoglie, non conserva su propri server e non vende dati personali. Contatto: $EMAIL.

1. Cosa non facciamo
Nessun account, pubblicità o strumento di analisi. Non abbiamo un server che riceva i tuoi dati.

2. Dati sul telefono
Ricerche recenti, tratte preferite, giorno/notte e accettazione dei termini. Restano finché cancelli i dati dell'app o la disinstalli. Il backup di Android, se attivo, può includerli.

3. Posizione
Solo se dai il permesso. Serve per mostrarti sulla mappa, cercare vicino a te e navigare. Puoi revocarlo nelle impostazioni.

4. Servizi di terzi
Per rispondere, l'app invia: a Transitous testi cercati, coordinate di partenza e arrivo e zona di mappa; a OpenFreeMap la zona visualizzata; a jsDelivr la richiesta della libreria della mappa; a ViaggiaTreno i numeri dei treni nei risultati e di quelli che apri o tracci. Tutti ricevono il tuo indirizzo IP e applicano le proprie regole.

5. I tuoi diritti
Il gestore non possiede tuoi dati raccolti tramite l'app. Puoi cancellare quelli salvati sul telefono dalle impostazioni. Per i dati ricevuti dai servizi di terzi puoi rivolgerti a loro; per domande scrivi a $EMAIL. Resta il diritto di reclamo al Garante per la protezione dei dati personali.

6. Minori
L'app non è rivolta ai minori di 14 anni."""

@Composable
fun Root() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("opzioni", Context.MODE_PRIVATE) }
    var accepted by remember { mutableStateOf(prefs.getInt("termini", 0) >= 1) }
    if (accepted) {
        ItaliaMoveApp()
        return
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFC9F73A), onPrimary = Color(0xFF111111))) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF161616), contentColor = Color.White) {
            Column(Modifier.systemBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Termini e privacy", fontSize = 28.sp, fontWeight = FontWeight.Black)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Text("Condizioni di servizio", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(TERMS, fontSize = 14.sp)
                    Spacer(Modifier.height(24.dp))
                    Text("Informativa privacy", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(PRIVACY, fontSize = 14.sp)
                }
                Button(onClick = { prefs.edit().putInt("termini", 1).apply(); accepted = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("Accetto i termini di servizio")
                }
                TextButton(onClick = { (context as? Activity)?.finish() }, modifier = Modifier.fillMaxWidth()) { Text("Rifiuto ed esco") }
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, subtitle: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick).padding(16.dp)) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun AboutAndLegal() {
    val uri = LocalUriHandler.current
    var open by remember { mutableStateOf("") }
    fun link(address: String) { runCatching { uri.openUri(address) } }

    Text("ITALIA MOVE · versione 0.2.0", fontWeight = FontWeight.Bold)
    Text("Il nostro scopo: rendere il trasporto pubblico in Italia più semplice, gratis e nel rispetto della privacy.")
    Text("Informazioni legali", fontSize = 20.sp, fontWeight = FontWeight.Bold)
    listOf("Condizioni di servizio" to TERMS, "Informativa privacy" to PRIVACY).forEach { (title, body) ->
        InfoCard(title, if (open == title) "Tocca per chiudere" else "Tocca per leggere") { open = if (open == title) "" else title }
        if (open == title) Text(body, fontSize = 14.sp)
    }
    Text("Contatti", fontSize = 20.sp, fontWeight = FontWeight.Bold)
    InfoCard("Email", EMAIL) { link("mailto:$EMAIL") }
    InfoCard("Progetto", "github.com/riki89-hub/italia-move") { link("https://github.com/riki89-hub/italia-move") }
    Text("Crediti", fontSize = 20.sp, fontWeight = FontWeight.Bold)
    listOf(
        Triple("Transitous", "Percorsi, fermate e orari · fonti dei dati", "https://transitous.org/sources"),
        Triple("MapLibre GL", "Motore della mappa", "https://maplibre.org"),
        Triple("OpenFreeMap e OpenMapTiles", "Stile e dati della mappa", "https://openfreemap.org"),
        Triple("© OpenStreetMap", "Contributori OpenStreetMap", "https://www.openstreetmap.org/copyright"),
        Triple("ViaggiaTreno", "Andamento dei treni Trenitalia", "http://www.viaggiatreno.it"),
        Triple("Material Icons", "Icone", "https://fonts.google.com/icons")
    ).forEach { (name, what, address) -> InfoCard(name, what) { link(address) } }
}
