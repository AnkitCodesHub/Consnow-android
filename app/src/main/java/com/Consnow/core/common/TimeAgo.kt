package com.Consnow.core.common

// Converts an ISO timestamp into a relative time string.
fun formatTimeAgo(isoTimestamp: String): String {
    return try {
        val instant = try {
            java.time.Instant.parse(isoTimestamp)
        } catch (_: Exception) {
            return "Unknown"
        }
        val then = instant.toEpochMilli()

        val diffMs = System.currentTimeMillis() - then

        if (diffMs < 0) {
            return "just now"
        }

        val minutes = diffMs / 60_000
        val hours = minutes / 60

        when {
            minutes < 1 -> "just now"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> "${hours}h ago"
            else -> "${hours / 24}d ago"
        }
    } catch (e: Exception) {
        "Unknown"
    }
}

// Converts epoch milliseconds into a relative time string.
fun formatTimeAgoFromMillis(timestamp: Long): String {
    if (timestamp <= 0L) {
        return "Unknown"
    }

    val diffMs = System.currentTimeMillis() - timestamp

    if (diffMs < 0) {
        return "just now"
    }

    val minutes = diffMs / 60_000
    val hours = minutes / 60

    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        hours < 24 -> "${hours}h ago"
        else -> "${hours / 24}d ago"
    }
}
