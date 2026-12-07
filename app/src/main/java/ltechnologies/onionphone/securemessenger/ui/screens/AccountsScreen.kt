package ltechnologies.onionphone.securemessenger.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.util.UUID
import ltechnologies.onionphone.securemessenger.core.model.AccountCredentials
import ltechnologies.onionphone.securemessenger.core.model.AuthStep
import ltechnologies.onionphone.securemessenger.core.model.AuthStepKind
import ltechnologies.onionphone.securemessenger.core.model.ConnectionResult
import ltechnologies.onionphone.securemessenger.core.model.ProtocolId
import ltechnologies.onionphone.securemessenger.core.model.RegistrationRequest
import ltechnologies.onionphone.securemessenger.core.model.RegistrationResult
import ltechnologies.onionphone.securemessenger.ui.MainViewModel
import ltechnologies.onionphone.securemessenger.ui.components.connectionStateLabel
import ltechnologies.onionphone.securemessenger.ui.components.protocolDisplayName

private enum class FormMode { LOGIN, REGISTER }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AccountsScreen(
    modifier: Modifier = Modifier,
    viewModel: MainViewModel,
    initialProtocol: ProtocolId = ProtocolId.XMPP,
    onClose: (() -> Unit)? = null,
    onConnected: ((accountId: String) -> Unit)? = null,
) {
    var selectedProtocol by remember { mutableStateOf(initialProtocol) }
    var mode by remember { mutableStateOf(FormMode.LOGIN) }
    var displayName by remember { mutableStateOf("") }
    var field1 by remember { mutableStateOf("") }
    var field2 by remember { mutableStateOf("") }
    var field3 by remember { mutableStateOf("") }
    var field4 by remember { mutableStateOf("") }
    var field5 by remember { mutableStateOf("") }
    var ircTls by remember { mutableStateOf(true) }
    var ircUseSasl by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    val accounts by viewModel.accounts.collectAsState()
    val proxyStatus by viewModel.proxyStatus.collectAsStateWithLifecycle()

    // Registration-only state, kept separate from the login form above.
    var regServer by remember { mutableStateOf("") }
    var regUsername by remember { mutableStateOf("") }
    var regPassword by remember { mutableStateOf("") }
    var regConfirmPassword by remember { mutableStateOf("") }
    var pendingSessionId by remember { mutableStateOf<String?>(null) }
    var pendingFields by remember { mutableStateOf<List<ltechnologies.onionphone.securemessenger.core.model.RegistrationField>>(emptyList()) }
    var pendingInstructions by remember { mutableStateOf<String?>(null) }
    val pendingFieldValues = remember { mutableStateMapOf<String, String>() }
    var webViewState by remember { mutableStateOf<RegistrationResult.NeedsWebView?>(null) }
    var matrixSsoStep by remember { mutableStateOf<AuthStep?>(null) }
    var pendingConnectAccountId by remember { mutableStateOf<String?>(null) }

    fun resetRegistrationFlow() {
        pendingSessionId = null
        pendingFields = emptyList()
        pendingInstructions = null
        pendingFieldValues.clear()
        webViewState = null
        matrixSsoStep = null
        pendingConnectAccountId = null
    }

    fun handleRegistrationResult(result: RegistrationResult) {
        when (result) {
            is RegistrationResult.Success -> {
                resetRegistrationFlow()
                statusMessage = "Compte créé et connecté"
                mode = FormMode.LOGIN
            }
            is RegistrationResult.NeedsFields -> {
                pendingSessionId = result.sessionId
                pendingFields = result.fields
                pendingInstructions = result.instructions
                pendingFieldValues.clear()
                statusMessage = result.instructions
            }
            is RegistrationResult.NeedsWebView -> {
                pendingSessionId = result.sessionId
                webViewState = result
            }
            is RegistrationResult.Failure -> {
                resetRegistrationFlow()
                statusMessage = result.reason
            }
        }
    }

    matrixSsoStep?.let { step ->
        val ssoUrl = step.url
        if (ssoUrl.isNullOrBlank()) {
            matrixSsoStep = null
            statusMessage = "URL SSO Matrix manquante"
        } else {
            val (socksHost, socksPort) = viewModel.resolvedSocksEndpoint()
            RegistrationWebViewDialog(
                url = ssoUrl,
                instructions = step.prompt,
                socksHost = socksHost,
                socksPort = socksPort,
                routeViaTor = proxyStatus.config.torRequired,
                onContinue = {},
                onDismiss = {
                    matrixSsoStep = null
                    statusMessage = "SSO Matrix annulé"
                    val abandonedId = pendingConnectAccountId
                    pendingConnectAccountId = null
                    if (abandonedId != null) {
                        viewModel.disconnectAccount(abandonedId)
                    } else {
                        viewModel.cancelMatrixSso()
                    }
                },
                onLoginToken = { loginToken ->
                    matrixSsoStep = null
                    val accountId = pendingConnectAccountId
                    pendingConnectAccountId = null
                    viewModel.continueAuth(
                        ProtocolId.MATRIX,
                        buildMap {
                            put("loginToken", loginToken)
                            accountId?.let { put("accountId", it) }
                        },
                    ) { result ->
                        when (result) {
                            is ConnectionResult.Success -> {
                                if (accountId != null && onConnected != null) {
                                    onConnected(accountId)
                                } else {
                                    statusMessage = "Connecté (SSO Matrix + E2EE)"
                                }
                            }
                            is ConnectionResult.Failure -> statusMessage = result.reason
                        }
                    }
                },
            )
        }
        return
    }

    webViewState?.let { pending ->
        val (socksHost, socksPort) = viewModel.resolvedSocksEndpoint()
        RegistrationWebViewDialog(
            url = pending.url,
            instructions = pending.instructions,
            socksHost = socksHost,
            socksPort = socksPort,
            routeViaTor = proxyStatus.config.torRequired,
            onContinue = {
                val sessionId = pending.sessionId
                webViewState = null
                viewModel.continueRegistration(selectedProtocol, sessionId, emptyMap()) { result ->
                    handleRegistrationResult(result)
                }
            },
            onDismiss = {
                webViewState = null
                resetRegistrationFlow()
            },
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TopAppBar(
            title = { Text("Comptes") },
            navigationIcon = {
                onClose?.let { close ->
                    IconButton(onClick = close) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Fermer")
                    }
                }
            },
        )

        Text("Protocole : ${selectedProtocol.name}")

        if (selectedProtocol != ProtocolId.TELEGRAM &&
            selectedProtocol != ProtocolId.IRC &&
            selectedProtocol != ProtocolId.EMAIL &&
            selectedProtocol != ProtocolId.SIGNAL
        ) {
            TextButton(
                onClick = {
                    mode = if (mode == FormMode.LOGIN) FormMode.REGISTER else FormMode.LOGIN
                    statusMessage = null
                    resetRegistrationFlow()
                },
            ) {
                Text(
                    if (mode == FormMode.LOGIN) {
                        "Pas de compte ? En créer un"
                    } else {
                        "Déjà un compte ? Se connecter"
                    },
                )
            }
        }

        if (mode == FormMode.LOGIN) {
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Nom d'affichage") },
                modifier = Modifier.fillMaxWidth(),
            )

            when (selectedProtocol) {
                ProtocolId.XMPP -> {
                    OutlinedTextField(field1, { field1 = it }, label = { Text("JID (user@domain)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        field2,
                        { field2 = it },
                        label = { Text("Mot de passe") },
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    OutlinedTextField(field3, { field3 = it }, label = { Text("Serveur (optionnel)") }, modifier = Modifier.fillMaxWidth())
                }
                ProtocolId.MATRIX -> {
                    OutlinedTextField(field1, { field1 = it }, label = { Text("Homeserver (ex. matrix.org)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(field2, { field2 = it }, label = { Text("User ID (@user:server, optionnel si SSO)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        field3,
                        { field3 = it },
                        label = { Text("Mot de passe / access token (vide = SSO)") },
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    OutlinedTextField(
                        field4,
                        { field4 = it },
                        label = { Text("Device ID (optionnel avec access token)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                ProtocolId.IRC -> {
                    OutlinedTextField(field1, { field1 = it }, label = { Text("Serveur (ex. irc.libera.chat)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(field2, { field2 = it }, label = { Text("Nick") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        field3,
                        { field3 = it },
                        label = { Text("Port (6697 TLS / 6667 clair)") },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("6697") },
                    )
                    OutlinedTextField(
                        field4,
                        { field4 = it },
                        label = { Text("Mot de passe NickServ / SASL (optionnel)") },
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    OutlinedTextField(
                        field5,
                        { field5 = it },
                        label = { Text("Canaux auto-join (#chan1,#chan2)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = {
                        ircTls = !ircTls
                        // Keep port coherent with TLS when still on a default.
                        val currentPort = field3.trim()
                        if (!ircTls && (currentPort.isBlank() || currentPort == "6697")) {
                            field3 = "6667"
                        } else if (ircTls && (currentPort.isBlank() || currentPort == "6667")) {
                            field3 = "6697"
                        }
                    }) {
                        Text(if (ircTls) "TLS : activé" else "TLS : désactivé")
                    }
                    if (field4.isNotBlank()) {
                        TextButton(onClick = { ircUseSasl = !ircUseSasl }) {
                            Text(
                                if (ircUseSasl) {
                                    "Auth : SASL PLAIN"
                                } else {
                                    "Auth : NickServ"
                                },
                            )
                        }
                    }
                }
                ProtocolId.TELEGRAM -> {
                    Text("Utilisez l'écran Telegram dédié depuis « Ajouter un compte ».")
                }
                ProtocolId.SIGNAL -> {
                    Text("Utilisez l'écran Signal dédié depuis « Ajouter un compte ».")
                }
                ProtocolId.EMAIL -> {
                    Text("Utilisez l'écran Email dédié depuis « Ajouter un compte ».")
                }
            }

            Button(
                onClick = {
                    if (selectedProtocol == ProtocolId.TELEGRAM ||
                        selectedProtocol == ProtocolId.SIGNAL ||
                        selectedProtocol == ProtocolId.EMAIL
                    ) {
                        return@Button
                    }
                    val secrets = when (selectedProtocol) {
                        ProtocolId.XMPP -> mapOf(
                            "jid" to field1.trim(),
                            "password" to field2,
                            "server" to field3,
                        )
                        ProtocolId.MATRIX -> {
                            val secret = field3.trim()
                            buildMap {
                                put("homeserver", field1.trim())
                                put("userId", field2.trim())
                                when {
                                    secret.isBlank() -> Unit // SSO path
                                    secret.startsWith("syt_") -> {
                                        put("accessToken", secret)
                                        field4.trim().takeIf { it.isNotEmpty() }?.let { put("deviceId", it) }
                                    }
                                    else -> put("password", field3)
                                }
                            }
                        }
                        ProtocolId.IRC -> buildMap {
                            put("host", field1.trim())
                            put("nick", field2.trim())
                            put("port", field3.trim().ifBlank { if (ircTls) "6697" else "6667" })
                            put("tls", ircTls.toString())
                            if (field4.isNotBlank()) {
                                if (ircUseSasl) {
                                    put("saslPassword", field4)
                                    put("sasl", "true")
                                } else {
                                    put("nickServPassword", field4)
                                }
                            }
                            if (field5.isNotBlank()) put("channels", field5.trim())
                        }
                        ProtocolId.TELEGRAM,
                        ProtocolId.SIGNAL,
                        ProtocolId.EMAIL,
                        -> emptyMap()
                    }
                    val creds = AccountCredentials(
                        protocol = selectedProtocol,
                        accountId = UUID.randomUUID().toString(),
                        displayName = displayName.ifBlank { selectedProtocol.name },
                        secrets = secrets,
                    )
                    viewModel.connectAccount(creds) { result ->
                        when (result) {
                            is ConnectionResult.Failure -> statusMessage = result.reason
                            is ConnectionResult.Success -> {
                                if (selectedProtocol == ProtocolId.MATRIX) {
                                    viewModel.pendingAuth(ProtocolId.MATRIX, creds.accountId) { step ->
                                        if (step?.kind == AuthStepKind.MATRIX_SSO &&
                                            !step.url.isNullOrBlank()
                                        ) {
                                            pendingConnectAccountId = creds.accountId
                                            matrixSsoStep = step
                                            statusMessage = step.prompt
                                        } else {
                                            onConnected?.invoke(creds.accountId)
                                                ?: run { statusMessage = "Connecté" }
                                        }
                                    }
                                } else {
                                    onConnected?.invoke(creds.accountId)
                                        ?: run { statusMessage = "Connecté" }
                                }
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = selectedProtocol != ProtocolId.TELEGRAM &&
                    selectedProtocol != ProtocolId.SIGNAL &&
                    selectedProtocol != ProtocolId.EMAIL,
            ) {
                Text("Se connecter")
            }
        } else {
            // Registration mode — same protocols, different flow (create a brand new account).
            when (selectedProtocol) {
                ProtocolId.XMPP -> {
                    OutlinedTextField(regServer, { regServer = it }, label = { Text("Domaine (ex. jabber.org)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(regUsername, { regUsername = it }, label = { Text("Nom d'utilisateur souhaité") }, modifier = Modifier.fillMaxWidth())
                }
                ProtocolId.MATRIX -> {
                    OutlinedTextField(regServer, { regServer = it }, label = { Text("Homeserver (ex. matrix.org)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(regUsername, { regUsername = it }, label = { Text("Nom d'utilisateur souhaité") }, modifier = Modifier.fillMaxWidth())
                }
                else -> Text("La création de compte n'est pas disponible pour ce protocole.")
            }

            if (selectedProtocol == ProtocolId.XMPP || selectedProtocol == ProtocolId.MATRIX) {
                OutlinedTextField(
                    regPassword,
                    { regPassword = it },
                    label = { Text("Mot de passe") },
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                )
                OutlinedTextField(
                    regConfirmPassword,
                    { regConfirmPassword = it },
                    label = { Text("Confirmer le mot de passe") },
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                )

                if (pendingSessionId != null && pendingFields.isNotEmpty()) {
                    pendingInstructions?.let { Text(it) }
                    pendingFields.forEach { field ->
                        OutlinedTextField(
                            value = pendingFieldValues[field.key].orEmpty(),
                            onValueChange = { pendingFieldValues[field.key] = it },
                            label = { Text(field.label) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Button(
                        onClick = {
                            val sessionId = pendingSessionId ?: return@Button
                            viewModel.continueRegistration(selectedProtocol, sessionId, pendingFieldValues.toMap()) { result ->
                                handleRegistrationResult(result)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Continuer")
                    }
                } else {
                    Button(
                        onClick = {
                            if (regPassword != regConfirmPassword) {
                                statusMessage = "Les mots de passe ne correspondent pas"
                                return@Button
                            }
                            if (regServer.isBlank() || regUsername.isBlank() || regPassword.isBlank()) {
                                statusMessage = "Merci de remplir tous les champs"
                                return@Button
                            }
                            val request = RegistrationRequest(
                                protocol = selectedProtocol,
                                server = regServer.trim(),
                                username = regUsername.trim(),
                                password = regPassword,
                            )
                            viewModel.registerAccount(request) { result ->
                                handleRegistrationResult(result)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Créer le compte")
                    }
                }
            }
        }

        statusMessage?.let { Text(it) }

        Text("Comptes connectés : ${accounts.size}")
        accounts.forEach { account ->
            var confirmDelete by remember(account.id) { mutableStateOf(false) }
            RowAccount(
                label = "${protocolDisplayName(account.protocol)} : ${account.displayName} (${connectionStateLabel(account.connectionState)})",
                onDelete = { confirmDelete = true },
            )
            if (confirmDelete) {
                AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text("Supprimer ce compte ?") },
                    text = {
                        Text(
                            "Efface identifiants, conversations, messages et contacts locaux. Irréversible.",
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                confirmDelete = false
                                viewModel.disconnectAccount(account.id) {
                                    statusMessage = "Compte supprimé"
                                }
                            },
                        ) {
                            Text("Supprimer")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmDelete = false }) {
                            Text("Annuler")
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun RowAccount(label: String, onDelete: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label)
        OutlinedButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
            Text("Supprimer le compte")
        }
    }
}
