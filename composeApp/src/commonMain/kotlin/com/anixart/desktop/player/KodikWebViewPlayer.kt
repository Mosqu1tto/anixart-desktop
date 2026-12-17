package com.anixart.desktop.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
expect fun KodikWebViewPlayer(
    embedUrl: String,
    modifier: Modifier = Modifier,
    onEnded: (() -> Unit)? = null
)
