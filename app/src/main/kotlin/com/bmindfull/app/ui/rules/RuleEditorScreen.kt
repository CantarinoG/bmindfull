package com.bmindfull.app.ui.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import com.bmindfull.app.ui.theme.Palette
import com.bmindfull.app.ui.theme.Panel
import com.bmindfull.app.ui.theme.SectionTitle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.bmindfull.app.BMindfullApp
import com.bmindfull.app.system.Capabilities
import com.bmindfull.app.triggers.LocationSource
import com.bmindfull.app.ui.AppPickerDialog
import com.bmindfull.app.ui.PromptTesterDialog
import com.bmindfull.core.trigger.Capability
import com.bmindfull.core.trigger.Params
import com.bmindfull.core.rule.Condition
import com.bmindfull.core.rule.Rule
import com.bmindfull.core.trigger.ParamSpec
import com.bmindfull.core.trigger.TriggerPlugin
import com.bmindfull.core.trigger.TriggerSpec
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.time.Duration.Companion.minutes

private fun newLeafId() = UUID.randomUUID().toString().take(8)

private fun defaultsFor(plugin: TriggerPlugin) = plugin.paramSpecs.associate { it.key to it.default }

/** Edits one rule, or creates a new one when [ruleId] is null. */
@Composable
fun RuleEditorScreen(ruleId: String?, onDone: () -> Unit) {
    val container = (LocalContext.current.applicationContext as BMindfullApp).container
    val plugins = container.triggerRegistry.all.toList().sortedBy { it.displayName }
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val request = rememberCapabilityRequester { tick++ }

    var loaded by remember { mutableStateOf(ruleId == null) }
    var id by remember { mutableStateOf(ruleId ?: UUID.randomUUID().toString()) }
    var name by remember { mutableStateOf("New rule") }
    var enabled by remember { mutableStateOf(true) }
    var cooldown by remember { mutableStateOf("10") }
    var minLength by remember { mutableStateOf("40") }
    var reflectionPrompt by remember { mutableStateOf("What are you doing right now, and is it what you want to be doing?") }
    var verificationPrompt by remember { mutableStateOf("") }
    var root by remember {
        mutableStateOf<Condition>(
            Condition.And(listOf(Condition.Leaf(newLeafId(), TriggerSpec(TIME_DEFAULT, mapOf("minutes" to "30"))))),
        )
    }

    LaunchedEffect(ruleId) {
        if (ruleId != null) container.rules.get(ruleId)?.let { r ->
            id = r.id; name = r.name; enabled = r.enabled
            cooldown = r.cooldown.inWholeMinutes.toString(); minLength = r.minReflectionLength.toString()
            reflectionPrompt = r.reflectionPrompt; verificationPrompt = r.verificationPrompt
            root = r.condition
        }
        loaded = true
    }

    if (!loaded) { Text("Loading…", Modifier.padding(16.dp)); return }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Enabled", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Switch(enabled, { enabled = it })
        }

        SectionTitle("When")
        CompositionLocalProvider(LocalCapabilityTick provides tick, LocalCapabilityRequest provides request) {
            NodeEditor(root, plugins, isRoot = true) { updated -> if (updated != null) root = updated }
        }

        SectionTitle("When it fires")
        OutlinedTextField(
            reflectionPrompt, { reflectionPrompt = it }, Modifier.fillMaxWidth(), minLines = 2,
            label = { Text("What should you reflect about?") },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                minLength, { minLength = it.filter(Char::isDigit) }, Modifier.weight(1f), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                label = { Text("Min characters") },
            )
            OutlinedTextField(
                cooldown, { cooldown = it.filter(Char::isDigit) }, Modifier.weight(1f), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                label = { Text("Cooldown (min)") },
            )
        }
        OutlinedTextField(
            verificationPrompt, { verificationPrompt = it }, Modifier.fillMaxWidth(), minLines = 3,
            label = { Text("Verification prompt (blank = default)") },
            supportingText = { Text("Instructions for the AI that judges this rule's reflections.") },
        )
        var testing by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { testing = true }, modifier = Modifier.fillMaxWidth()) { Text("Test this prompt with examples") }
        if (testing) PromptTesterDialog(verificationPrompt, reflectionPrompt) { testing = false }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    scope.launch {
                        container.rules.save(
                            Rule(
                                id = id,
                                name = name.trim(),
                                condition = root,
                                cooldown = (cooldown.toIntOrNull() ?: 0).minutes,
                                reflectionPrompt = reflectionPrompt.trim(),
                                verificationPrompt = verificationPrompt.trim(),
                                minReflectionLength = minLength.toIntOrNull() ?: 0,
                                enabled = enabled,
                            ),
                        )
                        onDone()
                    }
                },
            ) { Text("Save") }
            OutlinedButton(onClick = onDone) { Text("Cancel") }
            if (ruleId != null) {
                TextButton(onClick = { scope.launch { container.rules.delete(ruleId); onDone() } }) { Text("Delete") }
            }
        }
    }
}

private const val TIME_DEFAULT = "time"

private val LocalCapabilityRequest = compositionLocalOf<(Capability) -> Unit> { {} }

/**
 * Edits one node of the AND/OR tree. [onChange] receives the new node, or null when the user
 * removes it (the root cannot be removed).
 */
@Composable
private fun NodeEditor(
    node: Condition,
    plugins: List<TriggerPlugin>,
    isRoot: Boolean = false,
    onChange: (Condition?) -> Unit,
) {
    when (node) {
        is Condition.Leaf -> LeafEditor(node, plugins, removable = !isRoot, onChange = onChange)
        is Condition.And -> GroupEditor(node, node.children, all = true, plugins, isRoot) { onChange(it) }
        is Condition.Or -> GroupEditor(node, node.children, all = false, plugins, isRoot) { onChange(it) }
    }
}

@Composable
private fun GroupEditor(
    node: Condition,
    children: List<Condition>,
    all: Boolean,
    plugins: List<TriggerPlugin>,
    isRoot: Boolean,
    onChange: (Condition?) -> Unit,
) {
    fun rebuild(newChildren: List<Condition>, newAll: Boolean = all): Condition? = when {
        newChildren.isEmpty() -> null
        newAll -> Condition.And(newChildren)
        else -> Condition.Or(newChildren)
    }

    Panel(Modifier.fillMaxWidth(), accent = if (isRoot) null else Palette.Accent) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(all, { onChange(rebuild(children, true)) }, label = { Text("All of") })
                FilterChip(!all, { onChange(rebuild(children, false)) }, label = { Text("Any of") })
                if (!isRoot) TextButton(onClick = { onChange(null) }) { Text("Remove group") }
            }
            children.forEachIndexed { index, child ->
                NodeEditor(child, plugins) { updated ->
                    val list = children.toMutableList()
                    if (updated == null) list.removeAt(index) else list[index] = updated
                    // A root cannot become empty: keep it as is instead.
                    if (list.isEmpty() && isRoot) return@NodeEditor
                    onChange(rebuild(list))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val first = plugins.first()
                    onChange(rebuild(children + Condition.Leaf(newLeafId(), TriggerSpec(first.typeId, defaultsFor(first)))))
                }) { Text("+ Trigger") }
                OutlinedButton(onClick = {
                    val first = plugins.first()
                    val group = Condition.Or(listOf(Condition.Leaf(newLeafId(), TriggerSpec(first.typeId, defaultsFor(first)))))
                    onChange(rebuild(children + group))
                }) { Text("+ Group") }
            }
        }
    }
}

@Composable
private fun LeafEditor(leaf: Condition.Leaf, plugins: List<TriggerPlugin>, removable: Boolean, onChange: (Condition?) -> Unit) {
    val plugin = plugins.firstOrNull { it.typeId == leaf.trigger.typeId }
    var menu by remember { mutableStateOf(false) }

    Panel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { menu = true }) { Text(plugin?.displayName ?: "Unknown: ${leaf.trigger.typeId}") }
                    DropdownMenu(menu, { menu = false }) {
                        plugins.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.displayName) },
                                onClick = {
                                    menu = false
                                    if (p.typeId != leaf.trigger.typeId) {
                                        onChange(leaf.copy(trigger = TriggerSpec(p.typeId, defaultsFor(p))))
                                    }
                                },
                            )
                        }
                    }
                }
                if (removable) TextButton(onClick = { onChange(null) }) { Text("Remove") }
            }
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val request = LocalCapabilityRequest.current
            val tick = LocalCapabilityTick.current
            val missing = remember(tick, plugin) {
                plugin?.needs.orEmpty().filter { !Capabilities.isGranted(context, it) }
                    // Background location can only be requested once location itself is granted.
                    .filter { it != Capability.BackgroundLocation || Capabilities.isGranted(context, Capability.Location) }
            }
            missing.forEach { capability ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Needs: ${Capabilities.label(capability)}", Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = { request(capability) }) { Text("Grant") }
                }
            }
            if (plugin != null && plugin.paramSpecs.any { it.kind == ParamSpec.Kind.Latitude } &&
                plugin.paramSpecs.any { it.kind == ParamSpec.Kind.Longitude }
            ) {
                val latKey = plugin.paramSpecs.first { it.kind == ParamSpec.Kind.Latitude }.key
                val lonKey = plugin.paramSpecs.first { it.kind == ParamSpec.Kind.Longitude }.key
                UseCurrentLocation { lat, lon ->
                    onChange(leaf.copy(trigger = leaf.trigger.copy(params = leaf.trigger.params + (latKey to lat) + (lonKey to lon))))
                }
            }
            plugin?.paramSpecs?.forEach { spec ->
                ParamField(spec, leaf.trigger.params[spec.key] ?: spec.default) { value ->
                    onChange(leaf.copy(trigger = leaf.trigger.copy(params = leaf.trigger.params + (spec.key to value))))
                }
            }
        }
    }
}

@Composable
private fun UseCurrentLocation(onFound: (String, String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val request = LocalCapabilityRequest.current
    var status by remember { mutableStateOf<String?>(null) }
    Column {
        OutlinedButton(onClick = {
            if (!Capabilities.isGranted(context, Capability.Location)) { request(Capability.Location); return@OutlinedButton }
            status = "Locating…"
            scope.launch {
                val fix = LocationSource.current(context)
                if (fix == null) status = "Could not get a location. Is location turned on?"
                else {
                    onFound(String.format(java.util.Locale.US, "%.6f", fix.latitude), String.format(java.util.Locale.US, "%.6f", fix.longitude))
                    status = "Set to your current location."
                }
            }
        }) { Text("Use my current location") }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun ParamField(spec: ParamSpec, value: String, onValue: (String) -> Unit) {
    when (spec.kind) {
        ParamSpec.Kind.Flag -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(spec.label, Modifier.weight(1f))
            Switch(value.equals("true", ignoreCase = true), { onValue(it.toString()) })
        }
        ParamSpec.Kind.Integer -> OutlinedTextField(
            value, { onValue(it.filter(Char::isDigit)) }, Modifier.fillMaxWidth(), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), label = { Text(spec.label) },
        )
        ParamSpec.Kind.Decimal, ParamSpec.Kind.Latitude, ParamSpec.Kind.Longitude -> OutlinedTextField(
            value, { onValue(it.filter { c -> c.isDigit() || c == '.' || c == '-' || c == ',' }) }, Modifier.fillMaxWidth(),
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), label = { Text(spec.label) },
        )
        ParamSpec.Kind.Text -> OutlinedTextField(
            value, onValue, Modifier.fillMaxWidth(), label = { Text(spec.label) },
            supportingText = spec.hint?.let { { Text(it) } },
        )
        ParamSpec.Kind.Apps -> {
            var picking by remember { mutableStateOf(false) }
            val packages = Params(mapOf("v" to value)).set("v")
            Column {
                Text(spec.label, style = MaterialTheme.typography.labelLarge)
                spec.hint?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                OutlinedButton(onClick = { picking = true }) {
                    Text(if (packages.isEmpty()) "Choose apps" else "${packages.size} app(s) chosen")
                }
            }
            if (picking) {
                AppPickerDialog(spec.label, packages, onDismiss = { picking = false }) {
                    picking = false
                    onValue(it.sorted().joinToString(","))
                }
            }
        }
    }
}
