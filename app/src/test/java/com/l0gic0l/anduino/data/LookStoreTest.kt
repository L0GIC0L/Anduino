package com.l0gic0l.anduino.data

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LookStoreTest {
    private val file = ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("test", Context.MODE_PRIVATE)
    private val store = LookStore(file)

    @Test
    fun startsWithTheDefaults() = assertEquals(UiPrefs(), store.load())

    @Test
    fun remembersEverySetting() {
        val chosen = UiPrefs(
            theme = ThemeMode.DARK, dynamicColor = false, pureBlack = true, accent = AccentColor.CUSTOM, customHue = 75f, palette = PaletteStyle.MONO,
            contrast = Contrast.HIGH, corners = Corners.SHARP, motion = MotionStyle.SMOOTH, motionSpeed = MotionSpeed.FAST, reduceMotion = true,
        )
        store.save(chosen)
        assertEquals(chosen, store.load())
    }

    @Test
    fun replacesWhatItDoesNotKnow() {
        store.save(UiPrefs(corners = Corners.SHARP))
        file.edit { putString("look_palette", "NEON") }
        assertEquals(UiPrefs(corners = Corners.SHARP), store.load())
    }

    @Test
    fun keepsWhatAnOlderVersionSaved() {
        file.edit { putString("theme_mode", "DARK"); putBoolean("dynamic_color", false) }
        assertEquals(UiPrefs(theme = ThemeMode.DARK, dynamicColor = false), store.load())
        store.save(UiPrefs())
        assertEquals(UiPrefs(), store.load())
    }
}
