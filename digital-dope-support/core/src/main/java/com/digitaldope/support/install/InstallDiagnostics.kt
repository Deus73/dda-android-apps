package com.digitaldope.support.install

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.update.AppUpdates
import java.io.File

data class InstallDiagnosis(
    val title: String,
    val explanation: String,
    val steps: List<String>,
    val canOpenUnknownSources: Boolean = false,
    val canOpenPlayProtect: Boolean = false,
)

object InstallDiagnostics {
    fun diagnose(
        context: Context,
        error: Throwable? = null,
        errorMessage: String? = null,
        apkFile: File? = null,
        packageName: String? = null,
    ): InstallDiagnosis {
        val msg = listOfNotNull(errorMessage, error?.message, error?.cause?.message).joinToString(" ")
        val lower = msg.lowercase()
        val canInstall = AppUpdates.canInstall(context)
        val hasInstaller = hasPackageInstaller(context)

        return when {
            lower.contains("secure frp") || lower.contains("frp") && lower.contains("install") -> InstallDiagnosis(
                title = tr("Installatie geblokkeerd door FRP/beveiliging"),
                explanation = tr("Android blokkeert de installatie omdat het apparaat in een beveiligde FRP-/vergrendelde staat zit."),
                steps = listOf(
                    tr("Controleer of het juiste Google-account op het apparaat is ingelogd."),
                    tr("Voltooi eventuele apparaatbeveiliging/FRP-stappen in Android-instellingen."),
                    tr("Start het apparaat opnieuw op en probeer de installatie daarna opnieuw."),
                    tr("Als dit een beheerd/testapparaat is: controleer MDM/bedrijfspolitiek."),
                ),
                canOpenPlayProtect = false,
            )
            lower.contains("update_incompatible") || lower.contains("signature") && lower.contains("not match") || lower.contains("handtekening") -> InstallDiagnosis(
                title = tr("Handtekening/versie komt niet overeen"),
                explanation = tr("De geïnstalleerde app is met een andere handtekening gebouwd dan de update."),
                steps = listOf(
                    tr("Verwijder de oude app eerst en installeer daarna de nieuwe versie."),
                    tr("Maak eerst een back-up als de app lokale data bevat."),
                    tr("Controleer of je de juiste DDA-appvariant installeert."),
                ),
            )
            lower.contains("no space") || lower.contains("enough space") || lower.contains("insufficient storage") -> InstallDiagnosis(
                title = tr("Onvoldoende opslagruimte"),
                explanation = tr("Er is niet genoeg vrije opslagruimte om de app te installeren."),
                steps = listOf(
                    tr("Maak opslagruimte vrij en probeer opnieuw."),
                    tr("Verwijder tijdelijke downloads/bestanden in de app-cache."),
                ),
            )
            lower.contains("sha-256") || lower.contains("sha256") || lower.contains("checksum") || lower.contains("controlesom") -> InstallDiagnosis(
                title = tr("Bestandcontrole mislukt (SHA-256)"),
                explanation = tr("De SHA-256-controlesom van het gedownloade bestand komt niet overeen. Het bestand kan beschadigd of gewijzigd zijn."),
                steps = listOf(
                    tr("Download de app opnieuw via een stabiele verbinding."),
                    tr("Controleer of de downloadlink nog klopt."),
                    tr("Als het probleem blijft: meld dit aan DDA-support, het bestand kan vervangen of beschadigd zijn."),
                ),
            )
            lower.contains("parse") || lower.contains("corrupt") || lower.contains("geen geldig apk") || lower.contains("base package") -> InstallDiagnosis(
                title = tr("APK-bestand ongeldig of beschadigd"),
                explanation = tr("Het gedownloade bestand kon niet als geldige APK worden gelezen."),
                steps = listOf(
                    tr("Download de app opnieuw."),
                    tr("Controleer de internetverbinding tijdens downloaden."),
                    tr("Als het probleem blijft: gebruik ‘Openen in browser’ vanuit de downloadpagina."),
                ),
            )
            !canInstall -> InstallDiagnosis(
                title = tr("Installatie uit onbekende bronnen niet toegestaan"),
                explanation = tr("Android staat installaties vanuit deze app nog niet toe."),
                steps = listOf(
                    tr("Tik op ‘Onbekende apps toestaan’ en sta installatie toe voor deze app."),
                    tr("Ga daarna terug en probeer de installatie opnieuw."),
                ),
                canOpenUnknownSources = true,
                canOpenPlayProtect = true,
            )
            !hasInstaller -> InstallDiagnosis(
                title = tr("Geen package installer gevonden"),
                explanation = tr("Android heeft geen app gevonden om de APK te installeren."),
                steps = listOf(
                    tr("Controleer of de systeem-app ‘Package installer’ is ingeschakeld."),
                    tr("Op sommige beheerde apparaten is installatie geblokkeerd door beleid."),
                ),
                canOpenPlayProtect = true,
            )
            lower.contains("not afgerond") || lower.contains("geannuleerd") || lower.contains("cancel") || lower.contains("aborted") || msg.isBlank() -> InstallDiagnosis(
                title = tr("Installatie niet afgerond"),
                explanation = tr("De installatie is niet voltooid. Dit kan gebeuren door annuleren, Play Protect, of een Android-beveiligingsblokkade."),
                steps = listOf(
                    tr("Probeer de installatie opnieuw en bevestig de Android-installatieprompt."),
                    tr("Controleer of Play Protect de installatie blokkeert."),
                    tr("Controleer of ‘Onbekende apps toestaan’ aan staat voor deze app."),
                    tr("Controleer of er genoeg opslagruimte is."),
                ),
                canOpenUnknownSources = !canInstall,
                canOpenPlayProtect = true,
            )
            else -> InstallDiagnosis(
                title = tr("Installatie mislukt"),
                explanation = tr("Android kon de installatie niet voltooien."),
                steps = listOf(
                    tr("Probeer de installatie opnieuw."),
                    tr("Controleer Play Protect en onbekende-bronnen toestemming."),
                    tr("Controleer opslagruimte en internetverbinding."),
                ),
                canOpenUnknownSources = !canInstall,
                canOpenPlayProtect = true,
            )
        }
    }

    private fun hasPackageInstaller(context: Context): Boolean {
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW)
            .setType("application/vnd.android.package-archive")
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(intent, 0)
        }
        return resolved.isNotEmpty()
    }
}
