package com.lu4p.fokuslauncher.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lu4p.fokuslauncher.R
import com.lu4p.fokuslauncher.data.local.PreferencesManager
import com.lu4p.fokuslauncher.ui.components.FokusIconButton
import com.lu4p.fokuslauncher.ui.components.FokusTextButton
import com.lu4p.fokuslauncher.ui.components.LauncherIcon
import com.lu4p.fokuslauncher.ui.theme.FokusBackdrop

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedSettingsScreen(
        onNavigateBack: () -> Unit,
        backgroundScrim: Color = FokusBackdrop.ScrimColorWithoutBlur,
        viewModel: FeedSettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var tokenVisible by remember { mutableStateOf(false) }

    Scaffold(
            containerColor = backgroundScrim,
            topBar = {
                FokusSettingsTopBar(
                        titleText = stringResource(R.string.settings_feed_screen_title),
                        onNavigateBack = onNavigateBack,
                        containerColor = Color.Transparent,
                )
            },
    ) { padding ->
        LazyColumn(
                modifier =
                        Modifier.fillMaxSize()
                                .padding(padding)
                                .navigationBarsPadding(),
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                        text = stringResource(R.string.settings_feed_explanation),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
            item {
                OutlinedTextField(
                        value = uiState.baseUrl,
                        onValueChange = viewModel::setBaseUrl,
                        label = { Text(stringResource(R.string.settings_feed_server_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                )
            }
            if (uiState.baseUrl != PreferencesManager.DEFAULT_MINIFLUX_BASE_URL) {
                item {
                    FokusTextButton(
                            onClick = viewModel::resetBaseUrl,
                            modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        Text(stringResource(R.string.settings_feed_reset_url))
                    }
                }
            }
            item {
                OutlinedTextField(
                        value = uiState.token,
                        onValueChange = viewModel::setToken,
                        label = { Text(stringResource(R.string.settings_feed_token_label)) },
                        singleLine = true,
                        visualTransformation =
                                if (tokenVisible) VisualTransformation.None
                                else PasswordVisualTransformation(),
                        trailingIcon = {
                            FokusIconButton(onClick = { tokenVisible = !tokenVisible }) {
                                LauncherIcon(
                                        imageVector =
                                                if (tokenVisible) Icons.Default.VisibilityOff
                                                else Icons.Default.Visibility,
                                        contentDescription =
                                                stringResource(
                                                        if (tokenVisible) R.string.settings_feed_token_hide
                                                        else R.string.settings_feed_token_show
                                                ),
                                        tint = MaterialTheme.colorScheme.secondary,
                                        iconSize = 22.dp,
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                )
            }
            item {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                    FokusTextButton(
                            onClick = viewModel::testConnection,
                            enabled = !uiState.testing,
                    ) {
                        Text(
                                text =
                                        stringResource(
                                                if (uiState.testing) R.string.settings_feed_testing
                                                else R.string.settings_feed_test
                                        )
                        )
                    }
                }
            }
            uiState.testUsername?.let { username ->
                item {
                    Text(
                            text = stringResource(R.string.settings_feed_test_success, username),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }
            uiState.testError?.let { error ->
                item {
                    Text(
                            text = error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }
        }
    }
}
