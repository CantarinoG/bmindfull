package com.bmindfull.core.trigger

class TriggerRegistry(plugins: Collection<TriggerPlugin>) {
    private val byType: Map<String, TriggerPlugin>

    init {
        val duplicate = plugins.groupBy { it.typeId }.entries.firstOrNull { it.value.size > 1 }
        require(duplicate == null) { "Duplicate trigger plugin type: ${duplicate?.key}" }
        byType = plugins.associateBy { it.typeId }
    }

    val all: Collection<TriggerPlugin> get() = byType.values

    fun find(typeId: String): TriggerPlugin? = byType[typeId]

    fun require(typeId: String): TriggerPlugin =
        byType[typeId] ?: error("Unknown trigger type: $typeId")
}
