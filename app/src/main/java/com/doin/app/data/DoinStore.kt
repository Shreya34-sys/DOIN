package com.doin.app.data

import android.content.Context
import com.doin.app.model.ActiveTimerState
import com.doin.app.model.DoinPersistentState
import com.doin.app.model.FocusMode
import com.doin.app.model.FocusSessionRecord
import com.doin.app.model.FocusTimerStatus
import com.doin.app.model.RoutineTemplate
import com.doin.app.model.TaskBlock
import com.doin.app.model.TaskCategory
import com.doin.app.model.TemplateBlockSpec
import com.doin.app.model.UserPreferences
import com.doin.app.model.UserProfile
import org.json.JSONArray
import org.json.JSONObject

interface DoinStore {
    fun load(): DoinPersistentState
    fun save(state: DoinPersistentState)
}

class InMemoryDoinStore(
    initial: DoinPersistentState = DoinPersistentState()
) : DoinStore {
    private var current: DoinPersistentState = initial
    override fun load(): DoinPersistentState = current
    override fun save(state: DoinPersistentState) {
        current = state
    }
}

class SharedPreferencesDoinStore(context: Context) : DoinStore {
    private val device = DeviceRecords(context, null)
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): DoinPersistentState {
        val raw = prefs.getString(KEY_STATE, null)
        return device.merge(raw?.let { runCatching { StateJson.decode(it) }.getOrNull() } ?: DoinPersistentState())
    }

    override fun save(state: DoinPersistentState) {
        prefs.edit().putString(KEY_STATE, StateJson.encode(device.split(state))).apply()
    }

    companion object {
        private const val PREFS_NAME = "doin_app_store"
        private const val KEY_STATE = "persistent_state_v1"
    }
}

internal object StateJson {
    fun encode(state: DoinPersistentState): String {
        val root = JSONObject()

        val tasksArr = JSONArray()
        state.tasks.forEach { t ->
            tasksArr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("dateIso", t.dateIso)
                    put("startMinute", t.startMinute)
                    put("endMinute", t.endMinute)
                    put("categoryId", t.categoryId)
                    put("isCompleted", t.isCompleted)
                    put("isRecurring", t.isRecurring)
                    put("isCalendarImported", t.isCalendarImported)
                    put("notes", t.notes)
                }
            )
        }
        root.put("tasks", tasksArr)

        val sessionsArr = JSONArray()
        state.sessions.forEach { s ->
            sessionsArr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("taskId", s.taskId ?: JSONObject.NULL)
                    put("categoryId", s.categoryId)
                    put("dateIso", s.dateIso)
                    put("startWallMs", s.startWallMs)
                    put("endWallMs", s.endWallMs)
                    put("durationMs", s.durationMs)
                    put("mode", s.mode.name)
                }
            )
        }
        root.put("sessions", sessionsArr)

        val catsArr = JSONArray()
        state.categories.forEach { c ->
            catsArr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("colorHex", c.colorHex)
                }
            )
        }
        root.put("categories", catsArr)

        val templatesArr = JSONArray()
        state.templates.forEach { tpl ->
            val blocksArr = JSONArray()
            tpl.blocks.forEach { b ->
                blocksArr.put(
                    JSONObject().apply {
                        put("title", b.title)
                        put("startMinute", b.startMinute)
                        put("endMinute", b.endMinute)
                        put("categoryId", b.categoryId)
                        put("isRecurring", b.isRecurring)
                    }
                )
            }
            templatesArr.put(
                JSONObject().apply {
                    put("id", tpl.id)
                    put("name", tpl.name)
                    put("blocks", blocksArr)
                }
            )
        }
        root.put("templates", templatesArr)

        root.put(
            "profile",
            JSONObject().apply {
                put("displayName", state.profile.displayName)
                put("subtitle", state.profile.subtitle)
                put("focusGoalMinutes", state.profile.focusGoalMinutes)
                put("wakeUpMinute", state.profile.wakeUpMinute)
                put("sleepMinute", state.profile.sleepMinute)
                put("selectedGoals", JSONArray(state.profile.selectedGoals.toList()))
                put("isSignedIn", state.profile.isSignedIn)
            }
        )

        root.put(
            "preferences",
            JSONObject().apply {
                put("darkMode", state.preferences.darkMode)
                put("notificationsEnabled", state.preferences.notificationsEnabled)
            }
        )

        root.put(
            "activeTimer",
            JSONObject().apply {
                put("status", state.activeTimer.status.name)
                put("mode", state.activeTimer.mode.name)
                put("taskId", state.activeTimer.taskId ?: JSONObject.NULL)
                put("customMinutes", state.activeTimer.customMinutes)
                put("accumulatedActiveMs", state.activeTimer.accumulatedActiveMs)
                put("activeRunStartWallMs", state.activeTimer.activeRunStartWallMs ?: JSONObject.NULL)
                put("sessionStartedWallMs", state.activeTimer.sessionStartedWallMs ?: JSONObject.NULL)
                put("sessionNumber", state.activeTimer.sessionNumber)
                put("totalSessionsInCycle", state.activeTimer.totalSessionsInCycle)
            }
        )

        val routinesObj = JSONObject()
        state.appliedDayRoutines.forEach { (k, v) -> routinesObj.put(k, v) }
        root.put("appliedDayRoutines", routinesObj)

        root.put("readNotificationIds", JSONArray(state.readNotificationIds.toList()))

        return root.toString()
    }

    fun decode(raw: String): DoinPersistentState {
        val root = JSONObject(raw)

        val tasks = mutableListOf<TaskBlock>()
        root.optJSONArray("tasks")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                tasks.add(
                    TaskBlock(
                        id = o.getString("id"),
                        title = o.getString("title"),
                        dateIso = o.getString("dateIso"),
                        startMinute = o.getInt("startMinute"),
                        endMinute = o.getInt("endMinute"),
                        categoryId = o.getString("categoryId"),
                        isCompleted = o.optBoolean("isCompleted", false),
                        isRecurring = o.optBoolean("isRecurring", false),
                        isCalendarImported = o.optBoolean("isCalendarImported", false),
                        notes = o.optString("notes", "")
                    )
                )
            }
        }

        val sessions = mutableListOf<FocusSessionRecord>()
        root.optJSONArray("sessions")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val modeName = o.optString("mode", FocusMode.POMODORO.name)
                val mode = runCatching { FocusMode.valueOf(modeName) }.getOrDefault(FocusMode.POMODORO)
                sessions.add(
                    FocusSessionRecord(
                        id = o.getString("id"),
                        taskId = if (o.isNull("taskId")) null else o.optString("taskId"),
                        categoryId = o.optString("categoryId", "study"),
                        dateIso = o.getString("dateIso"),
                        startWallMs = o.getLong("startWallMs"),
                        endWallMs = o.getLong("endWallMs"),
                        durationMs = o.getLong("durationMs"),
                        mode = mode
                    )
                )
            }
        }

        val categories = mutableListOf<TaskCategory>()
        root.optJSONArray("categories")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                categories.add(
                    TaskCategory(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        colorHex = o.getLong("colorHex")
                    )
                )
            }
        }

        val templates = mutableListOf<RoutineTemplate>()
        root.optJSONArray("templates")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val blockSpecs = mutableListOf<TemplateBlockSpec>()
                o.optJSONArray("blocks")?.let { bArr ->
                    for (j in 0 until bArr.length()) {
                        val b = bArr.getJSONObject(j)
                        blockSpecs.add(
                            TemplateBlockSpec(
                                title = b.getString("title"),
                                startMinute = b.getInt("startMinute"),
                                endMinute = b.getInt("endMinute"),
                                categoryId = b.getString("categoryId"),
                                isRecurring = b.optBoolean("isRecurring", true)
                            )
                        )
                    }
                }
                templates.add(
                    RoutineTemplate(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        blocks = blockSpecs
                    )
                )
            }
        }

        val profileObj = root.optJSONObject("profile")
        val profile = if (profileObj != null) {
            val goals = mutableSetOf<String>()
            profileObj.optJSONArray("selectedGoals")?.let { arr ->
                for (i in 0 until arr.length()) {
                    goals.add(arr.getString(i))
                }
            }
            UserProfile(
                displayName = profileObj.optString("displayName", ""),
                subtitle = profileObj.optString("subtitle", "Local workspace"),
                focusGoalMinutes = profileObj.optInt("focusGoalMinutes", 240),
                wakeUpMinute = profileObj.optInt("wakeUpMinute", 6 * 60 + 30),
                sleepMinute = profileObj.optInt("sleepMinute", 23 * 60),
                selectedGoals = goals,
                isSignedIn = profileObj.optBoolean("isSignedIn", false)
            )
        } else {
            UserProfile()
        }

        val prefObj = root.optJSONObject("preferences")
        val preferences = if (prefObj != null) {
            UserPreferences(
                darkMode = prefObj.optBoolean("darkMode", true),
                notificationsEnabled = prefObj.optBoolean("notificationsEnabled", true)
            )
        } else {
            UserPreferences()
        }

        val timerObj = root.optJSONObject("activeTimer")
        val activeTimer = if (timerObj != null) {
            val status = runCatching {
                FocusTimerStatus.valueOf(timerObj.optString("status", FocusTimerStatus.IDLE.name))
            }.getOrDefault(FocusTimerStatus.IDLE)
            val mode = runCatching {
                FocusMode.valueOf(timerObj.optString("mode", FocusMode.POMODORO.name))
            }.getOrDefault(FocusMode.POMODORO)
            ActiveTimerState(
                status = status,
                mode = mode,
                taskId = if (timerObj.isNull("taskId")) null else timerObj.optString("taskId"),
                customMinutes = timerObj.optInt("customMinutes", 45),
                accumulatedActiveMs = timerObj.optLong("accumulatedActiveMs", 0L),
                activeRunStartWallMs = if (timerObj.isNull("activeRunStartWallMs")) null else timerObj.optLong("activeRunStartWallMs"),
                sessionStartedWallMs = if (timerObj.isNull("sessionStartedWallMs")) null else timerObj.optLong("sessionStartedWallMs"),
                sessionNumber = timerObj.optInt("sessionNumber", 1),
                totalSessionsInCycle = timerObj.optInt("totalSessionsInCycle", 4)
            )
        } else {
            ActiveTimerState()
        }

        val routines = mutableMapOf<String, String>()
        root.optJSONObject("appliedDayRoutines")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                routines[k] = obj.getString(k)
            }
        }

        val readIds = mutableSetOf<String>()
        root.optJSONArray("readNotificationIds")?.let { arr ->
            for (i in 0 until arr.length()) {
                readIds.add(arr.getString(i))
            }
        }

        return DoinPersistentState(
            tasks = tasks,
            sessions = sessions,
            categories = categories.ifEmpty { TaskCategory.DEFAULT_CATEGORIES },
            templates = if (root.has("templates")) templates else RoutineTemplate.DEFAULT_TEMPLATES,
            profile = profile,
            preferences = preferences,
            activeTimer = activeTimer,
            appliedDayRoutines = routines,
            readNotificationIds = readIds
        )
    }


}
