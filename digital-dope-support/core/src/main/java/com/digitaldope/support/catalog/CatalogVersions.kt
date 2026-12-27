package com.digitaldope.support.catalog

import java.util.Locale

object CatalogVersions {
    private val suffix = Regex("\\s+v?(\\d+(?:\\.\\d+){1,3})(?:\\s.*)?$", RegexOption.IGNORE_CASE)
    private fun name(app: CatalogApp) = app.title.replace(suffix, "").trim().lowercase(Locale.ROOT)
    private fun version(app: CatalogApp) = suffix.find(app.title)?.groupValues?.get(1)?.split('.')?.map { it.toLongOrNull() ?: 0 }.orEmpty()

    fun all(apps: List<CatalogApp>): List<CatalogApp> = apps.sortedWith(Comparator { a, b ->
        val platform = CatalogValidation.kinds.indexOf(a.kind).compareTo(CatalogValidation.kinds.indexOf(b.kind))
        val title = name(a).compareTo(name(b))
        if (platform != 0) platform else if (title != 0) title else {
            val av = version(a); val bv = version(b)
            (0..3).firstNotNullOfOrNull { index ->
                bv.getOrElse(index) { 0 }.compareTo(av.getOrElse(index) { 0 }).takeIf { it != 0 }
            } ?: b.updatedAtMillis.compareTo(a.updatedAtMillis)
        }
    })

    fun latest(apps: List<CatalogApp>): List<CatalogApp> {
        val known = apps.filter { it.packageName.isNotBlank() }.groupBy(::name)
            .mapValues { (_, entries) -> entries.map { it.packageName }.distinct().singleOrNull() }
        return apps.groupBy { app -> app.kind + ":" + app.packageName.ifBlank { known[name(app)] ?: name(app) } }
            .values.map { entries -> entries.maxWithOrNull(Comparator { a, b ->
                val code = if (a.versionCode != null && b.versionCode != null) a.versionCode.compareTo(b.versionCode) else 0
                if (code != 0) code else {
                    val av = version(a); val bv = version(b)
                    val semver = (0..3).map { (av.getOrElse(it) { 0 }).compareTo(bv.getOrElse(it) { 0 }) }.firstOrNull { it != 0 } ?: 0
                    if (semver != 0) semver else a.updatedAtMillis.compareTo(b.updatedAtMillis)
                }
            })!! }.sortedBy { it.title.lowercase(Locale.ROOT) }
    }

    fun needsUpdate(installed: Long?, available: Long?): Boolean = installed != null && available != null && available > installed
}
