package io.github.zaryob.fumiha.library

import androidx.compose.runtime.Composable
import io.github.zaryob.fumiha.core.ui.InnerBackHandler

@Composable
internal actual fun SheetBack(onBack: () -> Unit) = InnerBackHandler(onBack = onBack)
