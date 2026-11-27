package com.example.tapper

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ActionType {
    TAP,
    LONG_PRESS,
    SWIPE
}

enum class ExecutionMode {
    SEQUENTIAL,
    SIMULTANEOUS
}

data class TapAction(
    val id: Long = System.nanoTime(),
    val name: String = "",
    val type: ActionType = ActionType.TAP,
    val startXRatio: Float = 0.5f,
    val startYRatio: Float = 0.5f,
    val endXRatio: Float = 0.65f,
    val endYRatio: Float = 0.5f,
    val durationMs: Long = 45L,
    val delayAfterMs: Long = 150L,
    val repeatCount: Int = 1,
    val randomOffsetPx: Int = 4,
    val randomDelayMs: Long = 50L,
    val markerSizeDp: Int = 54
) {
    fun displayName(index: Int): String {
        if (name.isNotBlank()) return name
        return when (type) {
            ActionType.TAP -> "点击 ${index + 1}"
            ActionType.LONG_PRESS -> "长按 ${index + 1}"
            ActionType.SWIPE -> "滑动 ${index + 1}"
        }
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("type", type.name)
        .put("startXRatio", startXRatio.toDouble())
        .put("startYRatio", startYRatio.toDouble())
        .put("endXRatio", endXRatio.toDouble())
        .put("endYRatio", endYRatio.toDouble())
        .put("durationMs", durationMs)
        .put("delayAfterMs", delayAfterMs)
        .put("repeatCount", repeatCount)
        .put("randomOffsetPx", randomOffsetPx)
        .put("randomDelayMs", randomDelayMs)
        .put("markerSizeDp", markerSizeDp)

    companion object {
        fun fromJson(json: JSONObject): TapAction {
            val type = runCatching {
                ActionType.valueOf(json.optString("type", ActionType.TAP.name))
            }.getOrDefault(ActionType.TAP)

            return TapAction(
                id = json.optLong("id", System.nanoTime()),
                name = json.optString("name", ""),
                type = type,
                startXRatio = json.optDouble("startXRatio", 0.5).toFloat(),
                startYRatio = json.optDouble("startYRatio", 0.5).toFloat(),
                endXRatio = json.optDouble("endXRatio", 0.65).toFloat(),
                endYRatio = json.optDouble("endYRatio", 0.5).toFloat(),
                durationMs = json.optLong("durationMs", if (type == ActionType.LONG_PRESS) 650L else 45L),
                delayAfterMs = json.optLong("delayAfterMs", 150L),
                repeatCount = json.optInt("repeatCount", 1),
                randomOffsetPx = json.optInt("randomOffsetPx", 4),
                randomDelayMs = json.optLong("randomDelayMs", 50L),
                markerSizeDp = json.optInt("markerSizeDp", 54).coerceIn(38, 88)
            )
        }
    }
}

data class TapScript(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "默认脚本",
    val loopCount: Int = 0,
    val executionMode: ExecutionMode = ExecutionMode.SEQUENTIAL,
    val simultaneousRate: Int = 7,
    val loopIntervalMs: Long = 0L,
    val actions: List<TapAction> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject {
        val actionArray = JSONArray()
        actions.forEach { actionArray.put(it.toJson()) }

        return JSONObject()
            .put("id", id)
            .put("name", name)
            .put("loopCount", loopCount)
            .put("executionMode", executionMode.name)
            .put("simultaneousRate", simultaneousRate.coerceIn(1, MAX_SIMULTANEOUS_RATE))
            .put("loopIntervalMs", loopIntervalMs.coerceIn(0L, MAX_LOOP_INTERVAL_MS))
            .put("actions", actionArray)
            .put("updatedAt", updatedAt)
    }

    companion object {
        const val MAX_SIMULTANEOUS_RATE = 30

        /** 每轮之间的等待上限：60 分钟。 */
        const val MAX_LOOP_INTERVAL_MS = 3_600_000L

        fun defaultScript(): TapScript = TapScript(
            name = "直播点赞",
            loopCount = 0,
            actions = listOf(
                TapAction(
                    name = "点赞点位",
                    type = ActionType.TAP,
                    startXRatio = 0.82f,
                    startYRatio = 0.76f,
                    durationMs = 45L,
                    delayAfterMs = 150L,
                    randomOffsetPx = 4,
                    randomDelayMs = 50L,
                    markerSizeDp = 58
                )
            )
        )

        fun fromJson(json: JSONObject): TapScript {
            val actionsJson = json.optJSONArray("actions") ?: JSONArray()
            val actions = buildList {
                for (index in 0 until actionsJson.length()) {
                    val item = actionsJson.optJSONObject(index) ?: continue
                    add(TapAction.fromJson(item))
                }
            }
            val storedMode = runCatching {
                ExecutionMode.valueOf(json.optString("executionMode", ExecutionMode.SEQUENTIAL.name))
            }.getOrDefault(ExecutionMode.SEQUENTIAL)
            val executionMode = if (
                storedMode == ExecutionMode.SIMULTANEOUS && actions.any { it.type != ActionType.TAP }
            ) {
                ExecutionMode.SEQUENTIAL
            } else {
                storedMode
            }

            return TapScript(
                id = json.optString("id", UUID.randomUUID().toString()),
                name = json.optString("name", "未命名脚本"),
                loopCount = json.optInt("loopCount", 0),
                executionMode = executionMode,
                simultaneousRate = json.optInt("simultaneousRate", 7)
                    .coerceIn(1, MAX_SIMULTANEOUS_RATE),
                loopIntervalMs = json.optLong("loopIntervalMs", 0L)
                    .coerceIn(0L, MAX_LOOP_INTERVAL_MS),
                actions = actions,
                updatedAt = json.optLong("updatedAt", System.currentTimeMillis())
            )
        }
    }
}

enum class RunnerState {
    DISCONNECTED,
    IDLE,
    RUNNING,
    PAUSED
}
