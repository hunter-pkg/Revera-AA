package com.music.spotui.ui.immersive.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import app.myspoti.engine.R
import com.music.spotui.data.entity.HomeItem
import com.music.spotui.data.entity.HomeSection
import com.music.spotui.di.Graph
import com.music.spotui.di.SongPlayer
import com.music.spotui.ui.components.onHomeItemClick
import com.music.spotui.ui.components.prefetchHomeItem
import com.music.spotui.ui.components.pressHint
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.immersive.components.ImmersiveCover
import com.music.spotui.ui.immersive.components.ImmersivePlayingBars
import com.music.spotui.ui.immersive.components.ImmersiveShelf
import com.music.spotui.ui.immersive.components.ImmersiveShelfCard
import com.music.spotui.ui.immersive.components.ImmersiveShelfCardWidth
import com.music.spotui.ui.immersive.components.ImmersiveShelfRow
import com.music.spotui.ui.immersive.components.SectionHeader
import com.music.spotui.ui.immersive.components.immersiveClickable
import com.music.spotui.ui.navigation.PlayerSheet
import com.music.spotui.ui.navigation.Routes
import java.util.Calendar

internal data class HeroMood(val greeting: String, val subtitle: String, @DrawableRes val imageRes: Int)

internal fun currentHeroMood(): HeroMood = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> HeroMood("Good morning", "Start the day in rhythm", R.drawable.ima_hero_morning)
    in 12..16 -> HeroMood("Good afternoon", "Keep the momentum going", R.drawable.ima_hero_afternoon)
    in 17..21 -> HeroMood("Good evening", "Let the music flow", R.drawable.ima_hero_evening)
    else -> HeroMood("Late night", "Unwind with your favorites", R.drawable.ima_hero_night)
}

@Composable
internal fun ImaTopBar(
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
    onSettings: () -> Unit,
    onProfile: () -> Unit,
    ytmAvatar: String?,
    ytmInitial: String?,
) {
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Immersive.Gutter, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.weight(1f)) {
            Image(
                painter = painterResource(R.drawable.ic_ima_brand),
                contentDescription = "IMA",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)),
            )
            Text("IMA", style = Immersive.Title.copy(fontSize = 22.sp, letterSpacing = (-0.5).sp), maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeaderCircleIcon(Icons.Rounded.Search, stringResource(R.string.navigationbar_musicappitems_search_title), onSearch)
            HeaderCircleIcon(Icons.Rounded.NotificationsNone, stringResource(R.string.whats_new_title), onNotifications)
            HeaderCircleIcon(Icons.Rounded.Settings, stringResource(R.string.settings_title), onSettings)
            if (ytmInitial != null) AvatarDisc(ytmAvatar, ytmInitial, stringResource(R.string.recently_played_user_profile), onProfile, size = 36.dp)
            else ProfileDisc(onClick = onProfile)
        }
    }
}

@Composable
private fun HeaderCircleIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(36.dp).clip(CircleShape).background(Immersive.Raised).border(1.dp, Immersive.Separator, CircleShape).immersiveClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = Immersive.Text, modifier = Modifier.size(19.dp))
    }
}

@Composable
internal fun ImaHeroBanner(mood: HeroMood, firstPlayable: HomeItem?, navController: NavController) {
    val hasActiveTrack = Graph.currentSongState.title.value.isNotBlank()
    val isPlayingNow = Graph.currentSongState.playingState.value
    val ctaLabel = when {
        isPlayingNow -> "Now playing"
        hasActiveTrack -> "Resume listening"
        else -> "Play something"
    }
    val accent = Immersive.Accent
    val playTint = if (accent.red * 0.299f + accent.green * 0.587f + accent.blue * 0.114f > 0.58f) Color(0xFF0E1117) else Color.White
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Immersive.Gutter)
            .padding(top = 2.dp, bottom = 10.dp)
            .height(84.dp)
            .clip(shape)
            .background(Immersive.Raised)
            .border(1.dp, Immersive.Separator, shape),
    ) {
        Image(painter = painterResource(mood.imageRes), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0.0f to Color(0xEC10141C), 0.56f to Color(0xBA10141C), 0.84f to Color(0x4010141C), 1.0f to Color(0x1810141C)),
            ),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(mood.greeting, style = Immersive.LargeTitle.copy(fontSize = 21.sp, lineHeight = 25.sp, color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(mood.subtitle, style = Immersive.Subhead.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.78f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                    .immersiveClickable(onClick = {
                        when {
                            isPlayingNow -> PlayerSheet.show()
                            hasActiveTrack -> SongPlayer.play()
                            firstPlayable != null -> onHomeItemClick(navController, firstPlayable)
                            else -> navController.navigate(Routes.Search.route)
                        }
                    }),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = ctaLabel, tint = playTint, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
internal fun JumpBackShelf(
    navController: NavController,
    title: String,
    items: List<HomeItem>,
    playingContext: State<String>,
    onMenu: (HomeItem) -> Unit,
    onSeeAll: () -> Unit,
) {
    val keys = remember(items) { homeItemKeys(items) }
    ImmersiveShelf(title = title, onSeeAll = onSeeAll) {
        items(items.size, key = { keys[it] }) { i ->
            val item = items[i]
            val hint = remember(item) { { prefetchHomeItem(item) } }
            ImmersiveShelfCard(
                title = item.name,
                subtitle = item.cardSubtitle().ifBlank { null },
                imageUrl = item.imageUrl,
                onClick = { onHomeItemClick(navController, item) },
                onLongClick = { onMenu(item) },
                modifier = Modifier.width(134.dp).pressHint(hint),
                round = item is HomeItem.Artist,
                playing = item.isPlayingIn(playingContext.value),
                showPlayBadge = true,
            )
        }
    }
}

@Composable
internal fun FeaturedMixSection(
    navController: NavController,
    section: HomeSection,
    playingContext: State<String>,
    onMenu: (HomeItem) -> Unit,
    onSeeAll: (() -> Unit)?,
) {
    val lead = section.items.firstOrNull() ?: return
    val rest = section.items.drop(1)
    val leadPlaying = lead.isPlayingIn(playingContext.value)
    val leadHint = remember(lead) { { prefetchHomeItem(lead) } }
    Column(Modifier.padding(bottom = 24.dp)) {
        SectionHeader(title = section.title, onSeeAll = onSeeAll, subtitle = section.subtitle)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Immersive.Gutter)
                .clip(Immersive.Card)
                .background(Immersive.Raised)
                .border(1.dp, Immersive.Separator, Immersive.Card)
                .pressHint(leadHint)
                .immersiveClickable(onClick = { onHomeItemClick(navController, lead) }, onLongClick = { onMenu(lead) }, pressedScale = 0.985f)
                .padding(14.dp),
        ) {
            Box(Modifier.size(64.dp)) {
                ImmersiveCover(lead.imageUrl, Modifier.fillMaxSize(), RoundedCornerShape(12.dp))
                if (leadPlaying) ImmersivePlayingBars(Modifier.align(Alignment.Center))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(lead.name, style = Immersive.Headline.copy(fontSize = 17.sp, color = if (leadPlaying) Immersive.Accent else Immersive.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = lead.cardSubtitle()
                if (sub.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(sub, style = Immersive.Subhead, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xFFF3EFE6)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF0E1117), modifier = Modifier.size(22.dp))
            }
        }
        if (rest.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            val keys = remember(rest) { homeItemKeys(rest) }
            ImmersiveShelfRow {
                items(rest.size, key = { keys[it] }) { i ->
                    val item = rest[i]
                    val hint = remember(item) { { prefetchHomeItem(item) } }
                    ImmersiveShelfCard(
                        title = item.name,
                        subtitle = item.cardSubtitle(),
                        imageUrl = item.imageUrl,
                        onClick = { onHomeItemClick(navController, item) },
                        onLongClick = { onMenu(item) },
                        modifier = Modifier.width(ImmersiveShelfCardWidth).pressHint(hint),
                        round = item is HomeItem.Artist,
                        playing = item.isPlayingIn(playingContext.value),
                        showPlayBadge = true,
                    )
                }
            }
        }
    }
}

@Composable
internal fun TrackListSection(
    navController: NavController,
    section: HomeSection,
    playingContext: State<String>,
    onMenu: (HomeItem) -> Unit,
    onSeeAll: (() -> Unit)?,
) {
    val rows = remember(section.items) { section.items.take(5) }
    Column(Modifier.padding(bottom = 24.dp)) {
        SectionHeader(title = section.title, onSeeAll = onSeeAll, subtitle = section.subtitle)
        Column(modifier = Modifier.padding(horizontal = Immersive.Gutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { item ->
                val playing = item.isPlayingIn(playingContext.value)
                val hint = remember(item) { { prefetchHomeItem(item) } }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Immersive.Raised.copy(alpha = 0.65f))
                        .pressHint(hint)
                        .immersiveClickable(onClick = { onHomeItemClick(navController, item) }, onLongClick = { onMenu(item) }, pressedScale = 0.99f)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Box(Modifier.size(48.dp)) {
                        ImmersiveCover(item.imageUrl, Modifier.fillMaxSize(), RoundedCornerShape(10.dp))
                        if (playing) ImmersivePlayingBars(Modifier.align(Alignment.Center))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.name, style = Immersive.BodyStrong.copy(color = if (playing) Immersive.Accent else Immersive.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val sub = item.cardSubtitle()
                        if (sub.isNotBlank()) Text(sub, style = Immersive.Subhead, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.size(34.dp).clip(CircleShape).immersiveClickable(onClick = { onMenu(item) }), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = null, tint = Immersive.TextSecondary, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}
