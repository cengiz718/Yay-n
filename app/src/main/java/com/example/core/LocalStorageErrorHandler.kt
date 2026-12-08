package com.example.core

import android.util.Log
import com.aistudio.gitvault.BuildConfig
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"), UPDATE("update"), DELETE("delete"), LIST("list"), GET("get"), WRITE("write")
}

/** Builds a local-storage diagnostic without exposing exception details in release logs. */
fun handleLocalStorageError(exception: Throwable, operationType: OperationType, path: String?): String {
    val payload = JSONObject().apply {
        put("error", exception.message ?: exception.javaClass.simpleName)
        put("operationType", operationType.value)
        put("path", path)
        put("storage", "device-local")
    }
    if (BuildConfig.DEBUG) {
        Log.d("LocalVault", "Local storage operation failed: ${operationType.value}")
    }
    return payload.toString()
}
