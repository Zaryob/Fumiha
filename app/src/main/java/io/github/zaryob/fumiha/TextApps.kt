package io.github.zaryob.fumiha

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import io.github.zaryob.fumiha.state.TextApp
import io.github.zaryob.fumiha.state.WEB_SEARCH_APP
import io.github.zaryob.fumiha.state.orderedTextApps

/** The most of a passage that is handed over: more than any dictionary or translator takes, and safely within what an intent carries. */
private const val TEXT_APP_LIMIT = 10_000

private fun processText() = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")

private fun Context.answering(intent: Intent): List<ResolveInfo> =
    if (Build.VERSION.SDK_INT >= 33) packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
    else @Suppress("DEPRECATION") packageManager.queryIntentActivities(intent, 0)

/** The other apps of the device that take chosen words, and the web where something searches it; empty where there is none. */
internal fun textApps(context: Context): List<TextApp> {
    val takers = context.answering(processText()).map { it.activityInfo }
        .filter { it.packageName != context.packageName && it.exported && it.permission == null }
        .map { TextApp(ComponentName(it.packageName, it.name).flattenToString(), it.loadLabel(context.packageManager).toString()) }
    val web = if (context.answering(Intent(Intent.ACTION_WEB_SEARCH)).isEmpty()) emptyList() else listOf(TextApp(WEB_SEARCH_APP, ""))
    return orderedTextApps(takers + web)
}

/** What opens the app with [id], one of [textApps], on [text]; the words are only read there, nothing is asked back. */
internal fun textAppIntent(id: String, text: String): Intent? {
    val words = text.take(TEXT_APP_LIMIT)
    if (id == WEB_SEARCH_APP) return Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, words)
    val component = ComponentName.unflattenFromString(id) ?: return null
    return processText().setComponent(component)
        .putExtra(Intent.EXTRA_PROCESS_TEXT, words).putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
}
