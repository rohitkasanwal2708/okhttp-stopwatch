package io.github.rohitkasanwal2708.stopwatch.internal.data

import okhttp3.Request

/** `GET /v1/orders/{id}`. Ids are left out, so every order's details count as one API. */
internal fun defaultApiNameOf(request: Request): String {
    val path = request.url.encodedPathSegments.joinToString("/") { if (isId(it)) "{id}" else it }
    return "${request.method} /$path"
}

/** A number, a UUID, or a long run of hex digits such as a database key. */
private fun isId(segment: String): Boolean =
    when {
        segment.isEmpty() -> false
        segment.all { it.isDigit() } -> true
        segment.length == UUID_LENGTH && segment.count { it == '-' } == UUID_DASHES -> segment.all { it == '-' || it.isHexDigit() }
        else -> segment.length >= MIN_HEX_ID_LENGTH && segment.all { it.isHexDigit() }
    }

private fun Char.isHexDigit(): Boolean = isDigit() || lowercaseChar() in 'a'..'f'

private const val UUID_LENGTH = 36
private const val UUID_DASHES = 4
private const val MIN_HEX_ID_LENGTH = 16
