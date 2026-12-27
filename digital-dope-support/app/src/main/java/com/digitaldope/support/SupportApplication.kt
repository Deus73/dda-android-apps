package com.digitaldope.support

import android.app.Application
import com.digitaldope.support.diagnostics.CrashReporter
import com.digitaldope.support.i18n.AppLanguage

class SupportApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLanguage.load(this)
        CrashReporter.install(this, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, packageName)
    }
}
