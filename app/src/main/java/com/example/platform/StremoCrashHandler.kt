package com.example.platform

import android.content.Context
import android.util.Log
import com.example.plugin.NetworkSecurityUtils

data class LastCrashRecord(
  val exceptionType: String,
  val sanitizedMessage: String,
  val threadName: String,
  val timestampMillis: Long,
)

/**
 * Installs a defensive default uncaught exception handler that captures sanitized crash diagnostics
 * for inspection inside Settings without ever logging secrets, tokens, or API keys.
 */
object StremoCrashHandler {
  private const val TAG = "StremoCrashGuard"
  private const val PREFS_NAME = "stremo_crash_guard"
  private const val KEY_TYPE = "last_crash_type"
  private const val KEY_MESSAGE = "last_crash_message"
  private const val KEY_THREAD = "last_crash_thread"
  private const val KEY_TIMESTAMP = "last_crash_timestamp"

  @Volatile private var installed = false

  fun install(context: Context) {
    if (installed) return
    synchronized(this) {
      if (installed) return
      val appContext = context.applicationContext
      val previous = Thread.getDefaultUncaughtExceptionHandler()
      Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        runCatching {
          recordNonFatalOrCrash(appContext, thread.name, throwable)
          Log.e(
            TAG,
            "Uncaught exception on ${thread.name}: ${throwable.javaClass.simpleName}",
          )
        }
        previous?.uncaughtException(thread, throwable)
      }
      installed = true
    }
  }

  fun recordNonFatalOrCrash(context: Context, threadName: String, throwable: Throwable) {
    val sanitized = NetworkSecurityUtils.sanitizeSensitiveText(throwable.localizedMessage ?: "Unexpected error")
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_TYPE, throwable.javaClass.simpleName.take(80))
      .putString(KEY_MESSAGE, sanitized.take(240))
      .putString(KEY_THREAD, threadName.take(64))
      .putLong(KEY_TIMESTAMP, System.currentTimeMillis())
      .apply()
  }

  fun readLastCrash(context: Context): LastCrashRecord? {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val timestamp = prefs.getLong(KEY_TIMESTAMP, 0L)
    if (timestamp <= 0L) return null
    val type = prefs.getString(KEY_TYPE, null) ?: return null
    val message = prefs.getString(KEY_MESSAGE, "Unexpected error").orEmpty()
    val thread = prefs.getString(KEY_THREAD, "main").orEmpty()
    return LastCrashRecord(
      exceptionType = type,
      sanitizedMessage = message,
      threadName = thread,
      timestampMillis = timestamp,
    )
  }

  fun clearLastCrash(context: Context) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .clear()
      .apply()
  }
}
