package app.abcvorschule

import androidx.compose.ui.graphics.toArgb
import app.abcvorschule.ui.theme.DuskSkyTop
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `android:theme="@style/Theme.AbcVorschule.Splash"` an der Launcher-Activity ist
 * die einzige Stelle, die den Splash-Screen tatsächlich einschaltet —
 * `installSplashScreen()` in `MainActivity` bleibt zur Laufzeit wirkungslos, wenn
 * das Manifest stattdessen das normale `Theme.AbcVorschule` trägt. Kotlin-Code,
 * Themes und Tests könnten dann alle unverändert grün sein, während am Gerät der
 * alte Kaltstart (schwarzer Screen bzw. „Silbo …") wieder auftaucht — diese eine
 * Manifest-Zeile fällt sonst durch kein Review und keinen anderen Test auf.
 *
 * Als Unit-Test statt Instrumented-Test: die Regel steht im Manifest, und der
 * geteilte Emulator ist für eine Manifest-Zeile die teuerste denkbare Prüfung
 * (siehe `ManifestSoftInputTest`, gleiches Muster).
 */
class SplashThemeManifestTest {

    @Test
    fun mainActivityStartsWithTheSplashTheme() {
        val manifest = mainFile("AndroidManifest.xml").readText()
        assertTrue(
            "MainActivity braucht android:theme=\"@style/Theme.AbcVorschule.Splash\", sonst " +
                "bleibt installSplashScreen() wirkungslos und der alte Kaltstart kommt zurück",
            manifest.contains("android:theme=\"@style/Theme.AbcVorschule.Splash\""),
        )
    }

    /**
     * Fenster, Splash und Ladegrund müssen derselbe Ton sein, sonst blitzt beim Start
     * eine fremde Fläche auf. Das Theme kann die Kotlin-Konstante nicht lesen, also
     * stehen zwei Hexwerte im Repo, und dieser Test hält sie zusammen.
     */
    @Test
    fun windowAndSplashShareTheDuskSkyOfThePath() {
        val hex = Regex("<color name=\"dusk_sky_top\">#([0-9A-Fa-f]{8})</color>")
            .find(mainFile("res/values/colors.xml").readText())!!.groupValues[1]
        assertEquals(DuskSkyTop.toArgb(), hex.toLong(16).toInt())

        val themes = mainFile("res/values/themes.xml").readText()
        listOf("android:windowBackground", "windowSplashScreenBackground").forEach { item ->
            assertTrue(
                "$item muss @color/dusk_sky_top sein",
                themes.contains("<item name=\"$item\">@color/dusk_sky_top</item>"),
            )
        }
    }

    /**
     * Der Test läuft im Modulverzeichnis (`app/`), die IDE startet ihn aber auch
     * gern aus dem Repo-Wurzelverzeichnis. Also von hier aus nach oben suchen,
     * statt einen der beiden Pfade fest zu verdrahten.
     */
    private fun mainFile(path: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            listOf("src/main", "app/src/main").forEach { root ->
                val candidate = File(dir, "$root/$path")
                if (candidate.isFile) return candidate
            }
            dir = dir.parentFile
        }
        throw AssertionError("$path nicht gefunden, gestartet in ${File("").absolutePath}")
    }
}
