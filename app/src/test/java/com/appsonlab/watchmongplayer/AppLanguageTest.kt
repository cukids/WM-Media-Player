package com.appsonlab.watchmongplayer

import android.app.Activity
import android.app.Application
import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import com.appsonlab.watchmongplayer.i18n.AppLanguage
import com.appsonlab.watchmongplayer.i18n.appText
import com.appsonlab.watchmongplayer.i18n.localizedStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32, 33], qualifiers = "ko")
class AppLanguageTest {
    @Test fun languageChoiceChangesResourcesAndSurvivesFreshStartup() {
        val app = RuntimeEnvironment.getApplication() as Application
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        for ((tag, general) in listOf("en" to "General", "ko" to "일반")) {
            AppLanguage.select(activity, tag)
            assertEquals(general, appText(R.string.ui_general))
            if (Build.VERSION.SDK_INT >= 33) {
                assertEquals(tag, app.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags())
            }
            AppLanguage.initialize(app)
            val freshContext = AppLanguage.attach(app)
            assertEquals(tag, freshContext.resources.configuration.locales[0].language)
            assertEquals(general, freshContext.getString(R.string.ui_general))
            assertEquals(if (tag == "en") "Library" else "라이브러리", appText(R.string.ui_library))
            assertEquals(if (tag == "en") "Back 10 seconds" else "10초 뒤로", appText(R.string.ui_back_seconds, 10))
            assertEquals(if (tag == "en") "Missing SMB path" else "SMB 경로 없음", localizedStatus("SMB 경로 없음"))
        }
    }

    @Test @Config(sdk = [33]) fun systemLanguageOverridesPreviousChoice() {
        val app = RuntimeEnvironment.getApplication() as Application
        val manager = app.getSystemService(LocaleManager::class.java)
        manager.applicationLocales = LocaleList.forLanguageTags("en")
        AppLanguage.refresh(app)
        assertEquals("General", appText(R.string.ui_general))
        manager.applicationLocales = LocaleList.forLanguageTags("ko")
        AppLanguage.refresh(app)
        assertEquals("일반", appText(R.string.ui_general))
    }
}
