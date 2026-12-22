package com.doin.app.data

import android.content.Context
import com.doin.app.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal val collections = mapOf("tasks" to "tasks", "focusSessions" to "sessions", "templates" to "templates")
internal val settings = listOf("settings/profile", "settings/preferences")

// Share the local model codec, but only export explicitly selected fields.
internal fun documents(state: DoinPersistentState): Map<String, String> = buildMap {
    val root = JSONObject(StateJson.encode(state.portable()))
    collections.forEach { (collection, field) ->
        val array = root.getJSONArray(field)
        for (i in 0 until array.length()) {
            val row = array.getJSONObject(i)
            put("$collection/${row.getString("id")}", row.toString())
        }
    }
    val profile = root.getJSONObject("profile")
    profile.remove("isSignedIn")
    put(settings[0], profile.toString())
    put(settings[1], JSONObject().put("darkMode", state.preferences.darkMode)
        .put("categories", root.getJSONArray("categories")).toString())
}

private fun applyDocuments(state: DoinPersistentState, changes: Map<String, String?>): DoinPersistentState {
    val root = JSONObject(StateJson.encode(state))
    collections.forEach { (collection, field) ->
        val rows = root.getJSONArray(field)
        val indexed = linkedMapOf<String, JSONObject>()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            indexed[row.getString("id")] = row
        }
        changes.forEach { (path, value) ->
            if (path.substringBefore('/') == collection) {
                val id = path.substringAfter('/')
                if (value == null) indexed.remove(id)
                else indexed[id] = JSONObject(value).put("id", id)
            }
        }
        root.put(field, JSONArray(indexed.values.toList()))
    }
    changes[settings[0]]?.let { root.put("profile", JSONObject(it).put("isSignedIn", false)) }
    changes[settings[1]]?.let {
        val prefs = JSONObject(it)
        root.getJSONObject("preferences").put("darkMode", prefs.getBoolean("darkMode"))
        root.put("categories", prefs.getJSONArray("categories"))
    }
    val result = StateJson.decode(root.toString())
    val task = state.activeTimer.taskId
    return if (task != null && changes.containsKey("tasks/$task") && changes["tasks/$task"] == null)
        result.copy(activeTimer = ActiveTimerState()) else result
}

// Ordered logical revisions avoid device clock skew. Deletes are terminal for a stable ID.
// Version zero is create-only for imports and built-in defaults.
internal data class Record(val revision: String, val payload: String?) {
    fun beats(other: Record): Boolean = when {
        payload == null && other.payload != null -> true
        other.payload == null -> false
        revision.startsWith("0-") -> false
        other.revision.startsWith("0-") -> true
        else -> revision > other.revision
    }
}

data class SyncStatus(val enabled: Boolean = false, val label: String = "Off", val copied: Boolean = false)

internal fun accountFile(uid: String) =
    "account_" + uid.toByteArray().joinToString("") { "%02x".format(it) }

// Respect a device lock left by an earlier version. Never change it or erase local data.
internal fun isLegacyWorkspaceLocked(context: Context, uid: String): Boolean =
    context.getSharedPreferences("deletion_state", Context.MODE_PRIVATE).contains(accountFile(uid))

internal class AccountStore(
    context: Context,
    private val uid: String,
    private val transport: (String, AccountStore) -> FirestoreSync? = ::FirestoreSync
) : DoinStore {
    private val guest = SharedPreferencesDoinStore(context)
    private val prefs = context.getSharedPreferences(accountFile(uid), Context.MODE_PRIVATE)
    private val device = DeviceRecords(context, uid)
    private var data = device.merge(prefs.getString("state", null)?.let(StateJson::decode) ?: DoinPersistentState())
    private var rows = documents(data)
    private val revisions = JSONObject(prefs.getString("versions", "{}")!!)
    private val dirty = prefs.getStringSet("dirty", emptySet())!!.toMutableSet()
    private var initialized = prefs.getBoolean("initialized", false)
    private var copied = prefs.getBoolean("copied", false)
    private var enabled = prefs.getBoolean("enabled", false)
    val status = MutableStateFlow(SyncStatus(enabled, if (enabled) "Syncing" else "Off", copied))
    private var connection: FirestoreSync? = null
    private var publish: ((DoinPersistentState) -> Unit)? = null

    override fun load() = data

    fun summary(): String {
        val local = guest.load().portable()
        return "${local.tasks.size} tasks, ${local.sessions.size} sessions, ${local.templates.size} templates"
    }

    private fun persist() {
        prefs.edit().putString("state", StateJson.encode(device.split(data)))
            .putString("versions", revisions.toString()).putStringSet("dirty", dirty.toSet())
            .putBoolean("initialized", initialized).putBoolean("copied", copied)
            .putBoolean("enabled", enabled).apply()
    }

    private fun mark(path: String, seed: Boolean = false) {
        val next = if (seed) "0" else {
            val previous = revisions.optString(path).substringBefore('-').toLongOrNull() ?: 0L
            (previous + 1).toString().padStart(19, '0')
        }
        revisions.put(path, "$next-${UUID.randomUUID()}")
        dirty.add(path)
    }

    override fun save(state: DoinPersistentState) {
        if (publish == null) return
        if (state.tasks !== data.tasks || state.sessions !== data.sessions ||
            state.templates !== data.templates || state.profile != data.profile ||
            state.categories !== data.categories || state.preferences.darkMode != data.preferences.darkMode) {
            val after = documents(state)
            (rows.keys + after.keys).forEach { if (rows[it] != after[it]) mark(it) }
            rows = after
        }
        data = state
        persist()
        connection?.flush()
    }

    fun attach(onChange: (DoinPersistentState) -> Unit) {
        publish = onChange
        if (enabled) connect()
    }

    fun close() {
        connection?.close()
        connection = null
        publish = null
    }

    fun configure(turnOn: Boolean, copyDevice: Boolean) {
        if (publish == null) return
        connection?.close()
        connection = null
        if (turnOn && copyDevice && !copied) {
            val local = guest.load().portable()
            val additions = documents(local).filterKeys { it !in settings && !revisions.has(it) && it !in rows }
            data = applyDocuments(data, additions)
            rows = documents(data)
            additions.keys.forEach { mark(it, seed = true) }
            copied = true
        }
        if (turnOn && !initialized) {
            rows.keys.filterNot(revisions::has).forEach { mark(it, seed = true) }
            initialized = true
        }
        enabled = turnOn
        persist()
        publish?.invoke(data)
        status.value = SyncStatus(enabled, if (enabled) "Syncing" else "Off", copied)
        if (enabled) connect()
    }

    private fun connect() {
        connection = transport(uid, this)?.also { it.start() }
    }

    fun hasPending() = dirty.isNotEmpty()
    fun pending(): Map<String, Record> {
        if (dirty.isEmpty()) return emptyMap()
        return dirty.associateWith { Record(revisions.getString(it), rows[it]) }
    }

    // Only authoritative snapshots enter here. Absence is never a deletion.
    fun receive(remote: Map<String, Record>) {
        if (publish == null) return
        val local = pending()
        val accepted = remote.filter { (path, record) ->
            if (path.substringAfter('/').deviceOnly()) return@filter false
            val deletedHere = path !in rows && revisions.has(path)
            !(deletedHere && record.payload != null) &&
                local[path]?.beats(record) != true &&
                (path in dirty || revisions.optString(path) != record.revision)
        }
        if (accepted.isEmpty()) return
        data = applyDocuments(data, accepted.mapValues { it.value.payload })
        rows = documents(data)
        accepted.forEach { (path, record) ->
            revisions.put(path, record.revision)
            dirty.remove(path)
        }
        persist()
        publish?.invoke(data)
    }
}
