package com.bmindfull.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.bmindfull.core.reflection.Reflection
import com.bmindfull.core.reflection.ReflectionStatus
import com.bmindfull.core.rule.Condition
import com.bmindfull.core.rule.Rule
import com.bmindfull.core.rule.TriggerReason
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.time.Duration.Companion.milliseconds

@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val enabled: Boolean,
    val conditionJson: String,
    val cooldownMillis: Long,
    val reflectionPrompt: String,
    @ColumnInfo(defaultValue = "")
    val verificationPrompt: String,
    val minReflectionLength: Int,
    /** Display order. */
    val position: Int,
)

@Entity(tableName = "reflections")
data class ReflectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val ruleId: String,
    val ruleName: String,
    val reasonsJson: String,
    val text: String?,
    @ColumnInfo(defaultValue = "0")
    val viaVoice: Boolean,
    val audioPath: String?,
    val status: ReflectionStatus,
    val verdictNote: String?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

private val reasonsSerializer = ListSerializer(TriggerReason.serializer())

fun Rule.toEntity(position: Int) = RuleEntity(
    id = id,
    name = name,
    enabled = enabled,
    conditionJson = condition.toJson(),
    cooldownMillis = cooldown.inWholeMilliseconds,
    reflectionPrompt = reflectionPrompt,
    verificationPrompt = verificationPrompt,
    minReflectionLength = minReflectionLength,
    position = position,
)

fun RuleEntity.toDomain() = Rule(
    id = id,
    name = name,
    condition = Condition.fromJson(conditionJson),
    cooldown = cooldownMillis.milliseconds,
    reflectionPrompt = reflectionPrompt,
    verificationPrompt = verificationPrompt,
    minReflectionLength = minReflectionLength,
    enabled = enabled,
)

fun Reflection.toEntity() = ReflectionEntity(
    id = id,
    ruleId = ruleId,
    ruleName = ruleName,
    reasonsJson = Json.encodeToString(reasonsSerializer, reasons),
    text = text,
    viaVoice = viaVoice,
    audioPath = audioPath,
    status = status,
    verdictNote = verdictNote,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
)

fun ReflectionEntity.toDomain() = Reflection(
    id = id,
    ruleId = ruleId,
    ruleName = ruleName,
    reasons = Json.decodeFromString(reasonsSerializer, reasonsJson),
    text = text,
    viaVoice = viaVoice,
    audioPath = audioPath,
    status = status,
    verdictNote = verdictNote,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
)
