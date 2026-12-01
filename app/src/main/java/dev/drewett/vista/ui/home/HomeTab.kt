package dev.drewett.vista.ui.home

import dev.drewett.vista.ui.theme.vistaBackdrop

import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import dev.drewett.vista.domain.AppEntry
import dev.drewett.vista.domain.AppSection
import dev.drewett.vista.domain.ContentCard
import dev.drewett.vista.domain.ContentSection
import dev.drewett.vista.domain.HomeSection
import dev.drewett.vista.domain.Spotlight
import dev.drewett.vista.domain.dominantAspectRatio
import dev.drewett.vista.ui.components.CircleAppCard
import dev.drewett.vista.ui.components.ContentCardView
import dev.drewett.vista.ui.components.DrawableImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val CardWidth = 232.dp
private val ContentImageHeight = 112.dp
private val IconSize = 104.dp
private val RowEdgePadding = 48.dp
private val PanelTopPadding = 24.dp
private val CardShape = RoundedCornerShape(14.dp)

// Fires content focus once per process so tab sweeps don't get their focus stolen.
private var initialFocusDone = false

// Anchors the focused item so its leading edge lands exactly at the content padding — the row
// (and column) slide under a fixed focus ring, respecting the left/top padding.
@OptIn(ExperimentalFoundationApi::class)
private fun leadingSpec(padPx: Float) = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = offset - padPx
}

// Row focus scrolls the whole shelf, including its title, rather than just the image.
@OptIn(ExperimentalFoundationApi::class)
private val shelfScrollSpec = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

@Composable
fun HomeTab(
    sections: List<HomeSection>,
    favourites: Set<String>,
    onLaunch: (AppEntry) -> Unit,
    onLaunchContent: (ContentCard) -> Unit,
    onAppLongPress: (AppEntry) -> Unit,
    topBarFocus: FocusRequester,
    contentFocus: FocusRequester,
    resetSignal: Int,
    modifier: Modifier = Modifier,
    photo: ImmichBackgroundState = ImmichBackgroundState(),
    calendarPanel: (@Composable () -> Unit)? = null,
    heroAction: (@Composable () -> Unit)? = null,
) {
    var focused by remember { mutableStateOf<Spotlight?>(null) }
    val heroItem = focused ?: sections.firstOrNull()?.let { firstSpotlightOf(it) }
    val density = LocalDensity.current
    var firstShelfHeight by remember(sections.firstOrNull()?.key) {
        mutableStateOf(if(sections.firstOrNull() is AppSection) 180.dp else 260.dp)
    }

    BoxWithConstraints(modifier.fillMaxSize().vistaBackdrop()) {
        // Immersive full-bleed hero behind everything.
        val photoFile = photo.file
        if (photoFile != null) PhotoBackground(photoFile, photo.fit) else HeroBackground(heroItem)
        // Start with one complete shelf at the bottom. Down scrolls the hero away,
        // leaving the previous and selected shelves together in the viewport.
        val heroHeight = (maxHeight - firstShelfHeight - 56.dp).coerceAtLeast(0.dp)
            SectionsList(
                sections = sections,
                onFocus = { focused = it },
                onLaunch = onLaunch,
                onLaunchContent = onLaunchContent,
                onAppLongPress = onAppLongPress,
                topBarFocus = topBarFocus,
                contentFocus = contentFocus,
                resetSignal = resetSignal,
                modifier = Modifier.fillMaxSize(),
                heroHeight = heroHeight,
                onFirstShelfHeight = { height -> firstShelfHeight = with(density) { height.toDp() } },
                hero = {
                    Column(Modifier.fillMaxSize().padding(start = RowEdgePadding, end = 40.dp, top = PanelTopPadding)) {
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            HeroInfo(item = heroItem, modifier = Modifier.weight(1f).padding(end = 24.dp))
                            if (calendarPanel != null) Box(Modifier.width(320.dp)) { calendarPanel() }
                        }
                        heroAction?.invoke()
                        photo.offlineHost?.let { host ->
                            Text(
                                text = if (photoFile != null) "Can't reach the photo server. Showing cached photos."
                                    else "Can't reach the photo server ($host). Retrying…",
                                color = Color.White.copy(alpha = 0.85f),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 8.dp)
                                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                },
            )
    }
}

@Composable
private fun HeroBackground(item: Spotlight?) {
    val bg = MaterialTheme.colorScheme.background
    val ambient = rememberAmbient(item?.banner)
    val wash by animateColorAsState(ambient ?: bg, tween(600), label = "wash")

    Box(Modifier.fillMaxSize()) {
        Crossfade(targetState = item, animationSpec = tween(450), label = "heroBg") { current ->
            when {
                // Large copy of the selected thumbnail, anchored top-right. A soft blur hides
                // the upscaling of low-resolution YouTube thumbnails.
                current?.posterUri != null -> AsyncImage(
                    model = current.posterUri,
                    contentDescription = null,
                    // Blur needs Android 12+; on Fire OS 8 (Android 11) dim instead so upscaling stays soft.
                    modifier = Modifier.fillMaxSize().then(
                        if (dev.drewett.vista.data.system.Platform.supportsBlur) Modifier.blur(6.dp)
                        else Modifier.alpha(0.7f)),
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopEnd,
                )

                // Apps have no high-res art — use an ambient colour wash from the icon/banner.
                current?.banner != null -> Box(
                    Modifier.fillMaxSize().background(
                        Brush.radialGradient(
                            colors = listOf(wash.copy(alpha = 0.55f), Color.Transparent),
                            radius = 1400f,
                        ),
                    ),
                )
            }
        }
        // Scrims: left + bottom fade to background so text and rows stay readable.
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
            0f to bg.copy(alpha = 0.92f), 0.3f to bg.copy(alpha = 0.6f), 0.6f to Color.Transparent)))
        // Long, eased fade at the bottom so the image melts into the shelves.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0.25f to Color.Transparent, 0.45f to bg.copy(alpha = 0.25f), 0.6f to bg.copy(alpha = 0.6f),
            0.75f to bg.copy(alpha = 0.88f), 1f to bg)))
    }
}

@Composable
private fun HeroInfo(item: Spotlight?, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = item,
        transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) },
        label = "heroInfo",
        modifier = modifier,
    ) { current ->
        if (current != null) {
            Column {
                Text(
                    text = current.subtitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = current.title,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 40.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (current.metadata != null) {
                    Text(
                        text = current.metadata,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
                        modifier = Modifier.padding(top = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (current.description != null) {
                    Text(
                        text = current.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SectionsList(
    sections: List<HomeSection>,
    onFocus: (Spotlight) -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onLaunchContent: (ContentCard) -> Unit,
    onAppLongPress: (AppEntry) -> Unit,
    topBarFocus: FocusRequester,
    contentFocus: FocusRequester,
    resetSignal: Int,
    modifier: Modifier = Modifier,
    heroHeight: Dp,
    onFirstShelfHeight: (Int) -> Unit,
    hero: @Composable () -> Unit,
) {
    val firstItem = contentFocus
    var focusedRow by remember { mutableStateOf<String?>(null) }
    var focusedSection by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val rowPadPx = with(density) { RowEdgePadding.toPx() }

    LaunchedEffect(focusedSection) {
        // Item zero is the hero; section N starts at item N + 1.
        listState.animateScrollToItem(if(focusedSection == 0) 0 else focusedSection)
    }

    var observedReset by remember { mutableStateOf(resetSignal) }
    LaunchedEffect(resetSignal) {
        if (resetSignal != observedReset && sections.isNotEmpty()) {
            runCatching { listState.scrollToItem(0) }
            runCatching { firstItem.requestFocus() }
        }
        observedReset = resetSignal
    }

    CompositionLocalProvider(LocalBringIntoViewSpec provides shelfScrollSpec) {
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .focusProperties {
                exit = { direction -> if (direction == FocusDirection.Up || direction == FocusDirection.Left) topBarFocus else FocusRequester.Default }
            },
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item(key = "hero") { Box(Modifier.height(heroHeight).fillMaxWidth().clipToBounds()) { hero() } }
        itemsIndexed(sections, key = { _, s -> s.key }) { sectionIndex, section ->
            val rowFocused = focusedRow == section.key
            val rowAlpha by animateFloatAsState(
                if (focusedRow == null || rowFocused) 1f else 0.34f, tween(250), label = "rowAlpha",
            )

            // All items in a content row share the row's dominant poster aspect.
            val contentAspect = (section as? ContentSection)?.items?.dominantAspectRatio() ?: (16f / 9f)
            val contentCardW = ContentImageHeight * contentAspect

            Column(
                modifier = Modifier
                    .onSizeChanged { if(sectionIndex == 0) onFirstShelfHeight(it.height) }
                    .alpha(rowAlpha)
                    .onFocusChanged { if (it.hasFocus) { focusedRow = section.key; focusedSection = sectionIndex } },
            ) {
                RowHeader(section)
                // Anchored scroll keeps the focused card at the leading pivot (ring looks fixed),
                // but at the end of the row the list can't scroll further so the ring moves right.
                CompositionLocalProvider(LocalBringIntoViewSpec provides leadingSpec(rowPadPx)) {
                    LazyRow(
                            contentPadding = PaddingValues(horizontal = RowEdgePadding),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier
                                .padding(vertical = 8.dp)
                                .focusGroup()
                                .focusProperties {
                                    exit = { dir ->
                                        if (dir == FocusDirection.Left) {
                                            topBarFocus
                                        } else if(dir == FocusDirection.Right) {
                                            FocusRequester.Cancel
                                        } else {
                                            FocusRequester.Default
                                        }
                                    }
                                },
                        ) {
                            when (section) {
                                is AppSection -> itemsIndexed(section.items, key = { _, a -> a.packageName }) { itemIndex, app ->
                                    CardSlot(firstItem.takeIf { sectionIndex == 0 && itemIndex == 0 }) {
                                        CircleAppCard(
                                            entry = app,
                                            onClick = { onLaunch(app) },
                                            onLongClick = { onAppLongPress(app) },
                                            flatFocus = true,
                                            modifier = Modifier.size(IconSize).then(if(itemIndex==0) Modifier.railBoundary() else Modifier).cardFocus { onFocus(app.toSpotlight()) },
                                        )
                                    }
                                }

                                is ContentSection -> itemsIndexed(section.items, key = { _, c -> c.stableKey }) { itemIndex, card ->
                                    CardSlot(firstItem.takeIf { sectionIndex == 0 && itemIndex == 0 }) {
                                        ContentCardView(
                                            card = card,
                                            onClick = { onLaunchContent(card) },
                                            flatFocus = true,
                                            aspectRatio = contentAspect,
                                            modifier = Modifier.width(contentCardW).then(if(itemIndex==0) Modifier.railBoundary() else Modifier).cardFocus { onFocus(card.toSpotlight(section.title)) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }

@Composable
private fun RowHeader(section: HomeSection) {
    val providerIcon = (section as? ContentSection)?.providerIcon
    androidx.compose.foundation.layout.Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = RowEdgePadding, bottom = 8.dp),
    ) {
        if (providerIcon != null) {
            DrawableImage(
                drawable = providerIcon,
                contentDescription = null,
                modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Fit,
            )
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = section.title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun CardSlot(focusRequester: FocusRequester?, content: @Composable () -> Unit) {
    Box(modifier = if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier) {
        content()
    }
}

@Composable
private fun rememberAmbient(banner: Drawable?): Color? {
    return produceState<Color?>(initialValue = null, banner) {
        value = banner?.let { drawable ->
            withContext(Dispatchers.Default) {
                runCatching {
                    val bmp = drawable.toBitmap(width = 96, height = 54, config = Bitmap.Config.ARGB_8888)
                    val palette = Palette.from(bmp).generate()
                    val c = palette.getVibrantColor(palette.getMutedColor(palette.getDominantColor(0)))
                    if (c != 0) Color(c) else null
                }.getOrNull()
            }
        }
    }.value
}

private fun Modifier.cardFocus(onFocused: () -> Unit): Modifier =
    this.onFocusChanged { if (it.hasFocus) onFocused() }

private fun firstSpotlightOf(section: HomeSection): Spotlight? = when (section) {
    is AppSection -> section.items.firstOrNull()?.toSpotlight()
    is ContentSection -> section.items.firstOrNull()?.toSpotlight(section.title)
}

private fun AppEntry.toSpotlight() = Spotlight(label, categoryLabel(this), null, null, banner, null)

private fun ContentCard.toSpotlight(sectionTitle: String) =
    Spotlight(title, sectionTitle, metadataLine, description, null, posterArtUri)

private fun categoryLabel(entry: AppEntry): String = when {
    entry.isGame -> "Game"
    entry.category == ApplicationInfo.CATEGORY_VIDEO -> "Video"
    entry.category == ApplicationInfo.CATEGORY_AUDIO -> "Music"
    entry.category == ApplicationInfo.CATEGORY_SOCIAL -> "Social"
    entry.category == ApplicationInfo.CATEGORY_NEWS -> "News"
    entry.isLeanback -> "TV app"
    else -> "App"
}
