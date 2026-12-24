package com.example.ripple.playground

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.ripple.testing.FakeAiService
import com.example.ripple.testing.FakeMeshService
import com.example.ripple.testing.FakeSecurityService
import com.example.ripple.testing.Samples
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(lightColorScheme(primary = Color(0xFF006B61))) {
                Surface(Modifier.fillMaxSize()) { Playground() }
            }
        }
    }
}

// Replace this screen freely for local experiments.
@Composable
private fun Playground() {
    val mesh = remember { FakeMeshService() }
    val security = remember { FakeSecurityService() }
    val ai = remember { FakeAiService() }
    val scope = rememberCoroutineScope()
    val peers = remember { mesh.discover() }
    var selected by remember { mutableStateOf(peers.first { it.id == Samples.message.recipientId }) }
    var connected by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf(Samples.message.text) }
    var events by remember { mutableStateOf(emptyList<String>()) }
    fun log(event: String) { events = (listOf(event) + events).take(20) }

    Column(
        Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("RIPPLE  /  LOCAL SIMULATION", style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary)
        Text("Playground", style = MaterialTheme.typography.headlineLarge)
        Text("All services are simulated. Use sample data only.")
        HorizontalDivider()
        Text("Nearby peers", style = MaterialTheme.typography.titleMedium)
        peers.forEach { peer ->
            FilterChip(
                selected = peer == selected,
                onClick = { selected = peer },
                enabled = !connected,
                label = { Text(peer.name) }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                if (connected) {
                    mesh.disconnect(selected.id)
                    connected = false
                } else {
                    connected = mesh.connect(selected.id)
                }
                log(if (connected) "Connected to ${selected.name}" else "Disconnected")
            }) { Text(if (connected) "Disconnect" else "Connect") }
            OutlinedButton(onClick = {
                val status = if (security.isTrusted(selected.id)) "trusted" else "untrusted"
                log("${selected.name} is $status")
            }) { Text("Check trust") }
        }
        OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(),
            label = { Text("Message or prompt") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = connected && input.isNotBlank(), onClick = {
                if (mesh.send(selected.id, input.encodeToByteArray())) {
                    val received = mesh.receiveAt(selected.id)?.decodeToString()
                    log("${selected.name} received “$received”")
                } else log("Send failed")
            }) { Text("Send") }
            OutlinedButton(enabled = input.isNotBlank(), onClick = {
                scope.launch { log(ai.reply(input)) }
            }) { Text("Ask mock AI") }
        }
        HorizontalDivider()
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("Activity", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { events = emptyList() }) { Text("Clear") }
        }
        if (events.isEmpty()) Text("Connect to a peer to send a message.")
        events.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}
