package io.github.rohitkasanwal2708.stopwatch.internal.model

/** A call that has started and not ended yet. */
internal data class RunningCall(
    val id: Long,
    val startedAtMillis: Long,
    val api: String,
    val url: String,
)

/** Why a body has no text, or that it is not whole. */
internal enum class BodyNote {
    /** The whole body is kept. */
    COMPLETE,

    /** There was no body. */
    EMPTY,

    /** Only the start is kept: it was over the size limit, or the app stopped reading early. */
    CUT,

    /** An image, a file or other bytes that are not text. */
    NOT_TEXT,

    /** The app had not read the answer when this was written. */
    NOT_READ,

    /** A request body that can be written only once, so it could not be copied. */
    ONE_SHOT,

    /** Compressed in a way that is not unpacked here. */
    ENCODED,

    /** Bodies are turned off in the settings. */
    OFF,

    /** The client has the timing listener only, without the part that copies bodies. */
    NOT_CAPTURED,

    /** Dropped later to stay under the storage limit. */
    REMOVED,
}

internal data class BodyText(
    /** Null when nothing is kept; [note] says why. */
    val text: String?,
    val note: BodyNote,
    val contentType: String? = null,
    /** Size as sent or received, when it is known. */
    val bytes: Long? = null,
)

/** What one call sent and what came back. Lives in the database only, and is read when a call is opened. */
internal data class Exchange(
    val callId: Long,
    val method: String,
    /** The whole URL, query included. */
    val url: String,
    val requestHeaders: List<Pair<String, String>>,
    val requestBody: BodyText,
    /** Empty when no answer came. */
    val responseHeaders: List<Pair<String, String>>,
    val responseBody: BodyText,
) {
    /** Roughly what this takes on disk. */
    val storedBytes: Long
        get() =
            (requestBody.text?.length ?: 0).toLong() + (responseBody.text?.length ?: 0) +
                (requestHeaders + responseHeaders).sumOf { it.first.length + it.second.length }
}
