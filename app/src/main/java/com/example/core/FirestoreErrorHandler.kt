package com.example.core

import android.util.Log
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"), UPDATE("update"), DELETE("delete"), LIST("list"), GET("get"), WRITE("write")
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val payload = JSONObject().apply {
        put("error", exception.message ?: exception.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("storage", "device-local")
    }
    Log.e("LocalVault", payload.toString(), exception)
    return payload.toString()
}
