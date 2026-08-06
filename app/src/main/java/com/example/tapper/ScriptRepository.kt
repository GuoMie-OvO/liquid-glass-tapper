package com.example.tapper

import android.content.Context
import org.json.JSONArray

class ScriptRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getScripts(): List<TapScript> {
        val stored = prefs.getString(KEY_SCRIPTS, null)
        val parsed = runCatching {
            val array = JSONArray(stored ?: "[]")
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    add(TapScript.fromJson(item))
                }
            }
        }.getOrDefault(emptyList())

        if (parsed.isNotEmpty()) {
            val migrated = parsed.map(::migrateScript)
            if (migrated != parsed) storeScripts(migrated)
            return migrated
        }

        val defaultScript = TapScript.defaultScript()
        storeScripts(listOf(defaultScript))
        setActiveScriptId(defaultScript.id)
        return listOf(defaultScript)
    }

    fun getScript(scriptId: String): TapScript? = getScripts().firstOrNull { it.id == scriptId }

    fun getActiveScript(): TapScript? {
        val scripts = getScripts()
        val activeId = getActiveScriptId()
        return scripts.firstOrNull { it.id == activeId } ?: scripts.firstOrNull()
    }

    fun getActiveScriptId(): String? = prefs.getString(KEY_ACTIVE_SCRIPT_ID, null)

    fun setActiveScriptId(scriptId: String) {
        prefs.edit().putString(KEY_ACTIVE_SCRIPT_ID, scriptId).apply()
    }

    fun saveScript(script: TapScript): TapScript {
        val updatedScript = script.copy(updatedAt = System.currentTimeMillis())
        val current = getScripts().toMutableList()
        val existingIndex = current.indexOfFirst { it.id == updatedScript.id }
        if (existingIndex >= 0) {
            current[existingIndex] = updatedScript
        } else {
            current.add(updatedScript)
        }

        storeScripts(current)
        if (getActiveScriptId() == null) {
            setActiveScriptId(updatedScript.id)
        }
        return updatedScript
    }

    fun deleteScript(scriptId: String) {
        val remaining = getScripts().filterNot { it.id == scriptId }
        val next = remaining.ifEmpty { listOf(TapScript.defaultScript()) }
        storeScripts(next)
        if (getActiveScriptId() == scriptId || getActiveScriptId() == null) {
            setActiveScriptId(next.first().id)
        }
    }

    private fun storeScripts(scripts: List<TapScript>) {
        val array = JSONArray()
        scripts.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_SCRIPTS, array.toString()).apply()
    }

    private fun migrateScript(script: TapScript): TapScript {
        val onlyAction = script.actions.singleOrNull()
        val looksLikeOldDefault = script.name == "默认脚本" &&
            onlyAction?.type == ActionType.TAP &&
            onlyAction.delayAfterMs >= 450L

        return if (looksLikeOldDefault) {
            TapScript.defaultScript().copy(id = script.id, updatedAt = System.currentTimeMillis())
        } else {
            script
        }
    }

    private companion object {
        const val PREFS_NAME = "tap_scripts"
        const val KEY_SCRIPTS = "scripts"
        const val KEY_ACTIVE_SCRIPT_ID = "active_script_id"
    }
}
