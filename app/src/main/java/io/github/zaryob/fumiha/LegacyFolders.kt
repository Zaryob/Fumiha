package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.core.ui.raisedBox
import io.github.zaryob.fumiha.core.ui.plane
import io.github.zaryob.fumiha.core.ui.TitleFont
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.zaryob.fumiha.library.PhoneFolderAgain
import io.github.zaryob.fumiha.library.PhoneFoldersAgain
import io.github.zaryob.fumiha.library.libraryCloth
import io.github.zaryob.fumiha.reader.selectionMenuIsSheet
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalCloth
import io.github.zaryob.fumiha.core.ui.InkSecondary

/*
 * Earlier builds read book folders straight from storage, with "All files access", and saved
 * them, and the books in them, by their file:// paths. Fumiha now reaches folders only through
 * Android's file picker, so such a folder is chosen once more; what was read and written in
 * its books then moves to the same books found through the picker.
 */

private const val EXTERNAL_STORAGE = "com.android.externalstorage.documents"

/** Whether [sourceUri] is a folder saved by an earlier build that Fumiha can no longer read. */
internal fun isLegacyFolder(sourceUri: String): Boolean = sourceUri.startsWith("file:")

/**
 * The document Android's file picker shows for [fileUri], a file or folder on device storage,
 * or null when it is elsewhere. Primary storage is [primaryRoot]; a card or USB volume is under
 * /storage, named by its id.
 */
internal fun legacyDocumentUri(
    fileUri: String,
    primaryRoot: String = Environment.getExternalStorageDirectory().absolutePath,
): Uri? {
    val path = Uri.parse(fileUri).path?.trimEnd('/') ?: return null
    val documentId = when {
        path == primaryRoot -> "primary:"
        path.startsWith("$primaryRoot/") -> "primary:" + path.removePrefix("$primaryRoot/")
        path.startsWith("/storage/") -> path.removePrefix("/storage/").let {
            it.substringBefore('/') + ":" + it.substringAfter('/', "")
        }
        else -> return null
    }
    return DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE, documentId)
}

/**
 * Whether [sourceUri] is the whole Downloads folder of the device's own storage, which Android's file
 * picker lets nobody choose: its books are chosen one by one.
 */
internal fun isDownloadsFolder(sourceUri: String): Boolean = isFolderOfStorage(
    Uri.parse(sourceUri).path, Environment.getExternalStorageDirectory().absolutePath, Environment.DIRECTORY_DOWNLOADS,
)

/** Whether [path] is the folder [name] at the head of the storage at [root], and not one inside it. */
internal fun isFolderOfStorage(path: String?, root: String, name: String): Boolean = path?.trimEnd('/') == "$root/$name"

/** Where the picker opens to choose [sourceUri] again: the same folder, when Android allows it. */
internal fun legacyFolderPickerStart(sourceUri: String): Uri? = legacyDocumentUri(sourceUri)

/** Asks for each folder an earlier build saved to be chosen again in Android's file picker. */
@Composable
internal fun LegacyFolderDialog(state: UiState, dispatch: (String) -> Unit) {
    if (state.s("screen") == "reader" || state.b("lib.legacyLater")) return
    val folders = state.catalog?.sources.orEmpty().filter { isLegacyFolder(it.uri) }
    if (selectionMenuIsSheet()) {
        // What is chosen is marked in the colour the library behind it has.
        CompositionLocalProvider(LocalCloth provides libraryCloth(state)) {
            PhoneFoldersAgain(
                folders.map { PhoneFolderAgain(it.uri, it.name, blocked = isDownloadsFolder(it.uri)) },
                onChoose = { dispatch("catalog:relinkFolder:$it") },
                onClose = { dispatch("set:lib.legacyLater:true") },
                onPick = { dispatch("catalog:openFile") },
            )
        }
        return
    }
    if (folders.isEmpty()) return
    Dialog(onDismissRequest = { dispatch("set:lib.legacyLater:true") }) {
        io.github.zaryob.fumiha.core.ui.UndimmedOnEInk()
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().raisedBox(1.5.dp).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                stringResource(R.string.legacy_folder_title),
                color = Ink, fontFamily = TitleFont, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold,
            )
            Text(stringResource(R.string.legacy_folder_body), color = Ink, fontSize = 14.sp, lineHeight = 20.sp)
            folders.forEach { folder ->
                val downloads = isDownloadsFolder(folder.uri)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(folder.name, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (downloads) stringResource(R.string.legacy_folder_downloads) else Uri.parse(folder.uri).path.orEmpty(),
                            color = InkSecondary, fontSize = 13.sp, lineHeight = 18.sp,
                        )
                    }
                    if (downloads) DialogButton(stringResource(R.string.legacy_folder_pick), strong = true) { dispatch("catalog:openFile") }
                    else DialogButton(stringResource(R.string.legacy_folder_choose), strong = true) {
                        dispatch("catalog:relinkFolder:${folder.uri}")
                    }
                }
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                DialogButton(stringResource(R.string.legacy_folder_later), strong = false) {
                    dispatch("set:lib.legacyLater:true")
                }
            }
        }
    }
}

@Composable
internal fun DialogButton(label: String, strong: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .plane(if (strong) 1.5.dp else 1.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Ink, fontSize = 14.sp, fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal)
    }
}
