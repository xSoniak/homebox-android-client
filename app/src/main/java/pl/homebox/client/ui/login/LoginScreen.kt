package pl.homebox.client.ui.login

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role

import pl.homebox.client.util.str
import pl.homebox.client.R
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
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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

    // Pole hasła trzyma własny stan; przekazujemy zmiany do ViewModelu
    // i czyścimy pole, gdy ViewModel wyczyści hasło (np. po wylogowaniu).
    LaunchedEffect(passwordState) {
        snapshotFlow { passwordState.text.toString() }.collect(viewModel::onPasswordChange)
    }
    LaunchedEffect(state.password) {
        if (state.password.isEmpty() && passwordState.text.isNotEmpty()) passwordState.clearText()
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState()),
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
                            str(R.string.login_subtitle),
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
                Text(str(R.string.login_account), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                OutlinedTextField(
                    value = state.username,
                    onValueChange = viewModel::onUsernameChange,
                    label = { Text(str(R.string.common_email)) },
                    leadingIcon = { Icon(Icons.Outlined.Email, null) },
                    singleLine = true,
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
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    onKeyboardAction = {
                        focus.clearFocus()
                        viewModel.login()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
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

                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }

                Button(
                    onClick = {
                        focus.clearFocus()
                        // Android 17+: najpierw zgoda na sieć lokalną (gdy adres jest lokalny).
                        localNetwork.run(listOf(state.primaryUrl, state.secondaryUrl), viewModel::login)
                    },
                    enabled = state.canSubmit,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(str(R.string.login_sign_in))
                    }
                }
            }
        }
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
