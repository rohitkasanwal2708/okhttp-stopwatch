package io.github.rohitkasanwal2708.stopwatch.sample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.rohitkasanwal2708.stopwatch.HttpStopwatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class MainActivity : ComponentActivity() {
    // The one line an app writes.
    private val client: OkHttpClient = HttpStopwatch.attach(OkHttpClient())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                val scope = rememberCoroutineScope()
                var last by remember { mutableStateOf("No call yet") }
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Stopwatch sample", style = MaterialTheme.typography.headlineSmall)
                    Button(onClick = { scope.launch { last = send(get("https://jsonplaceholder.typicode.com/posts/1")) } }) { Text("GET one post") }
                    Button(onClick = { scope.launch { last = send(get("https://jsonplaceholder.typicode.com/posts")) } }) { Text("GET 100 posts") }
                    Button(onClick = { scope.launch { last = send(post()) } }) { Text("POST a post") }
                    Button(onClick = { scope.launch { last = send(get("https://jsonplaceholder.typicode.com/missing")) } }) { Text("GET a 404") }
                    Button(onClick = { HttpStopwatch.open(this@MainActivity) }) { Text("Open the stopwatch") }
                    Text(last)
                }
            }
        }
    }

    private fun get(url: String) = Request.Builder().url(url).header("Authorization", "Bearer sample-token").build()

    private fun post() =
        Request.Builder()
            .url("https://jsonplaceholder.typicode.com/posts")
            .post("""{"title":"hello","body":"from the sample","userId":1}""".toRequestBody("application/json".toMediaType()))
            .build()

    private suspend fun send(request: Request): String =
        withContext(Dispatchers.IO) {
            runCatching { client.newCall(request).execute().use { "${it.code} ${request.method} ${request.url.encodedPath}, ${it.body?.string()?.length} characters" } }
                .getOrElse { "Failed: ${it.message}" }
        }
}
