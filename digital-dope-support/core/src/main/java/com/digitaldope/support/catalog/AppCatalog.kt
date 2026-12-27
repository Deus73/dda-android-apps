package com.digitaldope.support.catalog

import com.digitaldope.support.audit.StaffAuditLog
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.net.URI
import java.util.Locale

data class CatalogApp(
    val id: String,
    val title: String,
    val description: String,
    val kind: String,
    val url: String,
    val iconBase64: String = "",
    val packageName: String = "",
    val sizeBytes: Long? = null,
    val versionCode: Long? = null,
    val updatedAtMillis: Long = 0,
    val downloads: Long = 0,
    val deleted: Boolean = false,
    val bootable: Boolean? = null,
    val bootMode: String = "", // uefi, mbr, both, unknown
    val sha256: String = "",
    val deletedAtMillis: Long? = null,
)

data class CatalogCategory(
    val id: String,
    val name: String,
    val kind: String,
    val driveFolder: String,
    val order: Int = 0,
)

object CatalogValidation {
    val defaultKinds = listOf("apk", "apk_tv", "apk_xapk", "apk_adult", "apk_musthave", "apk_rooting", "ios", "mobileconfig", "macos", "exe", "deb", "iso", "wgt", "other")
    @Volatile var kinds: List<String> = defaultKinds
    @Volatile var categories: List<CatalogCategory> = defaultCategories()

    fun defaultCategories(): List<CatalogCategory> = listOf(
        CatalogCategory("apk", "Android", "apk", "Android/Android App", 10),
        CatalogCategory("apk_tv", "Android TV", "apk_tv", "Android/Android TV", 20),
        CatalogCategory("apk_xapk", "Android XAPK", "apk_xapk", "Android/Android XAPK", 25),
        CatalogCategory("apk_adult", "Android Adult", "apk_adult", "Android/Android Adult", 30),
        CatalogCategory("apk_musthave", "Android Must Haves", "apk_musthave", "Android/Android Must Haves", 40),
        CatalogCategory("apk_rooting", "Android Rooting", "apk_rooting", "Android/Android Rooting", 50),
        CatalogCategory("ios", "iOS", "ios", "iOS", 60),
        CatalogCategory("mobileconfig", "iOS Profiel", "mobileconfig", "iOS/Profielen", 65),
        CatalogCategory("macos", "macOS", "macos", "macOS", 70),
        CatalogCategory("exe", "Windows", "exe", "Windows", 80),
        CatalogCategory("deb", "Linux", "deb", "Linux", 90),
        CatalogCategory("iso", "ISO-bestanden", "iso", "ISO", 100),
        CatalogCategory("wgt", "Samsung TV (Tizen)", "wgt", "Samsung TV (Tizen)", 110),
        CatalogCategory("other", "Overige", "other", "Overige", 120),
    )

    fun updateCategories(custom: List<CatalogCategory>) {
        val merged = LinkedHashMap<String, CatalogCategory>()
        defaultCategories().forEach { merged[it.kind] = it }
        custom.forEach { if (it.kind.isNotBlank()) merged[it.kind] = it }
        val list = merged.values.sortedBy { it.order }
        categories = list
        kinds = list.map { it.kind }
    }

    fun categoryForKind(kind: String): CatalogCategory? = categories.firstOrNull { it.kind == kind }

    fun isAndroidApk(kind: String): Boolean =
        (kind == "apk" || kind == "apk_tv" || kind == "apk_adult" || kind == "apk_rooting" || kind == "apk_musthave" || kind.startsWith("apk_")) && kind != "apk_xapk"

    fun platform(kind: String): String = categoryForKind(kind)?.name ?: when (kind) {
        "apk" -> "Android"
        "apk_tv" -> "Android TV"
        "apk_xapk" -> "Android XAPK"
        "apk_adult" -> "Android Adult"
        "apk_rooting" -> "Android Rooting"
        "apk_musthave" -> "Android Must Haves"
        "ios" -> "iOS"
        "macos" -> "macOS"
        "exe" -> "Windows"
        "deb" -> "Linux"
        "iso" -> "ISO-bestanden"
        "mobileconfig" -> "iOS Profiel"
        "wgt" -> "Samsung TV (Tizen)"
        "other" -> "Overige"
        else -> "Overig"
    }

    fun typeLabel(kind: String): String = when (kind) {
        "apk" -> "Android · .apk"
        "apk_tv" -> "Android TV · .apk"
        "apk_xapk" -> "Android XAPK · .xapk/.zip/.bin (met OBB)"
        "apk_adult" -> "Android Adult · .apk"
        "apk_rooting" -> "Android Rooting · .apk"
        "apk_musthave" -> "Android Must Haves · .apk"
        "ios" -> "iOS · app/ipa/link"
        "macos" -> "macOS · .dmg/.pkg/.app"
        "exe" -> "Windows · .exe/.msi"
        "deb" -> "Linux · .deb/.AppImage/.rpm"
        "iso" -> "ISO-bestand · .iso"
        "mobileconfig" -> "iOS Profiel · .mobileconfig"
        "other" -> "Overige"
        else -> platform(kind)
    }

    fun mimeType(kind: String): String = when {
        kind == "apk_xapk" -> "application/octet-stream"
        isAndroidApk(kind) -> "application/vnd.android.package-archive"
        kind == "mobileconfig" -> "application/x-apple-aspen-config"
        kind == "deb" -> "application/vnd.debian.binary-package"
        kind == "iso" -> "application/x-iso9660-image"
        else -> "application/octet-stream"
    }

    fun kindForFile(name: String): String? = when (name.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "apk" -> "apk"
        "xapk" -> "apk_xapk"
        "mobileconfig" -> "mobileconfig"
        "exe", "msi" -> "exe"
        "deb", "appimage", "rpm" -> "deb"
        "dmg", "pkg" -> "macos"
        "ipa" -> "ios"
        "iso", "img" -> "iso"
        "wgt" -> "wgt"
        else -> null
    }

    fun validUrl(value: String): Boolean = runCatching {
        val uri = URI(value)
        value.length <= 2048 && uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null
    }.getOrDefault(false)

    fun valid(title: String, description: String, kind: String, url: String): Boolean =
        title.isNotBlank() && title.length <= 120 && description.length <= 2000 &&
            (kind in kinds || kind.isNotBlank()) && validUrl(url)

    fun driveFolderForKind(kind: String): String = categoryForKind(kind)?.driveFolder ?: platform(kind)
    fun isIso(kind: String): Boolean = kind == "iso"

    private val trustedPackages = setOf(
        "com.digitaldope.support",
        "com.digitaldope.support.staff",
        "com.digitaldope.support.tv",
    )
    private val trustedHosts = setOf(
        "github.com",
        "deus73.github.io",
        "raw.githubusercontent.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )

    fun trustStatus(app: CatalogApp): String {
        val pkg = app.packageName.trim()
        val host = runCatching { URI(app.url).host?.lowercase(Locale.ROOT) }.getOrNull().orEmpty()
        val trustedHost = host in trustedHosts || host.endsWith(".githubusercontent.com") || host.endsWith(".github.io")
        val trustedPkg = pkg in trustedPackages
        return when {
            trustedPkg && trustedHost -> "trusted_dda"
            trustedPkg || trustedHost -> "trusted_source"
            else -> "external"
        }
    }

    fun topGroup(kind: String): String = when {
        isAndroidApk(kind) -> "Android"
        kind == "ios" || kind == "mobileconfig" -> "iOS"
        kind == "macos" -> "macOS"
        kind == "exe" -> "Windows"
        kind == "deb" -> "Linux"
        kind == "iso" -> "ISO-bestanden"
        kind == "wgt" -> "Samsung TV (Tizen)"
        else -> "Overige"
    }
}

object AppCatalog {
    private val collection get() = FirebaseFirestore.getInstance().collection("appCatalog")
    private val categoriesCollection get() = FirebaseFirestore.getInstance().collection("appCatalogCategories")

    private fun docToApp(doc: com.google.firebase.firestore.DocumentSnapshot): CatalogApp =
        CatalogApp(doc.id, doc.getString("title").orEmpty(), doc.getString("description").orEmpty(),
            doc.getString("kind").orEmpty(), doc.getString("url").orEmpty(),
            doc.getString("iconBase64").orEmpty(), doc.getString("packageName").orEmpty(), doc.getLong("sizeBytes"),
            doc.getLong("versionCode"), doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0,
            doc.getLong("downloads") ?: 0L, doc.getBoolean("deleted") == true,
            doc.getBoolean("bootable"), doc.getString("bootMode").orEmpty(),
            doc.getString("sha256").orEmpty(),
            doc.getTimestamp("deletedAt")?.toDate()?.time)

    private fun docToCategory(doc: com.google.firebase.firestore.DocumentSnapshot): CatalogCategory =
        CatalogCategory(
            id = doc.id,
            name = doc.getString("name").orEmpty().ifBlank { doc.getString("title").orEmpty() },
            kind = doc.getString("kind").orEmpty().ifBlank { doc.id },
            driveFolder = doc.getString("driveFolder").orEmpty().ifBlank { doc.getString("name").orEmpty().ifBlank { doc.id } },
            order = (doc.getLong("order") ?: 100L).toInt(),
        )

    fun observeCategories() = callbackFlow {
        val listener = categoriesCollection.addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(CatalogValidation.defaultCategories())
            } else {
                val custom = snapshot?.documents.orEmpty().map(::docToCategory).filter { it.kind.isNotBlank() }
                CatalogValidation.updateCategories(custom)
                trySend(CatalogValidation.categories)
            }
        }
        awaitClose { listener.remove() }
    }

    suspend fun saveCategory(name: String) {
        val trimmed = name.trim()
        require(trimmed.isNotBlank() && trimmed.length <= 60)
        val uid = requireNotNull(FirebaseAuth.getInstance().currentUser?.uid)
        val slug = trimmed.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "cat_${System.currentTimeMillis()}" }
        val kind = if (slug.startsWith("apk_") || slug == "apk") slug else "cat_$slug"
        val doc = categoriesCollection.document(kind)
        doc.set(mapOf(
            "name" to trimmed,
            "kind" to kind,
            "driveFolder" to trimmed,
            "order" to (100 + CatalogValidation.categories.size * 10),
            "updatedBy" to uid,
            "updatedAt" to FieldValue.serverTimestamp(),
        ), SetOptions.merge()).await()
        CatalogValidation.updateCategories(CatalogValidation.categories.filter { it.kind != kind } + CatalogCategory(kind, trimmed, kind, trimmed, 100 + CatalogValidation.categories.size * 10))
        StaffAuditLog.log("category_create", "appCatalogCategories", kind, "name=${trimmed}")
    }

    suspend fun updateCategory(kind: String, name: String) {
        val trimmed = name.trim()
        require(kind.isNotBlank() && trimmed.isNotBlank() && trimmed.length <= 60)
        val uid = requireNotNull(FirebaseAuth.getInstance().currentUser?.uid)
        val existing = CatalogValidation.categoryForKind(kind)
        categoriesCollection.document(kind).set(mapOf(
            "name" to trimmed,
            "kind" to kind,
            "driveFolder" to (existing?.driveFolder?.takeIf { it.isNotBlank() } ?: trimmed),
            "order" to (existing?.order ?: 100),
            "updatedBy" to uid,
            "updatedAt" to FieldValue.serverTimestamp(),
        ), SetOptions.merge()).await()
        CatalogValidation.updateCategories(CatalogValidation.categories.filter { it.kind != kind } + CatalogCategory(kind, trimmed, kind, existing?.driveFolder ?: trimmed, existing?.order ?: 100))
        StaffAuditLog.log("category_update", "appCatalogCategories", kind, "name=${trimmed}")
    }

    fun observe() = callbackFlow {
        val listener = collection.addSnapshotListener { snapshot, error ->
            if (error != null) {
                // Niet sluiten: stuur lege lijst zodat UI een herstelbare status toont i.p.v. vastlopen.
                trySend(emptyList())
            } else {
                trySend(CatalogVersions.all(snapshot?.documents.orEmpty().map(::docToApp).filter { !it.deleted }))
            }
        }
        awaitClose { listener.remove() }
    }

    fun observeAllForManager() = callbackFlow {
        val listener = collection.addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(emptyList())
            } else {
                trySend(CatalogVersions.all(snapshot?.documents.orEmpty().map(::docToApp)))
            }
        }
        awaitClose { listener.remove() }
    }

    suspend fun refresh(): List<CatalogApp> = CatalogVersions.all(
        collection.get(com.google.firebase.firestore.Source.SERVER).await().documents.map(::docToApp).filter { !it.deleted }
    )

    suspend fun save(id: String?, title: String, description: String, kind: String, url: String, iconBase64: String = "", packageName: String = "", sizeBytes: Long? = null, versionCode: Long? = null, downloads: Long = 0, bootable: Boolean? = null, bootMode: String = "", sha256: String = "") {
        require(CatalogValidation.valid(title.trim(), description.trim(), kind, url.trim()))
        require(iconBase64.length <= 60000 && packageName.length <= 255)
        require(downloads >= 0)
        val uid = requireNotNull(FirebaseAuth.getInstance().currentUser?.uid)
        val doc = if (id == null) collection.document() else collection.document(id)
        val data = hashMapOf<String, Any?>(
            "title" to title.trim(), "description" to description.trim(), "kind" to kind,
            "url" to url.trim(), "iconBase64" to iconBase64, "packageName" to packageName,
            "sizeBytes" to sizeBytes, "versionCode" to versionCode,
            "downloads" to downloads, "deleted" to false,
            "bootable" to bootable, "bootMode" to bootMode.trim().take(20),
            "sha256" to sha256.trim().lowercase(Locale.ROOT).take(64),
            "updatedBy" to uid, "updatedAt" to FieldValue.serverTimestamp(),
        )
        data["deletedAt"] = FieldValue.delete()
        data["deletedBy"] = FieldValue.delete()
        doc.set(data, SetOptions.merge()).await()
        StaffAuditLog.log(if (id == null) "app_publish" else "app_update", "appCatalog", doc.id, "title=${title.trim().take(120)}; kind=$kind")
    }

    suspend fun remove(id: String) {
        val uid = requireNotNull(FirebaseAuth.getInstance().currentUser?.uid)
        collection.document(id).set(mapOf(
            "deleted" to true,
            "deletedBy" to uid,
            "deletedAt" to FieldValue.serverTimestamp(),
            "updatedBy" to uid,
            "updatedAt" to FieldValue.serverTimestamp(),
        ), SetOptions.merge()).await()
        StaffAuditLog.log("app_trash", "appCatalog", id)
    }

    suspend fun restore(id: String) {
        val uid = requireNotNull(FirebaseAuth.getInstance().currentUser?.uid)
        collection.document(id).set(mapOf(
            "deleted" to false,
            "deletedAt" to FieldValue.delete(),
            "deletedBy" to FieldValue.delete(),
            "updatedBy" to uid,
            "updatedAt" to FieldValue.serverTimestamp(),
        ), SetOptions.merge()).await()
        StaffAuditLog.log("app_restore", "appCatalog", id)
    }

    /** Permanently delete trashed catalog entries. Irreversible. */
    suspend fun purgeDeleted(ids: List<String>) {
        if (ids.isEmpty()) return
        for (id in ids) {
            collection.document(id).delete().await()
            StaffAuditLog.log("app_purge", "appCatalog", id)
        }
    }

    suspend fun incrementDownloads(id: String) {
        collection.document(id).update("downloads", FieldValue.increment(1)).await()
    }
}
