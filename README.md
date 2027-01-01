# okhttp-stopwatch

See every OkHttp call your Android app makes, on a screen inside the app: what was sent, what came
back, and **where the time went** (DNS, connect, TLS, send, wait for the server, download, and your
own code before and after).

One line of code. Debug builds only: the release build gets a no-op with the same API.

> Version 1.0.0 is on Maven Central. See [Setup](#setup).

| Calls | One call | Timeline | Insights |
|---|---|---|---|
| <img src="docs/screenshots/calls.png" width="200" alt="List of calls with status and total time"> | <img src="docs/screenshots/call-details.png" width="200" alt="One call split into DNS, connect, TLS, request and app code time"> | <img src="docs/screenshots/timeline.png" width="200" alt="Four calls of one screen as bars on a time axis"> | <img src="docs/screenshots/insights.png" width="200" alt="Where the time went, with hints"> |

## What you get

- **Calls**: every call, newest first, with status, total time and whether the connection was new
  or reused. Search, filter by API, show only slow or failed calls, see calls that are still running.
- **Timing**: one call split into its steps as a graph or as exact numbers, next to the average,
  fastest and slowest of the same API.
- **Request and Response**: headers and body of both sides. JSON is laid out, the body can be
  searched and copied. Copy the request as a `curl` command, or send it again from the screen.
- **Timeline**: calls as bars on a time axis, grouped by the moments you name with
  `HttpStopwatch.mark("Home opened")`, so you see what ran together and what waited.
- **Insights**: where all the time went, the slowest APIs, failures, connection reuse, data
  downloaded, and **hints**: the same call sent twice, calls that run one after the other and could
  run together, a host that keeps opening new connections, slow DNS, large answers that are not
  compressed.
- **Compare**: save the numbers as a baseline, change your code, and see each API before and after.
- **Share**: a call or the whole session as a HAR file (opens in Chrome DevTools, Charles and
  others) or the timings as CSV.

Calls are kept in a small database on the device, so they are still there after a crash or a
restart, and a call that was cut off by a crash is shown as such.

## Setup

```kotlin
dependencies {
    debugImplementation("io.github.rohitkasanwal2708:okhttp-stopwatch:1.0.0")
    releaseImplementation("io.github.rohitkasanwal2708:okhttp-stopwatch-no-op:1.0.0")
}
```

```kotlin
val client = OkHttpClient.Builder()
    // ... your own setup ...
    .addHttpStopwatch()   // last, right before build()
    .build()
```

That is all. There is nothing to add to `Application`, no permission and no manifest entry.
Java: `HttpStopwatch.addTo(builder).build()`.

Built and tested with OkHttp 4.12. minSdk 24.

## Opening the screen

| How | Default | Turn off, or use |
|---|---|---|
| "HTTP Stopwatch" icon in the app list | on | `<bool name="httpstopwatch_show_launcher_icon">false</bool>` in your resources |
| Long-press your app's icon, then "HTTP Stopwatch" | on | `<bool name="httpstopwatch_show_shortcut">false</bool>` |
| Notification with the latest call | off | `.showNotification(true)` in the settings; your app needs the notification permission |
| From your own debug menu | | `HttpStopwatch.open(context)` |
| From a settings row, a shortcut or a notification of your own | | `HttpStopwatch.intent(context)` |

`HttpStopwatch.isAvailable` is `false` in the no-op library, so a debug menu can hide its button in
release builds without a build-type check.

## Settings

All optional. Call it once, before the first API call:

```kotlin
HttpStopwatch.configure(
    HttpStopwatchConfig.Builder()
        .redactHeaders("Authorization", "Cookie")
        .redactJsonFields("password", "otp")
        .ignore { request -> request.url.encodedPath.endsWith("/ping") }
        .build(),
)
```

| Setting | Default | What it does |
|---|---|---|
| `enabled(Boolean)` | `true` | `false` records nothing; `HttpStopwatch.setEnabled(true)` turns it on later |
| `maxCalls(Int)` | 200 | calls kept in all |
| `maxCallsPerApi(Int)` | 50 | calls kept of one API, so a chatty one cannot push the others out |
| `keepFor(duration, unit)` | 7 days | older calls are removed |
| `maxStorageBytes(Long)` | 20 MB | over this, the oldest bodies are removed; their timings and headers stay |
| `captureBodies(Boolean)` | `true` | `false` keeps headers and timings only |
| `maxBodyBytes(Long)` | 250 KB | the part of a body that is kept (at most 500 KB) |
| `timingsOnly()` | | shortcut for: no bodies |
| `ignore { request -> }` | none | requests that leave no trace at all |
| `redactHeaders(vararg)` | none | header values stored as `<hidden>` |
| `redactJsonFields(vararg)` | none | JSON values stored as `<hidden>`, in requests and answers |
| `apiNamer { request -> }` | `METHOD /path` | how calls are grouped; by default ids in the path become `{id}` |
| `graphQlOperationNames(Boolean)` | `false` | names a GraphQL call after its `operationName` |
| `slowCallMillis(Long)` | 1000 | from when a call is marked slow |
| `safeToRepeat { request -> }` | GET and HEAD | which calls the screen may send again |
| `tokenRefreshRequests { request -> }` | none | your token-refresh call, so calls that waited for it are left out of the averages |
| `logTag(String?)` | `HttpStopwatch` | one logcat line per call; `null` for none |
| `showNotification(Boolean)` | `false` | a notification with the latest call |

Nothing is hidden by default: a debugging tool that hides the token cannot give you a `curl`
command that runs. If your debug builds talk to real accounts, use `redactHeaders` and
`redactJsonFields`. Files you share (HAR) always have the login headers hidden.

## Recipes

**Only for some people** (an internal build, a hidden switch):

```kotlin
HttpStopwatch.configure(HttpStopwatchConfig.Builder().enabled(false).build())
// later, for the people who should have it
HttpStopwatch.setEnabled(true)
```

**In an automated test**, fail when an API gets slow:

```kotlin
HttpStopwatch.addListener { call ->
    if (call.api == "GET /v1/home") check(call.totalMillis < 800) { "Home took ${call.totalMillis} ms" }
}
```

The listener gets the API name, method, URL, status, error, every step in milliseconds, whether the
connection was reused and the size of the answer. It is called on a background thread.

**A client you do not build yourself** (from an SDK, or already built):

```kotlin
val client = HttpStopwatch.attach(existingClient)   // same pool, dispatcher and interceptors
```

**Several clients**: add the stopwatch to each. They share one screen.

**By hand**, if you want full control of the order:

```kotlin
OkHttpClient.Builder()
    .eventListenerFactory(HttpStopwatch.eventListenerFactory(yourOwnFactoryOrNull))
    .addInterceptor(HttpStopwatch.interceptor())   // after your own interceptors
    .build()
```

**Retrofit, Coil, Apollo, Ktor with the OkHttp engine**: give them the client built above.

## What it costs

- **Release build**: nothing. The no-op library has the same public calls and no code behind them:
  no Room, no Compose, no screen, no icon.
- **App start**: nothing. The database is opened by the first call or by the screen, not at start.
- **Per call**: on the call's own thread the listener only notes times. Measured on a desktop JVM by
  a test in this repository: about 0.1 µs extra per call. Everything else (naming the call, copying
  bodies, writing to the database) runs on one low-priority background thread; in the same test,
  without bodies and without the database, that was about 16 µs per call. Numbers on a phone are
  higher; the split is the same.
- **Bodies**: the answer is copied while your app reads it, up to `maxBodyBytes`. The stopwatch
  never reads ahead and never waits for the end, so streams, server-sent events and large downloads
  pass through as before. Bodies that are not text are not kept.
- **Memory**: the calls are in the database, not in memory. The list is read while the screen is
  open; a call's headers and bodies are read when you open that call.

## Privacy

- Everything stays on the device, in `noBackupFilesDir`, so it is not part of a backup or a device
  transfer. Nothing is sent anywhere.
- The screen is not exported: other apps cannot open it.
- Use it in debug builds. Requests and answers, tokens included, are stored in plain text unless
  you redact them.

## Not included

On purpose, to stay small: mocking or rewriting answers, network throttling, WebSocket messages,
a desktop viewer, clients other than OkHttp.

## How it works

OkHttp tells an `EventListener` when each step of a call starts and ends; that gives the timings.
An application interceptor wraps the answer's body to copy what your app reads. `addHttpStopwatch()`
adds both and keeps an existing listener of yours working.

## Building

```bash
./gradlew :okhttp-stopwatch:testDebugUnitTest :okhttp-stopwatch-no-op:testDebugUnitTest
```

```bash
./gradlew :sample:installDebug
```

The modules: `library/` (the real one), `library-no-op/` (for release builds), `sample/` (an app
with a few buttons to try it). `library/src/apiCheck` is compiled by the tests of both libraries,
so a public call that exists in only one of them breaks the build.

Inside `library/`, everything an app may call is in the top package (`HttpStopwatch`,
`HttpStopwatchConfig`, `HttpCall`). The rest is under `internal/` and can change at any time:

| Package | What is in it |
|---|---|
| `internal/data` | capture and storage: the listener, the body copy, the recorder, the Room database |
| `internal/model` | plain data types; imports nothing else |
| `internal/report` | what is worked out from the calls: insights, hints, compare, cURL, HAR, CSV |
| `internal/ui` | the Compose screens; they read through `StopwatchRepository` only |

The public API of both libraries is written down in `library/api` and `library-no-op/api`, and
the build fails when the code no longer matches. After a change you mean to make:

```bash
./gradlew apiDump
```

## License

Apache License 2.0. See [LICENSE](LICENSE).
