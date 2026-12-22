package app.abcvorschule.ui.path

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.foundation.layout.fillMaxSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.abcvorschule.content.ContentRepository
import app.abcvorschule.content.LessonSigns
import app.abcvorschule.progress.LearnerProgress
import app.abcvorschule.progress.LessonGating
import app.abcvorschule.progress.SkillStats
import app.abcvorschule.ui.theme.AbcTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Frames der Startseite direkt nach einer zu Ende gespielten Lektion: ihre Karte springt
 * und wirft Sterne, dann wandert das Karussell zur nächsten. Dazu erster Start, Mitte der
 * Fibel, Anlauttabelle und Ende. Kein Assert — ohne diesen Lauf
 * müsste man sich für jede Sichtprüfung durch eine ganze Lektion spielen. Abholen mit
 * `adb exec-out run-as app.silbo.abcvorschule cat files/pathshots/<name>`.
 */
@RunWith(AndroidJUnit4::class)
class PathAdvanceShotTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir: File by lazy { File(context.filesDir, "pathshots").apply { mkdirs() } }

    @Test
    fun finishingTheFirstLessonWithHelpHopsToTheSecond() {
        val pack = ContentRepository.fromContext(context).load()
        val first = pack.authoredLessons.first()
        // Mit „Zeig mir" durchgespielt: die Karte bleibt „angefangen", das Karussell zieht trotzdem weiter.
        val progress = LearnerProgress(
            taskStats = pack.tasksOf(first).associate { it.id to SkillStats(attempts = 1, resolves = 1) },
        ).let { LessonGating.finish(pack, it, first.id) }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AbcTheme {
                PathScreen(
                    lessons = pack.lessons,
                    states = LessonGating.states(pack, progress),
                    signsByLessonId = pack.lessons.associate { it.id to LessonSigns.forLesson(pack, it) },
                    highlightedLessonId = LessonGating.nextLesson(pack, progress)?.id,
                    advanceFromLessonId = first.id,
                    advanceFinished = true,
                    points = 12,
                    onOpenLesson = {},
                    onAdvanceAnimated = {},
                    onParentGateUnlocked = {},
                    modifier = Modifier.fillMaxSize().testTag("shot"),
                )
            }
        }
        var t = 0L
        listOf(0L, 350L, 500L, 650L, 850L, 1100L, 1400L, 1650L, 1900L, 2300L, 2700L, 3200L).forEach { at ->
            rule.mainClock.advanceTimeBy(at - t)
            t = at
            save("advance_%04d.png".format(at))
        }
    }

    /** Alles beendet: letzte Karte, keine leuchtet als nächste. */
    @Test
    fun theFinishedPathEndsAtTheHouse() {
        val pack = ContentRepository.fromContext(context).load()
        val progress = pack.authoredLessons.fold(LearnerProgress()) { p, lesson -> LessonGating.finish(pack, p, lesson.id) }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AbcTheme {
                PathScreen(
                    lessons = pack.lessons,
                    states = LessonGating.states(pack, progress),
                    signsByLessonId = pack.lessons.associate { it.id to LessonSigns.forLesson(pack, it) },
                    highlightedLessonId = LessonGating.nextLesson(pack, progress)?.id,
                    advanceFromLessonId = null,
                    advanceFinished = false,
                    points = 312,
                    allFinished = true,
                    onOpenLesson = {},
                    onAdvanceAnimated = {},
                    onParentGateUnlocked = {},
                    modifier = Modifier.fillMaxSize().testTag("shot"),
                )
            }
        }
        rule.mainClock.advanceTimeBy(1000L)
        save("goal.png")
    }

    @Test
    fun firstStartLessonTwelveAndTheLetterIndex() {
        val pack = ContentRepository.fromContext(context).load()
        var progress by mutableStateOf(LearnerProgress())
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AbcTheme {
                key(progress) {
                    PathScreen(
                        lessons = pack.lessons,
                        states = LessonGating.states(pack, progress),
                        signsByLessonId = pack.lessons.associate { it.id to LessonSigns.forLesson(pack, it) },
                        highlightedLessonId = LessonGating.nextLesson(pack, progress)?.id,
                        advanceFromLessonId = null,
                        advanceFinished = false,
                        points = progress.taskStats.size,
                        onOpenLesson = {},
                        onAdvanceAnimated = {},
                        onParentGateUnlocked = {},
                        modifier = Modifier.fillMaxSize().testTag("shot"),
                    )
                }
            }
        }
        rule.mainClock.advanceTimeBy(900L)
        save("start.png")
        rule.mainClock.advanceTimeBy(1100L)
        save("start_tease.png")
        progress = pack.authoredLessons.take(11).fold(LearnerProgress()) { p, lesson ->
            LessonGating.finish(pack, p, lesson.id).copy(
                taskStats = p.taskStats + pack.tasksOf(lesson).associate { it.id to SkillStats(attempts = 1, correct = 1) },
            )
        }
        rule.mainClock.advanceTimeBy(900L)
        save("lesson12.png")
        rule.onNodeWithTag("letter_index_button").performClick()
        rule.mainClock.advanceTimeBy(500L)
        save("index.png")
        rule.onNodeWithTag("letter_letter-sch").performClick()
        rule.mainClock.advanceTimeBy(900L)
        save("sch.png")
    }

    private fun save(name: String) {
        val bitmap = rule.onNodeWithTag("shot").captureToImage().asAndroidBitmap()
        File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
