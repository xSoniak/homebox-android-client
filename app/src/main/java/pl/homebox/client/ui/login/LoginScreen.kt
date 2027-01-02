// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import pl.homebox.client.ui.navigation.headerFade
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role

import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.TextButton
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.text.input.KeyboardCapitalization
import pl.homebox.client.ui.components.LocalNetworkWarning
import pl.homebox.client.ui.components.rememberLocalNetworkRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import pl.homebox.client.ui.components.hideSecretFromAccessibility
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.homebox.client.ui.components.WarningBanner

@Composable
fun LoginScreen(viewModel: LoginViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val localNetwork = rememberLocalNetworkRequester()
    val focus = LocalFocusManager.current
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    val passwordState = rememberTextFieldState()
    val repeatState = rememberTextFieldState()
    val apiKeyState = rememberTextFieldState()
    val keyMode = state.useApiKey && !state.registering

    // Pole hasła trzyma własny stan; przekazujemy zmiany do ViewModelu
    // i czyścimy pole, gdy ViewModel wyczyści hasło (np. po wylogowaniu).
    LaunchedEffect(passwordState) {
        snapshotFlow { passwordState.text.toString() }.collect(viewModel::onPasswordChange)
    }
    LaunchedEffect(state.password) {
        if (state.password.isEmpty() && passwordState.text.isNotEmpty()) passwordState.clearText()
    }
    LaunchedEffect(apiKeyState) {
        snapshotFlow { apiKeyState.text.toString() }.collect(viewModel::onApiKeyChange)
    }
    LaunchedEffect(state.apiKey) {
        if (state.apiKey.isEmpty() && apiKeyState.text.isNotEmpty()) apiKeyState.clearText()
    }
    LaunchedEffect(repeatState) {
        snapshotFlow { repeatState.text.toString() }.collect(viewModel::onRepeatPasswordChange)
    }
    LaunchedEffect(state.repeatPassword) {
        if (state.repeatPassword.isEmpty() && repeatState.text.isNotEmpty()) repeatState.clearText()
    }
    val submit: () -> Unit = {
        focus.clearFocus()
        // Android 17+: najpierw zgoda na sieć lokalną (gdy adres jest lokalny).
        localNetwork.run(listOf(state.primaryUrl, state.secondaryUrl), if (state.registering) viewModel::register else viewModel::login)
    }

    // Box nie narzuca osłonie zegara minimalnej wysokości całego ekranu.
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .imePadding()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical)),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Inventory2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.size(12.dp))
                    Column {
                        Text("HomeBox", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            str(if (state.registering) R.string.register_subtitle else R.string.login_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                state.info?.let { WarningBanner(it) }

                Text(str(R.string.login_server), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                OutlinedTextField(
                    value = state.primaryUrl,
                    onValueChange = viewModel::onPrimaryUrlChange,
                    label = { Text(str(R.string.server_primary)) },
                    placeholder = { Text(str(R.string.login_primary_example)) },
                    leadingIcon = { Icon(Icons.Outlined.Dns, null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    supportingText = { TestResultText(state.primaryTest, str(R.string.login_primary_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.secondaryUrl,
                    onValueChange = viewModel::onSecondaryUrlChange,
                    label = { Text(str(R.string.login_secondary)) },
                    placeholder = { Text(str(R.string.login_secondary_example)) },
                    leadingIcon = { Icon(Icons.Outlined.WifiTethering, null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    supportingText = {
                        TestResultText(state.secondaryTest, str(R.string.server_secondary_hint))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.insecureWarning) {
                    WarningBanner(str(R.string.login_insecure))
                }
                val serverUrls = listOf(state.primaryUrl, state.secondaryUrl)
                LocalNetworkWarning(localNetwork, serverUrls)
                OutlinedButton(
                    onClick = { localNetwork.run(serverUrls, viewModel::testConnections) },
                    enabled = state.primaryUrl.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.NetworkCheck, null)
                    Spacer(Modifier.size(8.dp))
                    Text(str(R.string.login_test))
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    str(if (state.registering) R.string.register_title else R.string.login_account),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (!state.registering) {
                    // Sposób logowania – osobna opcja, nie ukryta pod formularzem.
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !state.useApiKey,
                            onClick = { viewModel.setUseApiKey(false) },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            icon = { SegmentedButtonDefaults.Icon(!state.useApiKey) { Icon(Icons.Outlined.Lock, null, Modifier.size(18.dp)) } },
                        ) { Text(str(R.string.login_method_password)) }
                        SegmentedButton(
                            selected = state.useApiKey,
                            onClick = { viewModel.setUseApiKey(true) },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            icon = { SegmentedButtonDefaults.Icon(state.useApiKey) { Icon(Icons.Outlined.Key, null, Modifier.size(18.dp)) } },
                        ) { Text(str(R.string.login_method_api_key)) }
                    }
                }
                if (keyMode) {
                    OutlinedSecureTextField(
                        state = apiKeyState,
                        label = { Text(str(R.string.login_api_key)) },
                        placeholder = { Text("hb_…") },
                        leadingIcon = { Icon(Icons.Outlined.Key, null) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (passwordVisible) str(R.string.common_hide_password) else str(R.string.common_show_password),
                                )
                            }
                        },
                        textObfuscationMode = if (passwordVisible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
                        supportingText = { Text(str(R.string.login_api_key_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        onKeyboardAction = { submit() },
                        modifier = Modifier.fillMaxWidth().hideSecretFromAccessibility(apiKeyState),
                    )
                } else {
                    if (state.registering) {
                        OutlinedTextField(
                            value = state.name,
                            onValueChange = viewModel::onNameChange,
                            label = { Text(str(R.string.register_name)) },
                            leadingIcon = { Icon(Icons.Outlined.Person, null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    OutlinedTextField(
                        value = state.username,
                        onValueChange = viewModel::onUsernameChange,
                        label = { Text(str(R.string.common_email)) },
                        leadingIcon = { Icon(Icons.Outlined.Email, null) },
                        singleLine = true,
                        isError = state.registering && state.username.isNotBlank() && !state.emailValid,
                        supportingText = if (state.registering && state.username.isNotBlank() && !state.emailValid) {
                            { Text(str(R.string.account_error_email_invalid)) }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedSecureTextField(
                        state = passwordState,
                        label = { Text(str(R.string.common_password)) },
                        leadingIcon = { Icon(Icons.Outlined.Lock, null) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (passwordVisible) str(R.string.common_hide_password) else str(R.string.common_show_password),
                                )
                            }
                        },
                        textObfuscationMode = if (passwordVisible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
                        isError = state.registering && state.passwordTooShort,
                        supportingText = if (state.registering) {
                            { Text(str(R.string.register_password_hint, LoginUiState.MIN_PASSWORD)) }
                        } else null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = if (state.registering) ImeAction.Next else ImeAction.Done,
                        ),
                        onKeyboardAction = { if (!state.registering) submit() else focus.moveFocus(FocusDirection.Down) },
                        modifier = Modifier.fillMaxWidth().hideSecretFromAccessibility(passwordState),
                    )
                    if (state.registering) {
                        OutlinedSecureTextField(
                            state = repeatState,
                            label = { Text(str(R.string.register_repeat_password)) },
                            leadingIcon = { Icon(Icons.Outlined.Lock, null) },
                            textObfuscationMode = if (passwordVisible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
                            isError = state.passwordsDiffer,
                            supportingText = if (state.passwordsDiffer) {
                                { Text(str(R.string.admin_passwords_differ)) }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                            modifier = Modifier.fillMaxWidth().hideSecretFromAccessibility(repeatState),
                        )
                        OutlinedTextField(
                            value = state.inviteCode,
                            onValueChange = viewModel::onInviteCodeChange,
                            label = {
                                Text(str(if (state.inviteRequired) R.string.register_invite_required else R.string.register_invite_optional))
                            },
                            leadingIcon = { Icon(Icons.Outlined.ConfirmationNumber, null) },
                            singleLine = true,
                            supportingText = {
                                Text(
                                    str(
                                        when (state.serverAllowsRegistration) {
                                            false -> R.string.register_invite_hint_required
                                            else -> R.string.register_invite_hint_optional
                                        },
                                    ),
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    // Cały wiersz (z opisem) zaznacza/odznacza opcję.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.toggleable(
                            value = state.rememberPassword,
                            role = Role.Checkbox,
                            onValueChange = viewModel::onRememberChange,
                        ),
                    ) {
                        Checkbox(checked = state.rememberPassword, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                        Column {
                            Text(str(R.string.remember_password), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                str(R.string.login_remember_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                }

                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }

                Button(
                    onClick = submit,
                    enabled = if (state.registering) state.canRegister else state.canSubmit,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(str(if (state.registering) R.string.register_submit else R.string.login_sign_in))
                    }
                }
                // Przełącznik: logowanie ↔ zakładanie konta.
                TextButton(
                    onClick = { viewModel.setRegistering(!state.registering) },
                    enabled = !state.isLoading,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(str(if (state.registering) R.string.register_switch_to_login else R.string.register_switch_to_register))
                }
            }
        }
        // Osłona zegara podczas przewijania formularza, bez przechwytywania dotyku.
        Spacer(Modifier.fillMaxWidth().headerFade().windowInsetsTopHeight(WindowInsets.statusBars))
    }
}

@Composable
internal fun TestResultText(result: TestResult?, default: String) {
    when (result) {
        null -> Text(default)
        TestResult.Running -> Text(str(R.string.login_checking))
        is TestResult.Ok -> Text("✓ ${result.text}", color = MaterialTheme.colorScheme.primary)
        is TestResult.Failed -> Text("✗ ${result.text}", color = MaterialTheme.colorScheme.error)
    }
}
