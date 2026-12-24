package io.github.rohitkasanwal2708.stopwatch.sample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.rohitkasanwal2708.stopwatch.HttpStopwatch
import io.github.rohitkasanwal2708.stopwatch.addHttpStopwatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class MainActivity : ComponentActivity() {
    // The one line an app writes.
    private val client: OkHttpClient = OkHttpClient.Builder().addHttpStopwatch().build()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                val scope = rememberCoroutineScope()
                var last by remember { mutableStateOf("No call yet") }
                Column(
                    modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Stopwatch sample", style = MaterialTheme.typography.headlineSmall)
                    Text(last, style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { scope.launch { last = send(get("$API/posts/1")) } }) { Text("GET one post") }
                    OutlinedButton(onClick = { scope.launch { last = send(get("$API/posts")) } }) { Text("GET 100 posts") }
                    OutlinedButton(onClick = { scope.launch { last = send(post()) } }) { Text("POST a post") }
                    OutlinedButton(onClick = { scope.launch { last = send(get("$API/missing")) } }) { Text("GET a 404") }
                    OutlinedButton(onClick = { scope.launch { last = send(get("https://no-such-host.invalid/")) } }) { Text("Call a host that does not exist") }
                    OutlinedButton(onClick = { scope.launch { last = homeScreen() } }) { Text("Open a made-up Home screen") }
                    // In a release build the stopwatch is a no-op, so the button is left out.
                    if (HttpStopwatch.isAvailable) {
                        Button(onClick = { HttpStopwatch.open(this@MainActivity) }) { Text("Open the stopwatch") }
                    }
                }
            }
        }
    }

    /**
     * What a screen often does, and what the Insights page gives hints about: one call waits for
     * another although it does not need its answer, and one call is sent twice.
     */
    private suspend fun homeScreen(): String {
        HttpStopwatch.mark("Home opened")
        send(get("$API/users/1"))
        send(get("$API/users/1/todos"))
        coroutineScope { List(2) { async { send(get("$API/users/1/albums")) } }.awaitAll() }
        return "Home: 4 calls sent"
    }

    private fun get(url: String) = Request.Builder().url(url).header("Authorization", "Bearer sample-token").build()

    private fun post() =
        Request.Builder()
            .url("$API/posts")
            .post("""{"title":"hello","body":"from the sample","userId":1}""".toRequestBody("application/json".toMediaType()))
            .build()

    private suspend fun send(request: Request): String =
        withContext(Dispatchers.IO) {
            runCatching { client.newCall(request).execute().use { "${it.code} ${request.method} ${request.url.encodedPath}, ${it.body?.string()?.length} characters" } }
                .getOrElse { "Failed: ${it.message}" }
        }

    private companion object {
        const val API = "https://jsonplaceholder.typicode.com"
    }
}
