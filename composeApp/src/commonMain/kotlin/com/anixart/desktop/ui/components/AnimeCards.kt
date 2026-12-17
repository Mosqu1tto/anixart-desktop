package com.anixart.desktop.ui.components

import com.anixart.desktop.ui.rememberInScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.anixart.desktop.data.model.AnixRelease
import com.anixart.desktop.ui.theme.AnixLavender

@Composable
fun AnimeCatalogGrid(
    releases: List<AnixRelease>,
    onReleaseClick: (AnixRelease) -> Unit,
    onLoadMore: (() -> Unit)? = null,
    isLoadingMore: Boolean = false,
    stateKey: String = "grid",
    stateVersion: Any? = null
) {
    LazyVerticalGrid(
        state = rememberInScreen(stateKey, stateVersion) { androidx.compose.foundation.lazy.grid.LazyGridState() },
        columns = GridCells.Adaptive(minSize = 155.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(releases, key = { index, item -> "${item.id}_$index" }) { index, release ->
            if (onLoadMore != null && index >= releases.size - 6 && !isLoadingMore) {
                LaunchedEffect(releases.size) {
                    onLoadMore()
                }
            }
            AnimeCard(
                release = release,
                onClick = { onReleaseClick(release) }
            )
        }

        if (isLoadingMore) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = AnixLavender,
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp
                    )
                }
            }
        }
    }
}

@Composable
fun AnimeCard(
    release: AnixRelease,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1E1E22))
        ) {
            val imageUrl = release.image ?: release.poster
            if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = release.displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = release.displayTitle,
            color = Color(0xFFEAEAF0),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 17.sp
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = release.displayEpisodes,
            color = Color(0xFF8C8C98),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(4.dp))
    }
}

@Composable
fun CollectionCard(
    collection: com.anixart.desktop.data.model.CollectionItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF252525))
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(130.dp).background(Color(0xFF1E1E22))) {
            if (!collection.image.isNullOrBlank()) {
                AsyncImage(collection.image, collection.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Column(modifier = Modifier.padding(12.dp)) {
            Text(collection.title.trim(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(
                listOfNotNull(collection.creator?.login, "${collection.count} тайтлов", "♥ ${collection.favoritesCount}").joinToString(" • "),
                color = Color(0xFF8C8C98), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}
