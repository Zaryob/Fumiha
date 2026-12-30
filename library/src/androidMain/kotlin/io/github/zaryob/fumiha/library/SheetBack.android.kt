package io.github.zaryob.fumiha.library

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

@Composable
internal actual fun SheetBack(onBack: () -> Unit) = BackHandler(onBack = onBack)
