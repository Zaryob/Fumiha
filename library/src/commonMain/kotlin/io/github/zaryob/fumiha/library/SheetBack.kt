package io.github.zaryob.fumiha.library

import androidx.compose.runtime.Composable

/** Has Back put away a sheet the app's state does not know of, for as long as this is shown. */
@Composable
internal expect fun SheetBack(onBack: () -> Unit)
