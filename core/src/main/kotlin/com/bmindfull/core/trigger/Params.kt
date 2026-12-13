package com.bmindfull.core.trigger

/** Something the platform must grant before a trigger can work. */
enum class Capability { Location, BackgroundLocation, NotificationAccess, UsageAccess }

/** Describes one configurable parameter so a form can be generated for it. */
data class ParamSpec(
    val key: String,
    val label: String,
    val kind: Kind,
    val default: String = "",
    val hint: String? = null,
) {
    enum class Kind { Integer, Decimal, Text, Flag, Apps, Latitude, Longitude }
}

/** Typed, forgiving reads over a trigger's stored string parameters. */
class Params(private val values: Map<String, String>) {
    fun int(key: String, default: Int): Int = values[key]?.trim()?.toIntOrNull() ?: default

    fun double(key: String, default: Double): Double = values[key]?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: default

    fun bool(key: String, default: Boolean): Boolean = values[key]?.trim()?.lowercase()?.let { it == "true" } ?: default

    /** Comma- or newline-separated values, e.g. package names. */
    fun set(key: String): Set<String> =
        values[key].orEmpty().split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun text(key: String, default: String = ""): String = values[key] ?: default
}
