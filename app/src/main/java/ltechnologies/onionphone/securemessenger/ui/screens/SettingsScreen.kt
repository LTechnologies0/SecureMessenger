package ltechnologies.onionphone.securemessenger.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import ltechnologies.onionphone.securemessenger.BuildConfig
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ltechnologies.onionphone.securemessenger.core.model.Account
import ltechnologies.onionphone.securemessenger.core.model.AccountProfile
import ltechnologies.onionphone.securemessenger.core.model.BackupExportResult
import ltechnologies.onionphone.securemessenger.core.model.FeatureFlags
import ltechnologies.onionphone.securemessenger.core.model.ProtocolId
import ltechnologies.onionphone.securemessenger.core.security.AppLockManager
import ltechnologies.onionphone.securemessenger.core.security.AppLockState
import ltechnologies.onionphone.securemessenger.ui.MainViewModel
import ltechnologies.onionphone.securemessenger.ui.components.CapabilityChipRow
import ltechnologies.onionphone.securemessenger.ui.components.ProtocolAvatar
import ltechnologies.onionphone.securemessenger.ui.components.capabilityLabels
import ltechnologies.onionphone.securemessenger.ui.components.connectionStateLabel
import ltechnologies.onionphone.securemessenger.ui.components.protocolDisplayName
import ltechnologies.onionphone.securemessenger.ui.components.protocolShortPrefix

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: MainViewModel? = null,
    onOpenProxy: () -> Unit = {},
    onClose: (() -> Unit)? = null,
    onDisconnectAccount: ((String) -> Unit)? = null,
    appLockManager: AppLockManager = hiltViewModel<SettingsLockViewModel>().appLockManager,
) {
    val lockState by appLockManager.state.collectAsState()
    val accounts = viewModel?.accounts?.collectAsState()?.value.orEmpty()
    val proxyStatus = viewModel?.proxyStatus?.collectAsState()?.value
    var profileAccount by remember { mutableStateOf<Account?>(null) }
    var backupStatus by remember { mutableStateOf<String?>(null) }
    var pendingDeleteAccount by remember { mutableStateOf<Account?>(null) }
    var pendingBackupAccount by remember { mutableStateOf<Account?>(null) }
    var backupPassphrase by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }
    val createBackupDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val account = pendingBackupAccount
        val pass = backupPassphrase
        pendingBackupAccount = null
        backupPassphrase = ""
        if (uri != null && account != null && viewModel != null) {
            viewModel.exportEncryptedBackup(
                accountId = account.id,
                protocol = account.protocol,
                destination = uri,
                passphrase = pass,
            ) { result ->
                backupStatus = when (result) {
                    is BackupExportResult.Success ->
                        "Export chiffré : ${result.conversationCount} conv. / " +
                            "${result.messageCount} msg"
                    is BackupExportResult.Failure -> result.reason
                }
            }
        }
    }

    LaunchedEffect(backupStatus) {
        val msg = backupStatus ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Paramètres") },
                navigationIcon = {
                    onClose?.let { close ->
                        IconButton(onClick = close) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Fermer")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            SettingsSectionHeader("Sécurité")
            ListItem(
                leadingContent = { Icon(Icons.Default.Lock, contentDescription = null) },
                headlineContent = { Text("Verrouillage application") },
                supportingContent = {
                    Text(
                        when (lockState) {
                            AppLockState.UNLOCKED -> "Actif — code / biométrie système"
                            AppLockState.LOCKED -> "En attente d'authentification"
                            AppLockState.DEVICE_INSECURE -> "Configurez un PIN dans Android"
                        },
                    )
                },
            )
            ListItem(
                leadingContent = { Icon(Icons.Default.Security, contentDescription = null) },
                headlineContent = { Text("Chiffrement au repos") },
                supportingContent = {
                    Text("SQLCipher + Keystore — déverrouillage système requis")
                },
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            SettingsSectionHeader("Proxy / Tor")
            ListItem(
                leadingContent = { Icon(Icons.Default.VpnKey, contentDescription = null) },
                headlineContent = { Text("Routage réseau") },
                supportingContent = {
                    Text(
                        if (proxyStatus?.config?.torRequired == true) {
                            "Tor via OnionVPN PAC (tous protocoles)"
                        } else {
                            "Clearnet (Tor désactivé)"
                        },
                    )
                },
                trailingContent = {
                    FilledTonalButton(onClick = onOpenProxy) { Text("Configurer") }
                },
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            SettingsSectionHeader("Compte")
            if (accounts.isEmpty()) {
                ListItem(
                    headlineContent = { Text("Aucun compte connecté") },
                    supportingContent = { Text("Ajoutez un compte depuis le rail") },
                )
            } else {
                accounts.forEach { account ->
                    val caps = viewModel?.capabilitiesFor(account.protocol, account.id)
                    ListItem(
                        leadingContent = { ProtocolAvatar(protocol = account.protocol) },
                        headlineContent = { Text(account.displayName) },
                        supportingContent = {
                            Text(
                                "${protocolDisplayName(account.protocol)} · " +
                                    connectionStateLabel(account.connectionState),
                            )
                        },
                        trailingContent = {
                            if (caps?.profileEdit == true) {
                                IconButton(onClick = { profileAccount = account }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Profil")
                                }
                            }
                        },
                    )
                }
            }

            if (viewModel != null) {
                ListItem(
                    leadingContent = { Icon(Icons.Default.Refresh, contentDescription = null) },
                    headlineContent = { Text("Reconnecter les sessions") },
                    supportingContent = { Text("Restaure les comptes persistés via Tor") },
                    trailingContent = {
                        OutlinedButton(onClick = { viewModel.restoreSessions() }) {
                            Text("Relancer")
                        }
                    },
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            SettingsSectionHeader("Capacités")
            if (accounts.isNotEmpty() && viewModel != null) {
                accounts.forEach { account ->
                    val caps = viewModel.capabilitiesFor(account.protocol, account.id)
                    val features = capabilityLabels(caps, viewModel.canRegister(account.protocol))
                    ListItem(
                        leadingContent = { ProtocolAvatar(protocol = account.protocol, size = 36.dp) },
                        headlineContent = {
                            Text("${protocolDisplayName(account.protocol)} · ${account.displayName}")
                        },
                        supportingContent = {
                            CapabilityChipRow(
                                labels = features,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        },
                    )
                }
            } else {
                FeatureFlags.enabled.forEach { protocol ->
                    ProtocolCapabilityRow(protocol = protocol, viewModel = viewModel)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            SettingsSectionHeader("Sauvegarde")
            if (accounts.isEmpty() || viewModel == null) {
                ListItem(
                    headlineContent = { Text("Export local") },
                    supportingContent = { Text("Connectez un compte pour exporter") },
                )
            } else {
                accounts.forEach { account ->
                    val caps = viewModel.capabilitiesFor(account.protocol, account.id)
                    if (caps.backupExport) {
                        ListItem(
                            leadingContent = {
                                Icon(Icons.Default.Download, contentDescription = null)
                            },
                            headlineContent = {
                                Text("Exporter · ${protocolShortPrefix(account.protocol)}")
                            },
                            supportingContent = {
                                Text("${account.displayName} — SAF + passphrase AES-GCM")
                            },
                            trailingContent = {
                                TextButton(
                                    onClick = { pendingBackupAccount = account },
                                ) { Text("Exporter") }
                            },
                        )
                    }
                }
            }

            if (onDisconnectAccount != null && accounts.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                SettingsSectionHeader("Suppression de compte")
                accounts.forEach { account ->
                    ListItem(
                        leadingContent = {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        headlineContent = {
                            Text(
                                "Supprimer ${account.displayName}",
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        supportingContent = {
                            Text(
                                "${protocolDisplayName(account.protocol)} — efface conversations, messages et identifiants",
                            )
                        },
                        trailingContent = {
                            TextButton(onClick = { pendingDeleteAccount = account }) {
                                Text("Supprimer", color = MaterialTheme.colorScheme.error)
                            }
                        },
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            ListItem(
                headlineContent = { Text("SecureMessenger") },
                supportingContent = { Text("${BuildConfig.VERSION_NAME} · Tor-only multi-protocol") },
            )
        }
    }

    profileAccount?.let { account ->
        if (viewModel != null) {
            ProfileEditDialog(
                account = account,
                viewModel = viewModel,
                onDismiss = { profileAccount = null },
            )
        }
    }

    pendingBackupAccount?.let { account ->
        AlertDialog(
            onDismissRequest = {
                pendingBackupAccount = null
                backupPassphrase = ""
            },
            title = { Text("Exporter ${account.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choisissez une passphrase (8 caractères min.). Le fichier est chiffré AES-GCM.")
                    OutlinedTextField(
                        value = backupPassphrase,
                        onValueChange = { backupPassphrase = it },
                        label = { Text("Passphrase") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (backupPassphrase.length >= 8) {
                            createBackupDoc.launch(
                                "securemessenger-${account.protocol.name.lowercase()}-${account.id}.smb",
                            )
                        } else {
                            backupStatus = "Passphrase trop courte (8 caractères min.)"
                        }
                    },
                ) {
                    Text("Choisir le fichier")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingBackupAccount = null
                        backupPassphrase = ""
                    },
                ) {
                    Text("Annuler")
                }
            },
        )
    }

    pendingDeleteAccount?.let { account ->
        AlertDialog(
            onDismissRequest = { pendingDeleteAccount = null },
            title = { Text("Supprimer ce compte ?") },
            text = {
                Text(
                    "« ${account.displayName} » (${protocolDisplayName(account.protocol)}) sera retiré définitivement : " +
                        "identifiants, conversations, messages et contacts locaux. Cette action est irréversible.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDisconnectAccount?.invoke(account.id)
                        pendingDeleteAccount = null
                    },
                ) {
                    Text("Supprimer", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteAccount = null }) {
                    Text("Annuler")
                }
            },
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun ProfileEditDialog(
    account: Account,
    viewModel: MainViewModel,
    onDismiss: () -> Unit,
) {
    var displayName by remember { mutableStateOf(account.displayName) }
    var bio by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null || account.protocol != ProtocolId.TELEGRAM) return@rememberLauncherForActivityResult
        scope.launch {
            val copied = withContext(Dispatchers.IO) {
                val dest = File(context.cacheDir, "profile_${account.id}_${System.currentTimeMillis()}.jpg")
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output ->
                            var copiedBytes = 0L
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                copiedBytes += n
                                if (copiedBytes > 20L * 1024L * 1024L) {
                                    error("Profile photo too large")
                                }
                                output.write(buffer, 0, n)
                            }
                        }
                    } ?: return@runCatching null
                    dest.absolutePath
                }.getOrNull()
            }
            if (copied == null) {
                status = "Impossible de lire la photo"
                return@launch
            }
            viewModel.setTelegramProfilePhoto(account.id, copied) { result ->
                result.fold(
                    onSuccess = { status = "Photo de profil mise à jour" },
                    onFailure = { status = it.message ?: "Échec photo de profil" },
                )
            }
        }
    }

    LaunchedEffect(account.id) {
        viewModel.loadAccountProfile(account.id, account.protocol) { profile: AccountProfile? ->
            if (profile != null) {
                displayName = profile.displayName
                bio = profile.bio.orEmpty()
            }
            loaded = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Profil · ${protocolShortPrefix(account.protocol)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!loaded) {
                    Text("Chargement…", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Nom affiché") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Bio") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                )
                if (account.protocol == ProtocolId.TELEGRAM) {
                    TextButton(onClick = { photoPicker.launch("image/*") }) {
                        Text("Changer la photo de profil")
                    }
                }
                status?.let {
                    Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    viewModel.updateAccountProfile(
                        accountId = account.id,
                        protocol = account.protocol,
                        displayName = displayName.trim(),
                        bio = bio.trim().ifBlank { null },
                    ) { result ->
                        result.fold(
                            onSuccess = { onDismiss() },
                            onFailure = { status = it.message ?: "Mise à jour échouée" },
                        )
                    }
                },
                enabled = displayName.isNotBlank(),
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
    )
}

@Composable
private fun ProtocolCapabilityRow(
    protocol: ProtocolId,
    viewModel: MainViewModel?,
) {
    val caps = viewModel?.capabilitiesFor(protocol)
    val canRegister = viewModel?.canRegister(protocol) == true
    val features = capabilityLabels(caps, canRegister)
    ListItem(
        leadingContent = { ProtocolAvatar(protocol = protocol, size = 36.dp) },
        headlineContent = { Text(protocolDisplayName(protocol)) },
        supportingContent = {
            CapabilityChipRow(
                labels = features,
                modifier = Modifier.padding(top = 4.dp),
            )
        },
    )
}
