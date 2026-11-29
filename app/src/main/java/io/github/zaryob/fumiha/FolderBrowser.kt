package io.github.zaryob.fumiha

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import io.github.zaryob.fumiha.data.isDictionaryFile
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.prototype.ui.Icon
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.LocalDispatch
import io.github.zaryob.fumiha.prototype.ui.MirroredRow
import io.github.zaryob.fumiha.prototype.ui.Pager
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.action
import io.github.zaryob.fumiha.prototype.ui.bottomRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val ROW_HEIGHT_DP = 56

/** Where the built-in storage browser is, and whether it is open. */
internal class FolderBrowser {
    var visible by mutableStateOf(false)
        private set
    /** The folder being listed, or null for the list of storage volumes. */
    var current by mutableStateOf<File?>(null)
    var page by mutableIntStateOf(0)
    var pickingDictionary by mutableStateOf(false)
        private set
    var dictionarySystemAvailable by mutableStateOf(true)
    /** Bumped when the app returns to the front, so storage access is checked again. */
    var accessCheck by mutableIntStateOf(0)

    fun open(start: File?, dictionary: Boolean = false) {
        current = start?.takeIf { it.isDirectory }
        page = 0
        pickingDictionary = dictionary
        visible = true
    }

    fun close() {
        visible = false
    }

    fun enter(folder: File?) {
        current = folder
        page = 0
    }
}

internal fun hasStorageAccess(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager()
    else ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

private data class StorageRoot(val label: String, val dir: File)

private fun storageRoots(context: Context): List<StorageRoot> {
    val manager = context.getSystemService(StorageManager::class.java)
    val volumes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        manager?.storageVolumes.orEmpty().mapNotNull { volume ->
            volume.directory?.takeIf { it.canRead() }?.let { StorageRoot(volume.getDescription(context), it) }
        }
    } else emptyList()
    return volumes.ifEmpty {
        listOf(StorageRoot(context.getString(R.string.folder_browser_internal), Environment.getExternalStorageDirectory()))
    }
}

private data class FolderRow(val dir: File, val books: Int, val folders: Int)
private data class FolderListing(val folders: List<FolderRow>, val dictionaries: List<File>, val books: Int)

private fun isBook(file: File) = file.isFile && BookFormat.detect(file.name, "") != null

private fun listFolder(dir: File, pickingDictionary: Boolean): FolderListing {
    val children = dir.listFiles()?.filterNot { it.name.startsWith('.') }.orEmpty()
    val rows = children.filter { it.isDirectory }.sortedBy { it.name.lowercase() }.map { child ->
        val inner = if (pickingDictionary) emptyList() else child.listFiles()?.filterNot { it.name.startsWith('.') }.orEmpty()
        FolderRow(child, inner.count(::isBook), inner.count { it.isDirectory })
    }
    val dictionaries = if (pickingDictionary) children.filter { it.isFile && isDictionaryFile(it.name) }
        .sortedBy { it.name.lowercase() } else emptyList()
    return FolderListing(rows, dictionaries, if (pickingDictionary) 0 else children.count(::isBook))
}

/** Browse local storage for a book folder or dictionary, with access to Android's picker. */
@Composable
internal fun FolderBrowserDialog(
    browser: FolderBrowser,
    addedPaths: Set<String>,
    onPick: (File) -> Unit,
    onPickDictionary: (File) -> Unit,
    onSystemPicker: () -> Unit,
    onRequestAccess: () -> Unit,
) {
    if (!browser.visible) return
    val context = LocalContext.current
    val dictionaries = browser.pickingDictionary
    val canUseSystem = !dictionaries || browser.dictionarySystemAvailable
    val access = remember(browser.accessCheck) { hasStorageAccess(context) }
    val roots = remember(access) { if (access) storageRoots(context) else emptyList() }
    // With a single volume there is nothing to choose between; the browser starts inside it.
    val current = browser.current ?: roots.singleOrNull()?.dir
    val listing by produceState<FolderListing?>(null, current, access, browser.accessCheck, dictionaries) {
        value = null
        if (access && current != null) value = withContext(Dispatchers.IO) { listFolder(current, dictionaries) }
    }
    val dispatch: (String) -> Unit = { action ->
        when {
            action.startsWith("fbpage:") -> browser.page = (browser.page + (action.substringAfter(':').toIntOrNull() ?: 0)).coerceAtLeast(0)
            action == "fbclose" -> browser.close()
            action == "fbsystem" -> {
                browser.close()
                onSystemPicker()
            }
            action == "fbaccess" -> onRequestAccess()
            action == "fbup" -> {
                val parent = current?.parentFile
                val atRoot = roots.any { it.dir.absolutePath == current?.absolutePath }
                browser.enter(if (atRoot || parent == null || !parent.canRead()) null else parent)
            }
            action == "fbadd" -> current?.let {
                browser.close()
                onPick(it)
            }
            action.startsWith("fbroot:") -> roots.getOrNull(action.substringAfter(':').toIntOrNull() ?: -1)?.let { browser.enter(it.dir) }
            action.startsWith("fbdir:") -> listing?.folders?.getOrNull(action.substringAfter(':').toIntOrNull() ?: -1)?.let { browser.enter(it.dir) }
            action.startsWith("fbfile:") -> listing?.dictionaries?.getOrNull(action.substringAfter(':').toIntOrNull() ?: -1)?.let {
                browser.close()
                onPickDictionary(it)
            }
        }
    }
    Dialog(onDismissRequest = browser::close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalDispatch provides dispatch) {
            Column(
                Modifier.fillMaxSize().background(Paper).testTag("folder-browser"),
            ) {
                MirroredRow(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp).bottomRule(1.5.dp).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val title = if (dictionaries) R.string.folder_browser_dictionary_title else R.string.folder_browser_title
                    Text(stringResource(title), Modifier.weight(1f), color = Ink, fontSize = 20.sp,
                        fontWeight = FontWeight.Bold)
                    T(stringResource(R.string.tools_close), "fbclose", horizontalPadding = 12.dp)
                }
                if (!access) {
                    Column(
                        Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(stringResource(R.string.folder_browser_access_title), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        val help = if (dictionaries) R.string.folder_browser_dictionary_access else R.string.folder_browser_access_body
                        Text(stringResource(help), color = Ink, fontSize = 16.sp, lineHeight = 23.sp)
                        T(stringResource(R.string.folder_browser_access_grant), "fbaccess", selected = true)
                        if (canUseSystem) T(stringResource(R.string.folder_browser_system), "fbsystem")
                    }
                    return@Column
                }
                Text(
                    current?.absolutePath ?: stringResource(R.string.folder_browser_volumes),
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    color = InkSecondary, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
                    val perPage = ((maxHeight.value - ROW_HEIGHT_DP) / ROW_HEIGHT_DP).toInt().coerceAtLeast(3)
                    Column {
                        if (current == null) {
                            roots.forEachIndexed { index, root ->
                                FolderLine("folder", root.label, root.dir.absolutePath, "fbroot:$index")
                            }
                            return@Column
                        }
                        val canGoUp = roots.size > 1 || roots.none { it.dir.absolutePath == current.absolutePath }
                        if (canGoUp) FolderLine("back", stringResource(R.string.folder_browser_up), "", "fbup")
                        val folders = listing?.folders.orEmpty()
                        val files = listing?.dictionaries.orEmpty()
                        val rowCount = folders.size + files.size
                        when {
                            listing == null -> Text(stringResource(R.string.folder_browser_loading), Modifier.padding(vertical = 16.dp),
                                color = InkSecondary, fontSize = 16.sp)
                            rowCount == 0 -> Text(stringResource(if (dictionaries) R.string.folder_browser_dictionary_empty else R.string.folder_browser_empty), Modifier.padding(vertical = 16.dp),
                                color = InkSecondary, fontSize = 16.sp)
                            else -> {
                                val pages = (rowCount + perPage - 1) / perPage
                                val page = browser.page.coerceIn(0, (pages - 1).coerceAtLeast(0))
                                for (index in page * perPage until minOf((page + 1) * perPage, rowCount)) {
                                    if (index >= folders.size) {
                                        val fileIndex = index - folders.size
                                        FolderLine("toc", files[fileIndex].name, "", "fbfile:$fileIndex")
                                        continue
                                    }
                                    val row = folders[index]
                                    val detail = listOfNotNull(
                                        pluralStringResource(R.plurals.folder_browser_books, row.books, row.books).takeIf { row.books > 0 },
                                        pluralStringResource(R.plurals.folder_browser_folders, row.folders, row.folders).takeIf { row.folders > 0 },
                                    ).joinToString(" · ")
                                    val added = row.dir.absolutePath in addedPaths
                                    FolderLine("folder", row.dir.name, if (added) stringResource(R.string.folder_browser_added) else detail,
                                        "fbdir:$index", chevron = true)
                                }
                                if (pages > 1) {
                                    Spacer(Modifier.height(8.dp))
                                    Pager("fbpage", page, pages, Modifier.align(Alignment.End))
                                }
                            }
                        }
                    }
                }
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (dictionaries) {
                        Text(stringResource(R.string.folder_browser_dictionary_help), color = InkSecondary, fontSize = 14.sp)
                    } else if (current != null) {
                        val books = listing?.books ?: 0
                        val already = current.absolutePath in addedPaths
                        Text(
                            if (already) stringResource(R.string.folder_browser_added)
                            else pluralStringResource(R.plurals.folder_browser_books_here, books, books),
                            color = InkSecondary, fontSize = 14.sp,
                        )
                        T(stringResource(R.string.folder_browser_add), "fbadd", Modifier.fillMaxWidth(), selected = true, disabled = already)
                    }
                    if (canUseSystem) T(stringResource(R.string.folder_browser_system), "fbsystem", Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun FolderLine(icon: String, label: String, detail: String, action: String, chevron: Boolean = false) {
    MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = ROW_HEIGHT_DP.dp).bottomRule(1.dp).action(action),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { Icon(icon, Modifier.size(24.dp), Ink) }
        Column(Modifier.weight(1f)) {
            Text(label, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotEmpty()) Text(detail, color = InkSecondary, fontSize = 13.sp, maxLines = 1)
        }
        if (chevron) Text("›", color = Ink, fontSize = 22.sp)
    }
}
