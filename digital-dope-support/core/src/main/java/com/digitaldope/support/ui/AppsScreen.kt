package com.digitaldope.support.ui

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import com.digitaldope.support.core.R
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.digitaldope.support.audit.StaffAuditLog
import com.digitaldope.support.diagnostics.CrashReporter
import com.digitaldope.support.catalog.AppCatalog
import com.digitaldope.support.catalog.CatalogApp
import com.digitaldope.support.catalog.CatalogValidation
import com.digitaldope.support.catalog.CatalogInstaller
import com.digitaldope.support.catalog.CatalogVersions
import com.digitaldope.support.update.AppUpdates
import com.digitaldope.support.drive.DriveService
import com.digitaldope.support.drive.openGoogleAccountSettings
import com.digitaldope.support.drive.rememberDriveAccess
import com.digitaldope.support.install.InstallDiagnosis
import com.digitaldope.support.install.InstallDiagnostics
import com.digitaldope.support.install.PlayProtect
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.ui.components.DdaCard
import com.digitaldope.support.ui.components.ErrorState
import com.digitaldope.support.ui.components.SkeletonBlock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun AppsScreen(
    modifier: Modifier,
    canManage: Boolean = false,
    pendingAddFileUri: Uri? = null,
    onPendingAddFileConsumed: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val catalogColors = if (colors.surface.luminance() < 0.5f) colors.copy(
        primary = Color(0xFFB79AFF),
        onPrimary = Color(0xFF26104F),
        error = Color(0xFFFFB4AB),
    ) else colors
    MaterialTheme(colorScheme = catalogColors) {
        AppsContent(modifier, canManage, pendingAddFileUri, onPendingAddFileConsumed)
    }
}

@Composable
private fun AppsContent(
    modifier: Modifier,
    canManage: Boolean,
    pendingAddFileUri: Uri?,
    onPendingAddFileConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf<List<CatalogApp>?>(null) }
    var loadError by remember { mutableStateOf(false) }
    var retry by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var editApp by remember { mutableStateOf<CatalogApp?>(null) }
    var deleting by remember { mutableStateOf<CatalogApp?>(null) }
    var deletingConfirm by remember { mutableStateOf<CatalogApp?>(null) }
    var creatingCategory by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    var managingCategories by remember { mutableStateOf(false) }
    var editCategoryKind by remember { mutableStateOf<String?>(null) }
    var editCategoryName by remember { mutableStateOf("") }
    var cleaningDrive by remember { mutableStateOf(false) }
    var selectedTopGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var playProtectReenable by remember { mutableStateOf(false) }
    var installDiagnosis by remember { mutableStateOf<InstallDiagnosis?>(null) }
    var googleAccountRetry by remember { mutableStateOf<(() -> Unit)?>(null) }
    var emptyTrashConfirm by remember { mutableStateOf(false) }
    var emptyTrashConfirm2 by remember { mutableStateOf(false) }
    var expiredTrashPrompt by remember { mutableStateOf<List<CatalogApp>?>(null) }
    var expiredTrashDismissed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val addGoogleAccountLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val retryAction = googleAccountRetry
        googleAccountRetry = null
        retryAction?.invoke()
    }
    fun launchGoogleAccountLogin() {
        addGoogleAccountLauncher.launch(Intent(Settings.ACTION_ADD_ACCOUNT).putExtra(Settings.EXTRA_ACCOUNT_TYPES, arrayOf("com.google")))
    }
    val driveCleanupAccess = rememberDriveAccess(
        onError = { message = it; busy = false; cleaningDrive = false },
        onCanceled = { busy = false; cleaningDrive = false },
        onNeedsAccount = { retry -> busy = false; cleaningDrive = false; googleAccountRetry = retry; message = tr("Geen Google-account gevonden op dit apparaat. Log in met een Google-account om door te gaan.") },
    )
    var installingId by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf(-1) }
    var installJob by remember { mutableStateOf<Job?>(null) }
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingAppId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var availableUpdates by remember { mutableStateOf<List<CatalogApp>>(emptyList()) }
    var updateQueue by remember { mutableStateOf<List<CatalogApp>>(emptyList()) }
    var nextUpdate by remember { mutableStateOf<CatalogApp?>(null) }
    var selected by remember { mutableStateOf<CatalogApp?>(null) }
    var installRefresh by remember { mutableStateOf(0) }
    var uninstallPackage by rememberSaveable { mutableStateOf<String?>(null) }

    val expandedKinds = remember { mutableStateMapOf<String, Boolean>() }

    val activeApps = remember(apps) { apps.orEmpty().filter { !it.deleted } }
    val deletedApps = remember(apps) { apps.orEmpty().filter { it.deleted } }
    LaunchedEffect(deletedApps, expiredTrashDismissed) {
        if (expiredTrashDismissed) return@LaunchedEffect
        val now = System.currentTimeMillis()
        val retentionMs = 30L * 24 * 60 * 60 * 1000
        val expired = deletedApps.filter { (now - (it.deletedAtMillis ?: now)) >= retentionMs }
        if (expired.isNotEmpty()) expiredTrashPrompt = expired
    }

    fun recomputeAvailableUpdates(source: List<CatalogApp> = activeApps) {
        availableUpdates = CatalogVersions.latest(source).filter { CatalogValidation.isAndroidApk(it.kind) && CatalogVersions.needsUpdate(
            CatalogInstaller.installedVersion(context, it.packageName), it.versionCode) }
            .sortedBy { it.packageName == context.packageName }
    }

    fun trackDownload(app: CatalogApp) {
        scope.launch { runCatching { AppCatalog.incrementDownloads(app.id) } }
    }

    val uninstaller = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        installRefresh++
        uninstallPackage?.let { packageName ->
            message = tr(if (CatalogInstaller.installedVersion(context, packageName) == null)
                "App gede-installeerd van dit toestel." else "De-installatie niet afgerond.")
        }
        uninstallPackage = null
        recomputeAvailableUpdates()
    }
    val installedVersions = remember(activeApps, deletedApps, installRefresh) {
        (activeApps + deletedApps).associate { app -> app.id to CatalogInstaller.installedVersion(context, app.packageName) }
    }
    val packageInstaller = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        installRefresh++
        val completed = updateQueue.firstOrNull()
        if (completed != null) {
            val installed = CatalogInstaller.installedVersion(context, completed.packageName)
            if (installed != null && installed >= (completed.versionCode ?: Long.MAX_VALUE)) {
                availableUpdates = availableUpdates.filter { it.id != completed.id }
                updateQueue = updateQueue.drop(1)
                nextUpdate = updateQueue.firstOrNull()
                message = if (nextUpdate == null) tr("Alle geselecteerde updates zijn geïnstalleerd.") else tr("Update geïnstalleerd. Volgende update wordt gestart.")
                installDiagnosis = null
                if (nextUpdate == null) playProtectReenable = true
            } else {
                updateQueue = emptyList()
                message = tr("Installatie niet afgerond. Je kunt de resterende updates opnieuw starten.")
                installDiagnosis = InstallDiagnostics.diagnose(context, errorMessage = message, packageName = completed.packageName)
            }
        } else {
            recomputeAvailableUpdates()
            val pid = pendingAppId
            val app = activeApps.firstOrNull { it.id == pid }
            val installed = app?.packageName?.takeIf { it.isNotBlank() }?.let { CatalogInstaller.installedVersion(context, it) }
            val expected = app?.versionCode
            if (app != null && installed != null && (expected == null || installed >= expected)) {
                message = tr("Installatie gelukt.")
                installDiagnosis = null
                playProtectReenable = true
            } else if (app != null) {
                message = tr("Installatie niet afgerond. Controleer de melding hieronder.")
                installDiagnosis = InstallDiagnostics.diagnose(context, errorMessage = message, packageName = app.packageName)
            }
        }
    }
    fun launchInstaller(file: File) {
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.updateprovider", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .putExtra(Intent.EXTRA_RETURN_RESULT, true)
        val resolved = context.packageManager.queryIntentActivities(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { it.activityInfo?.packageName }
        val preferred = listOf(
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.miui.packageinstaller",
            "com.samsung.android.packageinstaller",
        ).firstOrNull { it in resolved } ?: resolved.singleOrNull()
        if (preferred != null) intent.setPackage(preferred)
        packageInstaller.launch(intent)
    }
    val installPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val file = pendingPath?.let(::File)
        if (AppUpdates.canInstall(context) && file?.isFile == true) {
            try { launchInstaller(file); message = tr("Bevestig de installatie in Android."); installDiagnosis = null }
            catch (e: Exception) { message = tr("De Android-installatie kon niet worden geopend."); installDiagnosis = InstallDiagnostics.diagnose(context, error = e, errorMessage = message) }
        } else { updateQueue = emptyList(); message = tr("Installatietoestemming ontbreekt. Tik opnieuw op Installeren om toestemming te geven."); installDiagnosis = InstallDiagnostics.diagnose(context, errorMessage = message) }
    }

    fun installFile(file: File, appId: String) {
        pendingPath = file.absolutePath
        pendingAppId = appId
        try {
            if (AppUpdates.canInstall(context)) {
                launchInstaller(file)
                message = tr("Bevestig de installatie in Android.")
                installDiagnosis = null
            } else {
                installPermission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            }
        } catch (e: Exception) { updateQueue = emptyList(); message = tr("De Android-installatie kon niet worden geopend."); installDiagnosis = InstallDiagnostics.diagnose(context, error = e, errorMessage = message); CrashReporter.reportFlow(context, "catalog_install_launch", e) }
    }

    fun install(app: CatalogApp) {
        val cached = pendingPath?.let(::File)
        if (pendingAppId == app.id && pendingUrl == app.url && cached?.isFile == true) {
            installFile(cached, app.id)
            return
        }
        installingId = app.id; progress = -1; message = null; installDiagnosis = null
        installJob = scope.launch {
            try {
                val file = CatalogInstaller.download(context, app) { value -> withContext(Dispatchers.Main) { progress = value } }
                trackDownload(app)
                pendingUrl = app.url
                installFile(file, app.id)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { updateQueue = emptyList(); message = tr("APK ophalen mislukt of geen geldig APK-bestand. Probeer opnieuw of kies Openen in browser via het menu."); installDiagnosis = InstallDiagnostics.diagnose(context, error = e, errorMessage = message); CrashReporter.reportFlow(context, "catalog_download", e, app.packageName) }
            finally { installingId = null }
        }
    }
    LaunchedEffect(nextUpdate) {
        nextUpdate?.let { install(it) }
        nextUpdate = null
    }
    LaunchedEffect(canManage) {
        if (canManage) {
            try { AppCatalog.observeCategories().collect { _ -> } } catch (_: Exception) { }
        }
    }
    LaunchedEffect(retry) {
        apps = null
        loadError = false
        try {
            val flow = if (canManage) AppCatalog.observeAllForManager() else AppCatalog.observe()
            flow.collect { apps = it }
        }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { loadError = true }
    }

    var pendingEditorUri by remember { mutableStateOf<Uri?>(null) }
    LaunchedEffect(pendingAddFileUri, canManage) {
        val uri = pendingAddFileUri ?: return@LaunchedEffect
        if (!canManage) {
            onPendingAddFileConsumed()
            return@LaunchedEffect
        }
        editApp = null
        pendingEditorUri = uri
        editing = true
        onPendingAddFileConsumed()
    }

    if (editing && canManage) {
        CatalogEditor(
            modifier = modifier,
            app = editApp,
            initialFileUri = pendingEditorUri,
            onInitialFileConsumed = { pendingEditorUri = null },
            onClose = { editing = false; pendingEditorUri = null },
            onSaved = {
                editing = false
                pendingEditorUri = null
                message = tr("Opgeslagen in Apps.")
            },
        )
        return
    }

    fun open(app: CatalogApp, share: Boolean, countDownload: Boolean = false) {
        if (!CatalogValidation.validUrl(app.url)) {
            message = tr("Deze downloadlink is ongeldig.")
            return
        }
        try {
            if (countDownload) trackDownload(app)
            if (share) {
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "${app.title}\n${app.url}")
                }, tr("Link delen")))
            } else {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app.url)))
            }
        } catch (_: Exception) { message = tr("Geen app beschikbaar om deze link te openen of te delen.") }
    }

    val tvSender = rememberTvSender(onMessage = { message = it })
    val pickApkForTv = rememberSendArbitraryApkLauncher(tvSender)
    val openTvPair = rememberTvPairDialog(onMessage = { message = it })
    BackHandler(selectedTopGroup != null) { selectedTopGroup = null }

    LazyColumn(modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Apps", style = MaterialTheme.typography.headlineMedium)
                Text(tr("Installeer apps, beheer updates en stuur apps naar Android TV."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            DdaCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            enabled = !busy && installingId == null && updateQueue.isEmpty(),
                            onClick = {
                                busy = true; message = null
                                scope.launch {
                                    try {
                                        val latest = AppCatalog.refresh()
                                        apps = if (canManage) {
                                            val deleted = deletedApps
                                            CatalogVersions.all(latest + deleted.filter { d -> latest.none { it.id == d.id } })
                                        } else latest
                                        installRefresh++
                                        recomputeAvailableUpdates(latest)
                                        val unknown = latest.count { CatalogValidation.isAndroidApk(it.kind) && (it.packageName.isBlank() || it.versionCode == null) }
                                        message = (if (availableUpdates.isEmpty()) tr("Geen updates voor de gecontroleerde apps.") else "${availableUpdates.size} " + tr("updates beschikbaar.")) +
                                            if (unknown > 0) " $unknown " + tr("apps zonder versiegegevens konden niet worden gecontroleerd.") else ""
                                    } catch (e: CancellationException) { throw e }
                                    catch (_: Exception) { message = tr("Updates controleren mislukt. Controleer je verbinding.") }
                                    finally { busy = false }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text(tr(if (busy) "Controleren…" else "Updates controleren")) }
                        if (availableUpdates.isNotEmpty()) {
                            OutlinedButton(
                                enabled = !busy && installingId == null && updateQueue.isEmpty(),
                                onClick = {
                                    updateQueue = availableUpdates
                                    nextUpdate = updateQueue.first()
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text(tr("Alles bijwerken") + " (${availableUpdates.size})") }
                        }
                    }
                    Text(tr("Tik op een app voor details. Android vraagt daarna om bevestiging."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = openTvPair, enabled = installingId == null, modifier = Modifier.weight(1f)) {
                    Text(tr("TV koppelen"))
                }
                OutlinedButton(onClick = pickApkForTv, enabled = installingId == null, modifier = Modifier.weight(1f)) {
                    Text(tr("APK naar TV"))
                }
            }
        }
        if (canManage) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { editApp = null; editing = true }, enabled = installingId == null, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("App of profiel toevoegen"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { creatingCategory = true }, enabled = installingId == null, modifier = Modifier.weight(1f)) {
                        Text(tr("Categorie aanmaken"))
                    }
                    OutlinedButton(onClick = { managingCategories = true }, enabled = installingId == null, modifier = Modifier.weight(1f)) {
                        Text(tr("Categorieën beheren"))
                    }
                }
                OutlinedButton(onClick = { cleaningDrive = true }, enabled = installingId == null, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Drive ordenen"))
                }
            }
        }
        message?.let {
            item { Text(it, style = MaterialTheme.typography.bodyMedium) }
            if (googleAccountRetry != null || it.contains("Google-account", true) || it.contains("Google-toestemming", true)) {
                item { OutlinedButton(onClick = { launchGoogleAccountLogin() }, modifier = Modifier.fillMaxWidth()) { Text(tr("Google-account inloggen")) } }
            }
            if (it.contains("Installatie niet afgerond") || it.contains("mislukt") || it.contains("APK")) {
                item { OutlinedButton(onClick = { PlayProtect.open(context) }, modifier = Modifier.fillMaxWidth()) { Text(tr("Play Protect-instellingen openen")) } }
            }
        }
        installDiagnosis?.let { diag ->
            item { InstallDiagnosticsCard(diag) }
        }
        when {
            loadError -> item { ErrorState(tr("Apps laden mislukt. Controleer je verbinding."), onRetry = { retry++ }) }
            apps == null -> {
                item { Text(tr("Apps laden…"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(3) { SkeletonBlock() }
            }
            activeApps.isEmpty() && deletedApps.isEmpty() -> item {
                DdaCard {
                    Text(tr(if (canManage) "Nog geen apps. Voeg een APK of configuratieprofiel toe." else "Support heeft nog geen apps toegevoegd."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            else -> {
                fun isDdaStoreApp(a: CatalogApp): Boolean {
                    val p = a.packageName
                    return p == "com.digitaldope.support" || p == "com.digitaldope.support.staff" || p == "com.digitaldope.support.tv" || p.startsWith("com.digitaldope.support.")
                }
                fun logoFor(kind: String) = when {
                    CatalogValidation.isAndroidApk(kind) -> R.drawable.os_apk
                    kind == "exe" -> R.drawable.os_exe
                    kind == "deb" -> R.drawable.os_deb
                    kind == "iso" -> R.drawable.os_iso
                    kind == "mobileconfig" || kind == "ios" || kind == "macos" -> R.drawable.os_mobileconfig
                    kind == "wgt" -> R.drawable.os_wgt
                    else -> R.drawable.os_iso
                }
                val baseGroups = mutableListOf(
                    "Android" to listOf("apk", "apk_tv", "apk_xapk", "apk_adult", "apk_musthave", "apk_rooting"),
                    "iOS" to listOf("ios", "mobileconfig"),
                    "macOS" to listOf("macos"),
                    "Windows" to listOf("exe"),
                    "Linux" to listOf("deb"),
                    "ISO-bestanden" to listOf("iso"),
                    "Samsung TV (Tizen)" to listOf("wgt"),
                    "Overige" to listOf("other"),
                )
                val knownKinds = baseGroups.flatMap { it.second }.toMutableSet()
                val customKinds = activeApps.map { it.kind }.distinct().filter { it !in knownKinds }
                val androidCustom = customKinds.filter { k ->
                    val n = (CatalogValidation.categoryForKind(k)?.name ?: k).lowercase()
                    k.contains("android") || n.contains("android")
                }
                val otherCustom = customKinds.filter { it !in androidCustom }
                if (androidCustom.isNotEmpty()) {
                    val idx = baseGroups.indexOfFirst { it.first == "Android" }
                    if (idx >= 0) baseGroups[idx] = "Android" to (baseGroups[idx].second + androidCustom)
                }
                if (otherCustom.isNotEmpty()) {
                    val overIdx = baseGroups.indexOfFirst { it.first == "Overige" }
                    if (overIdx >= 0) baseGroups.add(overIdx, "Overige categorieën" to otherCustom) else baseGroups.add("Overige categorieën" to otherCustom)
                }
                val groups = baseGroups.toList()
                val visibleGroups = groups.filter { (_, kinds) -> activeApps.any { it.kind in kinds } }

                if (selectedTopGroup == null) {
                    item { Text(tr("Kies een platform"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                    items(visibleGroups, key = { "page-${it.first}" }) { (top, kinds) ->
                        val count = activeApps.count { it.kind in kinds }
                        DdaCard(onClick = { selectedTopGroup = top }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(painterResource(logoFor(kinds.first())), contentDescription = null, modifier = Modifier.size(28.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(tr(top), style = MaterialTheme.typography.titleMedium)
                                    Text(tr(if (top == "ISO-bestanden") "$count bestanden" else "$count apps/bestanden"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                } else {
                    val selectedGroup = groups.firstOrNull { it.first == selectedTopGroup }
                    item {
                        TextButton(onClick = { selectedTopGroup = null }) { Text(tr("← Terug naar platformen")) }
                    }
                    if (selectedGroup == null) {
                        item { Text(tr("Categorie niet gevonden.")) }
                    } else {
                        val (top, kinds) = selectedGroup
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(painterResource(logoFor(kinds.first())), contentDescription = null, modifier = Modifier.size(28.dp))
                                Text(tr(top), style = MaterialTheme.typography.headlineSmall)
                            }
                        }
                        kinds.forEach { kind ->
                            val group = activeApps.filter { it.kind == kind }.sortedWith(compareByDescending<CatalogApp> { isDdaStoreApp(it) }.thenBy { it.title.lowercase() })
                            if (group.isNotEmpty()) {
                                val subKey = "$top-$kind"
                                val expanded = expandedKinds[subKey] ?: (top != "Android")
                                item(key = "sub-$top-$kind") {
                                    DdaCard(onClick = { expandedKinds[subKey] = !expanded }) {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(CatalogValidation.platform(kind), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                            Text(tr("${group.size}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(if (expanded) "▾" else "▸", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                if (expanded) {
                                    if (kind == "iso") {
                                        item(key = "iso-header-$top") {
                                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(tr("App"), modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                                                Text(tr("Bootable"), style = MaterialTheme.typography.labelMedium)
                                                Text(tr("UEFI/MBR"), style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                    items(group, key = { it.id }) { app ->
                                        val installed = installedVersions[app.id]
                                        CatalogRow(
                                            app = app,
                                            installedVersion = installed,
                                            updateAvailable = CatalogValidation.isAndroidApk(app.kind) && CatalogVersions.needsUpdate(installed, app.versionCode),
                                            installing = installingId == app.id,
                                            progress = if (installingId == app.id) progress else -1,
                                            onOpen = { selected = app },
                                        )
                                    }
                                }
                            }
                        }
                        if (top == "ISO-bestanden") {
                            item(key = "iso-tools-header") {
                                Text(tr("Tools"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
                            }
                            val usbTools = listOf(
                                Triple("Rufus (Windows)", "https://rufus.ie/", "Bootable USB maken voor Windows/Linux ISO's"),
                                Triple("balenaEtcher (Windows/macOS/Linux)", "https://etcher.balena.io/", "ISO/image naar USB/SD schrijven"),
                                Triple("Ventoy (Windows/Linux)", "https://www.ventoy.net/", "Meerdere ISO's op één USB"),
                                Triple("Raspberry Pi Imager (Windows/macOS/Linux)", "https://www.raspberrypi.com/software/", "Images schrijven voor Pi en andere systemen"),
                            )
                            items(usbTools, key = { "iso-usb-${it.second}" }) { (name, url, desc) ->
                                DdaCard(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }) {
                                    Text(name, style = MaterialTheme.typography.titleSmall)
                                    Text(tr(desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
                if (canManage && deletedApps.isNotEmpty()) {
                    item(key = "deleted-header") {
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("Prullenbak"), style = MaterialTheme.typography.titleLarge)
                            TextButton(onClick = { emptyTrashConfirm = true }, enabled = !busy) { Text(tr("Prullenbak legen"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)) }
                        }
                    }
                    items(deletedApps, key = { "deleted-${it.id}" }) { app ->
                        DdaCard(onClick = { selected = app }) {
                            Text(app.title, style = MaterialTheme.typography.titleSmall)
                            val now = System.currentTimeMillis()
                            val retentionMs = 30L * 24 * 60 * 60 * 1000
                            val ageMs = (app.deletedAtMillis?.let { now - it } ?: 0L).coerceAtLeast(0L)
                            val daysLeft = ((retentionMs - ageMs) / (24 * 60 * 60 * 1000)).toInt()
                            val retentionText = when {
                                daysLeft <= 0 -> tr("Bewaartermijn verlopen - wordt opgeruimd")
                                daysLeft == 1 -> tr("Nog 1 dag in prullenbak - tik om te herstellen")
                                else -> tr("Nog $daysLeft dagen in prullenbak - tik om te herstellen")
                            }
                            Text(retentionText, style = MaterialTheme.typography.bodySmall, color = if (daysLeft <= 3) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    selected?.let { app ->
        val installed = installedVersions[app.id]
        CatalogDetailsDialog(
            app = app,
            canManage = canManage,
            enabled = !busy && installingId == null && updateQueue.isEmpty(),
            installedVersion = installed,
            updateAvailable = CatalogValidation.isAndroidApk(app.kind) && CatalogVersions.needsUpdate(installed, app.versionCode),
            installing = installingId == app.id,
            progress = if (installingId == app.id) progress else -1,
            onDismiss = { selected = null },
            onInstall = {
                if (CatalogValidation.isAndroidApk(app.kind)) install(app) else {
                    selected = null
                    open(app, share = false, countDownload = true)
                }
            },
            onCancel = { updateQueue = emptyList(); installJob?.cancel() },
            onShare = { selected = null; open(app, share = true, countDownload = false) },
            onBrowser = { selected = null; open(app, share = false, countDownload = true) },
            onSendToTv = if (CatalogValidation.isAndroidApk(app.kind)) ({ tvSender.sendCatalog(app) }) else null,
            onEdit = { selected = null; editApp = app; editing = true },
            onDelete = { selected = null; deleting = app },
            onRestore = if (app.deleted) ({
                busy = true
                scope.launch {
                    try { AppCatalog.restore(app.id); selected = null; message = tr("App hersteld in de appstore.") }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { message = tr("Herstellen mislukt. Probeer opnieuw.") }
                    finally { busy = false }
                }
            }) else null,
            onUninstall = {
                if (CatalogValidation.isAndroidApk(app.kind) && app.packageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")) &&
                    CatalogInstaller.installedVersion(context, app.packageName) != null) {
                    try {
                        uninstallPackage = app.packageName
                        uninstaller.launch(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null))
                            .putExtra(Intent.EXTRA_RETURN_RESULT, true))
                        selected = null
                    } catch (_: Exception) {
                        uninstallPackage = null
                        message = tr("De Android-de-installatie kon niet worden geopend.")
                    }
                }
            },
        )
    }

    deleting?.let { app ->
        AlertDialog(onDismissRequest = { if (!busy) deleting = null }, title = { Text(tr("Verwijderen uit appstore?")) },
            text = { Text(app.title + "\n\n" + tr("Je staat op het punt deze app uit de appstore te verwijderen. Controleer of dit klopt.")) },
            confirmButton = { Button(enabled = !busy, onClick = {
                deletingConfirm = app
                deleting = null
            }) { Text(tr("Doorgaan")) } },
            dismissButton = { TextButton(enabled = !busy, onClick = { deleting = null }) { Text(tr("Annuleren")) } })
    }
    if (managingCategories) {
        val customCats = CatalogValidation.categories.filter { c -> CatalogValidation.defaultCategories().none { it.kind == c.kind } }
        AlertDialog(onDismissRequest = { if (!busy) { managingCategories = false; editCategoryKind = null; editCategoryName = "" } },
            title = { Text(tr("Categorieën beheren")) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Text(tr("Bewerk categorieën die door gebruikers worden gezien.")) }
                    if (customCats.isEmpty()) item { Text(tr("Nog geen aangepaste categorieën."), style = MaterialTheme.typography.bodySmall) }
                    items(customCats, key = { it.kind }) { cat ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(cat.name, style = MaterialTheme.typography.titleSmall)
                            if (editCategoryKind == cat.kind) {
                                OutlinedTextField(editCategoryName, { editCategoryName = it.take(60) }, label = { Text(tr("Nieuwe naam")) }, singleLine = true)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(enabled = !busy && editCategoryName.trim().isNotBlank(), onClick = {
                                        busy = true
                                        scope.launch {
                                            try { AppCatalog.updateCategory(cat.kind, editCategoryName); message = tr("Categorie bijgewerkt."); editCategoryKind = null; editCategoryName = "" }
                                            catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                            catch (_: Exception) { message = tr("Categorie bijwerken mislukt.") }
                                            finally { busy = false }
                                        }
                                    }) { Text(tr("Opslaan")) }
                                    TextButton(onClick = { editCategoryKind = null; editCategoryName = "" }) { Text(tr("Annuleren")) }
                                }
                            } else {
                                OutlinedButton(onClick = { editCategoryKind = cat.kind; editCategoryName = cat.name }) { Text(tr("Bewerken")) }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { managingCategories = false; editCategoryKind = null; editCategoryName = "" }) { Text(tr("Sluiten")) } })
    }
    if (creatingCategory) {
        AlertDialog(onDismissRequest = { if (!busy) { creatingCategory = false; newCategoryName = "" } },
            title = { Text(tr("Categorie aanmaken")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Maak een nieuwe categorie voor de appstore. Deze wordt beschikbaar voor iedereen."))
                    OutlinedTextField(newCategoryName, { newCategoryName = it.take(60) }, label = { Text(tr("Categorienaam")) }, singleLine = true)
                }
            },
            confirmButton = {
                Button(enabled = !busy && newCategoryName.trim().isNotBlank(), onClick = {
                    busy = true
                    scope.launch {
                        try {
                            AppCatalog.saveCategory(newCategoryName)
                            message = tr("Categorie aangemaakt.")
                            creatingCategory = false
                            newCategoryName = ""
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (_: Exception) { message = tr("Categorie aanmaken mislukt.") }
                        finally { busy = false }
                    }
                }) { Text(tr("Opslaan")) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { creatingCategory = false; newCategoryName = "" }) { Text(tr("Annuleren")) } }
        )
    }
    if (cleaningDrive) {
        AlertDialog(onDismissRequest = { if (!busy) cleaningDrive = false },
            title = { Text(tr("Drive ordenen")) },
            text = { Text(tr("Dit verplaatst appstore-bestanden op Google Drive naar de mappenstructuur per platform: Android, iOS, macOS, Windows, Linux, ISO, Samsung TV (Tizen), Overige. Bestaande downloadlinks blijven werken (bestands-ID wijzigt niet).")) },
            confirmButton = {
                Button(enabled = !busy, onClick = {
                    busy = true
                    driveCleanupAccess.withToken { token ->
                        try {
                            val moved = withContext(kotlinx.coroutines.Dispatchers.IO) {
                                DriveService.cleanupCatalogFolders(context, token, activeApps)
                            }
                            message = tr("Drive geordend. Verplaatste bestanden: %d").replace("%d", moved.toString())
                            StaffAuditLog.log("drive_cleanup", "drive", details = "moved=$moved")
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (_: Exception) { message = tr("Drive ordenen mislukt. Controleer je Drive-toegang.") }
                        finally { busy = false; cleaningDrive = false }
                    }
                }) { Text(tr("Ordenen")) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { cleaningDrive = false }) { Text(tr("Annuleren")) } }
        )
    }
    val expiredPrompt = expiredTrashPrompt
    if (expiredPrompt != null) {
        AlertDialog(onDismissRequest = { if (!busy) { expiredTrashPrompt = null; expiredTrashDismissed = true } },
            title = { Text(tr("Prullenbak: bewaartermijn verlopen")) },
            text = { Text(tr("${expiredPrompt.size} item(s) in de prullenbak zijn ouder dan 30 dagen. Je kunt ze nu definitief opruimen.")) },
            confirmButton = {
                Button(enabled = !busy, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error), onClick = {
                    busy = true
                    scope.launch {
                        try {
                            AppCatalog.purgeDeleted(expiredPrompt.map { it.id })
                            message = tr("Verlopen prullenbak-items opgeruimd.")
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (_: Exception) { message = tr("Opruimen mislukt.") }
                        finally { busy = false; expiredTrashPrompt = null; expiredTrashDismissed = true }
                    }
                }) { Text(tr("Opruimen")) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { expiredTrashPrompt = null; expiredTrashDismissed = true }) { Text(tr("Later")) } })
    }
    if (emptyTrashConfirm) {
        AlertDialog(onDismissRequest = { if (!busy) emptyTrashConfirm = false },
            title = { Text(tr("Prullenbak legen?")) },
            text = { Text(tr("Alle apps in de prullenbak worden definitief verwijderd uit de appstore. Geïnstalleerde apps op apparaten blijven bestaan. Dit kan niet ongedaan worden gemaakt.")) },
            confirmButton = { Button(enabled = !busy, onClick = { emptyTrashConfirm = false; emptyTrashConfirm2 = true }) { Text(tr("Doorgaan")) } },
            dismissButton = { TextButton(enabled = !busy, onClick = { emptyTrashConfirm = false }) { Text(tr("Annuleren")) } })
    }
    if (emptyTrashConfirm2) {
        AlertDialog(onDismissRequest = { if (!busy) emptyTrashConfirm2 = false },
            title = { Text(tr("Definitief verwijderen?")) },
            text = { Text(tr("Laatste bevestiging: alle prullenbak-items worden permanent verwijderd.")) },
            confirmButton = {
                Button(enabled = !busy, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error), onClick = {
                    busy = true
                    scope.launch {
                        try {
                            AppCatalog.purgeDeleted(deletedApps.map { it.id })
                            message = tr("Prullenbak geleegd.")
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (_: Exception) { message = tr("Prullenbak legen mislukt.") }
                        finally { busy = false; emptyTrashConfirm2 = false }
                    }
                }) { Text(tr("Prullenbak legen")) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { emptyTrashConfirm2 = false }) { Text(tr("Annuleren")) } })
    }
    if (playProtectReenable) {
        AlertDialog(onDismissRequest = { playProtectReenable = false },
            title = { Text(tr("Installatie gelukt")) },
            text = { Text(tr("De app-installatie is gelukt. Als je Play Protect tijdelijk hebt uitgeschakeld, kun je het nu weer inschakelen.")) },
            confirmButton = { Button(onClick = { PlayProtect.open(context); playProtectReenable = false }) { Text(tr("Play Protect-instellingen openen")) } },
            dismissButton = { TextButton(onClick = { playProtectReenable = false }) { Text(tr("Later")) } })
    }
    deletingConfirm?.let { app ->
        AlertDialog(onDismissRequest = { if (!busy) deletingConfirm = null }, title = { Text(tr("Weet je zeker dat je wilt verwijderen?")) },
            text = { Text(app.title + "\n\n" + tr("Tweede bevestiging: de app verdwijnt uit de appstore voor alle gebruikers, maar kan door een medewerker worden hersteld. Geïnstalleerde apps en het downloadbestand blijven bestaan.")) },
            confirmButton = { Button(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try { AppCatalog.remove(app.id); deletingConfirm = null; message = tr("Verwijderd uit de appstore. Je kunt de app herstellen.") }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { deletingConfirm = null; message = tr("Verwijderen mislukt. Probeer opnieuw.") }
                    finally { busy = false }
                }
            }) { Text(tr("Verwijderen")) } },
            dismissButton = { TextButton(enabled = !busy, onClick = { deletingConfirm = null }) { Text(tr("Annuleren")) } })
    }
}

@Composable
private fun CatalogEditor(
    modifier: Modifier,
    app: CatalogApp?,
    initialFileUri: Uri? = null,
    onInitialFileConsumed: () -> Unit = {},
    onClose: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by rememberSaveable { mutableStateOf(app?.title.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(app?.description.orEmpty()) }
    var kind by rememberSaveable { mutableStateOf(app?.kind ?: "apk") }
    var url by rememberSaveable { mutableStateOf(app?.url.orEmpty()) }
    var iconBase64 by rememberSaveable { mutableStateOf(app?.iconBase64.orEmpty()) }
    var packageName by rememberSaveable { mutableStateOf(app?.packageName.orEmpty()) }
    var sizeBytes by rememberSaveable { mutableStateOf(app?.sizeBytes) }
    var versionCode by rememberSaveable { mutableStateOf(app?.versionCode) }
    var fileUri by rememberSaveable { mutableStateOf<String?>(null) }
    var fileName by rememberSaveable { mutableStateOf("") }
    var fileSize by rememberSaveable { mutableStateOf(0L) }
    var uploadedId by rememberSaveable { mutableStateOf<String?>(null) }
    var bootable by rememberSaveable { mutableStateOf(app?.bootable) }
    var bootMode by rememberSaveable { mutableStateOf(app?.bootMode.orEmpty()) }
    var sha256 by rememberSaveable { mutableStateOf(app?.sha256.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showDrivePicker by remember { mutableStateOf(false) }
    var driveFiles by remember { mutableStateOf<List<DriveService.DriveListedFile>?>(null) }
    var drivePickerBusy by remember { mutableStateOf(false) }
    var googleAccountRetry by remember { mutableStateOf<(() -> Unit)?>(null) }
    val addGoogleAccountLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val retryAction = googleAccountRetry
        googleAccountRetry = null
        retryAction?.invoke()
    }
    fun launchGoogleAccountLogin() {
        addGoogleAccountLauncher.launch(Intent(Settings.ACTION_ADD_ACCOUNT).putExtra(Settings.EXTRA_ACCOUNT_TYPES, arrayOf("com.google")))
    }
    BackHandler { if (!busy) onClose() }
    val drive = rememberDriveAccess(
        onError = { error = it; busy = false; drivePickerBusy = false; showDrivePicker = false },
        onCanceled = { error = tr("Toestemming voor Google Drive is niet gegeven."); busy = false },
        onNeedsAccount = { retry -> busy = false; drivePickerBusy = false; googleAccountRetry = retry; error = tr("Geen Google-account gevonden op dit apparaat. Log in met een Google-account om door te gaan.") },
    )
    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try { iconBase64 = CatalogInstaller.pickedIcon(context, uri) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = tr("Icoon lezen mislukt. Kies een andere afbeelding.") }
            finally { busy = false }
        }
    }
    fun startUpload(selectedUri: Uri, selectedName: String, selectedSize: Long, selectedKind: String) {
        busy = true
        error = null
        drive.withToken { token ->
            try {
                val id = uploadedId ?: withContext(Dispatchers.IO) {
                    DriveService.uploadCatalog(context, token, selectedUri, selectedName,
                        CatalogValidation.mimeType(selectedKind), selectedSize, selectedKind, packageName.trim().ifBlank { null }, title.trim().ifBlank { null })
                }.also { uploadedId = it }
                withContext(Dispatchers.IO) { DriveService.createAnyoneLink(token, id) }
                url = "https://drive.google.com/uc?export=download&id=$id"
                fileUri = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = tr("Upload mislukt. Controleer je verbinding en probeer opnieuw.")
            } finally {
                busy = false
            }
        }
    }

    suspend fun fetchStoreDescription(pkg: String): String? = withContext(Dispatchers.IO) {
        if (pkg.isBlank()) return@withContext null

        fun isUsefulDescription(value: String, sourceUrl: String): Boolean {
            val text = value.trim().replace(Regex("\\s+"), " ")
            if (text.length < 30) return false
            val lower = text.lowercase()
            val generic = listOf(
                "you searched for",
                "search results for",
                "no results found",
                "page not found",
                "404",
                "apkmirror free and safe",
                "free and safe android apk downloads",
                "download apk",
                "find the best apps",
                "browse and download",
            )
            if (generic.any { lower.contains(it) }) return false
            // Reject snippets that are basically just the package/query echoed back.
            if (lower == pkg.lowercase() || lower.contains(pkg.lowercase()) && text.length < 80 && lower.contains("search")) return false
            // APKMirror search pages are not app descriptions.
            if (sourceUrl.contains("apkmirror.com/?s=") || sourceUrl.contains("apkmirror.com/?post_type=")) return false
            return true
        }

        val endpoints = listOf(
            "https://f-droid.org/api/v1/packages/$pkg",
        )
        for (endpoint in endpoints) {
            try {
                val connection = (java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("Accept", "application/json")
                }
                val code = connection.responseCode
                val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                connection.disconnect()
                if (code !in 200..299 || body.isBlank()) continue
                val json = org.json.JSONObject(body)
                val desc = sequenceOf(
                    json.optString("description"),
                    json.optString("summary"),
                    json.optJSONArray("localized")?.optJSONObject(0)?.optString("description"),
                    json.optJSONArray("localized")?.optJSONObject(0)?.optString("summary"),
                    json.optJSONObject("packages")?.optString("description"),
                ).map { android.text.Html.fromHtml(it.orEmpty(), android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim().replace(Regex("\\s+"), " ") }
                    .firstOrNull { it.isNotBlank() && isUsefulDescription(it, endpoint) }
                if (!desc.isNullOrBlank()) return@withContext desc.take(2000)
            } catch (_: Exception) {
            }
        }
        // Best-effort: try fetching public HTML pages for Appteka/Play Store/APKMirror text snippets (unofficial, may fail).
        val encodedPkg = java.net.URLEncoder.encode(pkg, "UTF-8")
        val htmlEndpoints = listOf(
            "https://f-droid.org/en/packages/$pkg/",
            "https://appteka.store/app/${pkg.replace('.', '_')}",
            "https://www.apkmirror.com/?s=$encodedPkg&post_type=app_release&searchtype=apk",
            "https://play.google.com/store/apps/details?id=$pkg&hl=nl",
            "https://play.google.com/store/apps/details?id=$pkg&hl=en",
        )
        for (endpoint in htmlEndpoints) {
            try {
                val connection = (java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android) DDA/1.0")
                    setRequestProperty("Accept-Language", "nl,en;q=0.8")
                }
                val code = connection.responseCode
                val body = (if (code in 200..299) connection.inputStream else null)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                connection.disconnect()
                if (code !in 200..299 || body.isBlank()) continue
                val meta = Regex("""<meta[^>]+name=["']description["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(body)?.groupValues?.getOrNull(1)
                    ?: Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+name=["']description["']""", RegexOption.IGNORE_CASE)
                        .find(body)?.groupValues?.getOrNull(1)
                val cleaned = android.text.Html.fromHtml((meta ?: "").replace("\\n", " "), android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim().replace(Regex("\\s+"), " ")
                if (cleaned.isNotBlank() && isUsefulDescription(cleaned, endpoint)) return@withContext cleaned.take(2000)
            } catch (_: Exception) {
            }
        }
        null
    }

    fun processUri(uri: Uri) {
        scope.launch {
            busy = true
            error = null
            try {
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                val info = withContext(Dispatchers.IO) {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                        check(cursor.moveToFirst())
                        cursor.getString(0) to if (cursor.isNull(1)) -1L else cursor.getLong(1)
                    } ?: error("Geen bestandsgegevens")
                }
                val selectedKind = CatalogValidation.kindForFile(info.first)
                if (selectedKind == null) {
                    error = tr("Kies een APK, EXE, DEB, Apple-profiel of WGT.")
                    busy = false
                } else if (info.second !in 1..(100L * 1024 * 1024 * 1024)) {
                    error = tr("Kies een bestand van maximaal 100 GB met een bekende grootte.")
                    busy = false
                } else {
                    val apkDetails = if (CatalogValidation.isAndroidApk(selectedKind)) CatalogInstaller.inspectPicked(context, uri) else null
                    val mobileConfigDetails = if (selectedKind == "mobileconfig") runCatching { CatalogInstaller.inspectMobileConfig(context, uri) }.getOrNull() else null
                    val computedSha256 = runCatching { CatalogInstaller.sha256(context, uri) }.getOrDefault("")
                    fileUri = uri.toString(); fileName = info.first; fileSize = info.second
                    kind = selectedKind; uploadedId = null; url = ""
                    iconBase64 = apkDetails?.iconBase64.orEmpty(); packageName = apkDetails?.packageName.orEmpty()
                    sizeBytes = info.second
                    versionCode = apkDetails?.versionCode
                    sha256 = computedSha256
                    val defaultTitle = info.first.substringBeforeLast('.').take(120)
                    val mcTitle = mobileConfigDetails?.title?.trim().orEmpty()
                    val mcDescription = mobileConfigDetails?.description?.trim().orEmpty()
                    if (mcTitle.isNotBlank() && (title.isBlank() || title == defaultTitle)) {
                        title = mcTitle
                    } else if (title.isBlank()) {
                        title = defaultTitle
                    }
                    if (mcDescription.isNotBlank() && description.isBlank()) {
                        description = mcDescription
                    }
                    busy = false
                    if (!CatalogValidation.isAndroidApk(selectedKind)) {
                        startUpload(uri, fileName, fileSize, kind)
                    }
                }
            } catch (e: CancellationException) {
                busy = false
                throw e
            } catch (_: Exception) {
                error = tr("Bestand lezen mislukt. Kies het opnieuw.")
                busy = false
            }
        }
    }

    LaunchedEffect(initialFileUri) {
        val uri = initialFileUri ?: return@LaunchedEffect
        onInitialFileConsumed()
        processUri(uri)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) processUri(uri)
    }

    LazyColumn(modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(tr(if (app == null) "App of profiel toevoegen" else "App of profiel bewerken"), style = MaterialTheme.typography.headlineSmall) }
        item { OutlinedTextField(title, { title = it.take(120) }, label = { Text(tr("Naam")) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(description, { description = it.take(2000) }, label = { Text(tr("Beschrijving en installatie-instructies")) }, enabled = !busy, minLines = 2, modifier = Modifier.fillMaxWidth()) }
        item {
            OutlinedButton(enabled = !busy, onClick = { iconPicker.launch("image/*") }) { Text(tr("App-icoon kiezen")) }
            if (iconBase64.isNotBlank()) Text(tr("App-icoon ingesteld"), style = MaterialTheme.typography.bodySmall)
        }
        item { Text(tr("Voeg een bestaande HTTPS-downloadlink toe of upload een bestand via Google Drive.")) }
        item { OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(tr("Bestand kiezen")) } }
        item {
            OutlinedButton(enabled = !busy, onClick = {
                showDrivePicker = true
                drivePickerBusy = true
                driveFiles = null
                drive.withToken { token ->
                    try {
                        driveFiles = withContext(Dispatchers.IO) { DriveService.listCatalogFiles(context, token, kind) }
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = tr("Drive-bestanden laden mislukt. Controleer je Drive-toegang."); showDrivePicker = false }
                    finally { drivePickerBusy = false }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(tr("Bestand kiezen van Drive (fix/herlink)")) }
        }
        if (fileUri != null) {
            item { Text("$fileName ($fileSize bytes)") }
            if (CatalogValidation.isAndroidApk(kind) && url.isBlank()) {
                item { Text(tr("Kies of dit een Android-app, Android TV-app, Android Adult-app (18+) of Android Rooting-app is, en start daarna de upload.")) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(enabled = !busy, onClick = { kind = "apk"; uploadedId = null }, modifier = Modifier.weight(1f)) { Text(tr(if (kind == "apk") "✓ Android (APK)" else "Android (APK)")) }
                        OutlinedButton(enabled = !busy, onClick = { kind = "apk_tv"; uploadedId = null }, modifier = Modifier.weight(1f)) { Text(tr(if (kind == "apk_tv") "✓ Android TV (APK)" else "Android TV (APK)")) }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(enabled = !busy, onClick = { kind = "apk_adult"; uploadedId = null }, modifier = Modifier.weight(1f)) { Text(tr(if (kind == "apk_adult") "✓ Android Adult (APK)" else "Android Adult (APK)")) }
                        OutlinedButton(enabled = !busy, onClick = { kind = "apk_rooting"; uploadedId = null }, modifier = Modifier.weight(1f)) { Text(tr(if (kind == "apk_rooting") "✓ Android Rooting (APK)" else "Android Rooting (APK)")) }
                    }
                }
                item {
                    Button(
                        enabled = !busy && uploadedId == null,
                        onClick = {
                            val uri = Uri.parse(fileUri!!)
                            startUpload(uri, fileName, fileSize, kind)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(tr("Uploaden naar Google Drive")) }
                }
            } else if (url.isBlank()) {
                item { Text(tr("Bestand geselecteerd. Upload wordt gestart…")) }
            }
        }
        item {
            OutlinedTextField(url, { url = it.take(2048); packageName = ""; sizeBytes = null; versionCode = null; sha256 = "" }, label = { Text(tr("HTTPS-downloadlink")) },
                enabled = !busy && fileUri == null, modifier = Modifier.fillMaxWidth())
        }
        if (sha256.isNotBlank()) item {
            Text(tr("SHA-256: ${sha256.take(16)}…${sha256.takeLast(8)}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (CatalogValidation.isAndroidApk(kind) && packageName.isNotBlank()) item {
            OutlinedButton(enabled = !busy, onClick = {
                busy = true; error = null
                scope.launch {
                    try {
                        val fetched = fetchStoreDescription(packageName)
                        if (!fetched.isNullOrBlank()) {
                            description = fetched
                            if (title.isBlank()) title = packageName.substringAfterLast('.').replaceFirstChar { c -> c.titlecase() }.take(120)
                        } else {
                            error = tr("Geen beschrijving gevonden op F-Droid, Play Store, Appteka of APKMirror.")
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = tr("Beschrijving ophalen mislukt. Controleer je verbinding.") }
                    finally { busy = false }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(tr("Beschrijving ophalen (F-Droid / Play Store / Appteka / APKMirror)")) }
        }
        if (fileUri == null && CatalogValidation.isAndroidApk(kind) && CatalogValidation.validUrl(url.trim())) item {
            OutlinedButton(enabled = !busy, onClick = {
                busy = true; error = null
                scope.launch {
                    try {
                        val file = CatalogInstaller.download(context, CatalogApp("preview", title, description, kind, url.trim())) { }
                        val details = withContext(Dispatchers.IO) { CatalogInstaller.inspect(context, file) }
                        iconBase64 = details.iconBase64; packageName = details.packageName
                        sizeBytes = file.length(); versionCode = details.versionCode
                        if (description.isBlank()) {
                            fetchStoreDescription(details.packageName)?.let { description = it }
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = tr("APK-gegevens ophalen mislukt. Gebruik een directe APK-link.") }
                    finally { busy = false }
                }
            }) { Text(tr("Icoon, grootte en versie uit APK ophalen")) }
        }
        if (kind == "iso") {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !busy, onClick = { bootable = true }, modifier = Modifier.weight(1f)) { Text(tr(if (bootable == true) "✓ Bootable ISO" else "Bootable ISO")) }
                    OutlinedButton(enabled = !busy, onClick = { bootable = false }, modifier = Modifier.weight(1f)) { Text(tr(if (bootable == false) "✓ Geen bootable ISO" else "Geen bootable ISO")) }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("uefi" to "UEFI", "mbr" to "MBR", "both" to "UEFI+MBR").forEach { (v, label) ->
                        OutlinedButton(enabled = !busy, onClick = { bootMode = v }, modifier = Modifier.weight(1f)) { Text(tr(if (bootMode == v) "✓ $label" else label)) }
                    }
                }
            }
        }
        if (fileUri == null) item {
            OutlinedButton(enabled = !busy, onClick = {
                kind = CatalogValidation.kinds[(CatalogValidation.kinds.indexOf(kind) + 1) % CatalogValidation.kinds.size]
            }, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Bestandstype") + ": " + CatalogValidation.typeLabel(kind))
            }
        }
        if (url.isNotBlank() && !CatalogValidation.validUrl(url.trim())) item { Text(tr("Gebruik een geldige HTTPS-downloadlink."), color = MaterialTheme.colorScheme.error) }
        if (busy) item { Text(tr("Bezig… Houd dit scherm open.")); LinearProgressIndicator(Modifier.fillMaxWidth()) }
        error?.let {
            item { ErrorState(it, onRetry = null) }
            if (googleAccountRetry != null || it.contains("Google-account", true) || it.contains("Google-toestemming", true)) {
                item { OutlinedButton(onClick = { launchGoogleAccountLogin() }, modifier = Modifier.fillMaxWidth()) { Text(tr("Google-account inloggen")) } }
            }
        }
        item { Button(enabled = !busy && fileUri == null && CatalogValidation.valid(title.trim(), description.trim(), kind, url.trim()), modifier = Modifier.fillMaxWidth(), onClick = {
            busy = true; error = null
            scope.launch {
                try { AppCatalog.save(app?.id, title, description, kind, url, iconBase64, packageName, sizeBytes, versionCode, app?.downloads ?: 0L, bootable, bootMode, sha256); onSaved() }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { error = tr("Opslaan mislukt. Je downloadlink blijft staan; probeer opnieuw.") }
                finally { busy = false }
            }
        }) { Text(tr("Publiceren in Apps")) } }
        if (fileUri != null && CatalogValidation.isAndroidApk(kind) && url.isBlank()) item {
            Text(tr("Publiceren kan nadat de upload is voltooid en de downloadlink is aangemaakt."), style = MaterialTheme.typography.bodySmall)
        }
        item { TextButton(enabled = !busy, onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(tr("Annuleren")) } }
    }

    if (showDrivePicker) {
        AlertDialog(onDismissRequest = { if (!drivePickerBusy) showDrivePicker = false },
            title = { Text(tr("Kies bestand van Drive")) },
            text = {
                if (drivePickerBusy) {
                    Column { Text(tr("Drive-bestanden laden…")); LinearProgressIndicator(Modifier.fillMaxWidth()) }
                } else {
                    val files = driveFiles.orEmpty()
                    if (files.isEmpty()) {
                        Text(tr("Geen bestanden gevonden in de Drive-map voor dit type."))
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(files, key = { it.id }) { f ->
                                OutlinedButton(onClick = {
                                    url = "https://drive.google.com/uc?export=download&id=${f.id}"
                                    uploadedId = f.id
                                    fileUri = null
                                    if (title.isBlank()) title = f.name.substringBeforeLast('.').take(120)
                                    sizeBytes = f.sizeBytes
                                    showDrivePicker = false
                                }, modifier = Modifier.fillMaxWidth(), enabled = !drivePickerBusy) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Text(f.name, style = MaterialTheme.typography.bodyMedium)
                                        Text((f.sizeBytes?.let { "${it / 1024} KB" } ?: "") + if (!f.modifiedTime.isNullOrBlank()) " · ${f.modifiedTime.take(10)}" else "", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showDrivePicker = false }, enabled = !drivePickerBusy) { Text(tr("Sluiten")) } }
        )
    }
}
