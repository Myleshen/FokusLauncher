package com.lu4p.fokuslauncher.ui.feed

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lu4p.fokuslauncher.R
import com.lu4p.fokuslauncher.data.model.FeedEntry
import com.lu4p.fokuslauncher.ui.components.FokusIconButton
import com.lu4p.fokuslauncher.ui.components.FokusTextButton
import com.lu4p.fokuslauncher.ui.components.LauncherIcon
import com.lu4p.fokuslauncher.ui.theme.FokusBackdrop
import com.lu4p.fokuslauncher.ui.util.clickableWithSystemSound
import java.time.Duration
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedPageScreen(
        onClose: () -> Unit,
        onOpenSettings: () -> Unit,
        modifier: Modifier = Modifier,
        viewModel: FeedPageViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    BackHandler(onBack = onClose)

    Surface(color = FokusBackdrop.ScrimColorWithoutBlur, modifier = modifier.fillMaxSize()) {
        Column(
                modifier =
                        Modifier.fillMaxSize()
                                .statusBarsPadding()
                                .navigationBarsPadding()
        ) {
            FeedHeader(
                    enabled = uiState.configured && !uiState.markingAll,
                    onRefresh = viewModel::refresh,
                    onMarkAllRead = viewModel::markAllRead,
            )
            uiState.error?.let { message ->
                Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    !uiState.configured ->
                            FeedMessage(
                                    text = stringResource(R.string.feed_not_configured),
                                    actionLabel = stringResource(R.string.feed_open_settings),
                                    onAction = onOpenSettings,
                            )
                    uiState.loading ->
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    uiState.entries.isEmpty() &&
                            uiState.error != null ->
                            FeedMessage(
                                    text = stringResource(R.string.feed_load_failed),
                                    actionLabel = stringResource(R.string.feed_retry),
                                    onAction = viewModel::refresh,
                            )
                    uiState.entries.isEmpty() ->
                            FeedMessage(text = stringResource(R.string.feed_all_caught_up))
                    else ->
                            PullToRefreshBox(
                                    isRefreshing = uiState.refreshing,
                                    onRefresh = viewModel::refresh,
                                    modifier = Modifier.fillMaxSize(),
                            ) {
                                LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding =
                                                PaddingValues(
                                                        horizontal = 16.dp,
                                                        vertical = 12.dp,
                                                ),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(uiState.entries, key = { it.id }) { entry ->
                                        FeedEntryCard(
                                                entry = entry,
                                                onOpen = {
                                                    openInBrowser(context, entry.url)
                                                    viewModel.markRead(entry.id)
                                                },
                                                onMarkRead = { viewModel.markRead(entry.id) },
                                        )
                                    }
                                    if (uiState.entries.size < uiState.total) {
                                        item(key = "feed_load_more") {
                                            FokusTextButton(
                                                    onClick = viewModel::loadMore,
                                                    modifier =
                                                            Modifier.fillMaxWidth()
                                                                    .padding(vertical = 8.dp),
                                            ) {
                                                Text(stringResource(R.string.feed_load_more))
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
private fun FeedHeader(
        enabled: Boolean,
        onRefresh: () -> Unit,
        onMarkAllRead: () -> Unit,
) {
    Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                    Modifier.fillMaxWidth()
                            .padding(start = 24.dp, end = 8.dp, top = 8.dp, bottom = 4.dp)
    ) {
        Text(
                text = stringResource(R.string.feed_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
        )
        FokusIconButton(onClick = onMarkAllRead, enabled = enabled) {
            LauncherIcon(
                    imageVector = Icons.Default.DoneAll,
                    contentDescription = stringResource(R.string.feed_mark_all_read),
                    tint = MaterialTheme.colorScheme.secondary,
                    iconSize = 24.dp,
            )
        }
        FokusIconButton(onClick = onRefresh, enabled = enabled) {
            LauncherIcon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.feed_refresh),
                    tint = MaterialTheme.colorScheme.secondary,
                    iconSize = 24.dp,
            )
        }
    }
}

@Composable
private fun FeedEntryCard(
        entry: FeedEntry,
        onOpen: () -> Unit,
        onMarkRead: () -> Unit,
) {
    OutlinedCard(
            modifier = Modifier.fillMaxWidth().clickableWithSystemSound(onClick = onOpen),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                        text = entry.feedTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                )
                Text(
                        text = relativeTime(entry.publishedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                )
                FokusIconButton(onClick = onMarkRead) {
                    LauncherIcon(
                            imageVector = Icons.Default.Check,
                            contentDescription = stringResource(R.string.feed_mark_read),
                            tint = MaterialTheme.colorScheme.secondary,
                            iconSize = 18.dp,
                    )
                }
            }
            Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 8.dp),
            )
            if (entry.snippet.isNotBlank()) {
                Text(
                        text = entry.snippet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp, end = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun FeedMessage(
        text: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
) {
    Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize().padding(32.dp),
    ) {
        Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.secondary,
        )
        if (actionLabel != null && onAction != null) {
            FokusTextButton(onClick = onAction, modifier = Modifier.padding(top = 12.dp)) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun relativeTime(publishedAt: Instant): String {
    val minutes = Duration.between(publishedAt, Instant.now()).toMinutes().coerceAtLeast(0)
    return when {
        minutes < 1 -> stringResource(R.string.feed_time_now)
        minutes < 60 -> stringResource(R.string.feed_time_minutes_ago, minutes)
        minutes < 24 * 60 -> stringResource(R.string.feed_time_hours_ago, minutes / 60)
        else -> stringResource(R.string.feed_time_days_ago, minutes / (24 * 60))
    }
}

private fun openInBrowser(context: Context, url: String) {
    if (url.isBlank()) return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        Toast.makeText(context, R.string.feed_open_link_failed, Toast.LENGTH_SHORT).show()
    }
}
