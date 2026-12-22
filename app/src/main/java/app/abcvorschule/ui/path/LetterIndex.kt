package app.abcvorschule.ui.path

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.abcvorschule.content.Lesson
import app.abcvorschule.content.LessonSign
import app.abcvorschule.content.SignBlock
import app.abcvorschule.ui.theme.DuskSkyTop
import java.text.Collator
import java.util.Locale
import kotlin.math.ceil

/** Alle Laute der Fibel von A bis Z, jeder mit der Karte, auf der er eingeführt wird. */
internal object LetterIndex {
    data class Entry(val block: SignBlock, val page: Int, val group: Int)

    fun entries(lessons: List<Lesson>, signsByLessonId: Map<String, LessonSign>): List<Entry> {
        val german = Collator.getInstance(Locale.GERMAN)
        return lessons
            .flatMapIndexed { page, lesson ->
                signsByLessonId[lesson.id]?.blocks.orEmpty()
                    .filter { it.atomId.isNotEmpty() }
                    .map { Entry(it, page, LessonCardTones.groupOf(lesson.phase)) }
            }
            .distinctBy { it.block.atomId }
            .sortedWith { a, b -> german.compare(a.block.glyph, b.block.glyph) }
    }

    /** Spalten, bei denen alles ohne Scrollen auf den Schirm passt und die Kacheln groß bleiben. */
    fun columns(count: Int, width: Float, height: Float): Int {
        if (count <= 0 || width <= 0f || height <= 0f) return 1
        return (1..count).maxBy { columns ->
            val rows = ceil(count / columns.toFloat())
            // Eine Kachel ist hochkant: Bild oben, Laut darunter.
            minOf(width / columns, height / rows / TileAspect)
        }
    }

    private const val TileAspect = 1.25f
}

/**
 * Die Anlauttabelle über dem Karussell. Die Karten stehen in Fibel-Reihenfolge, nicht im
 * Alphabet; wer „das F" sucht, findet es hier und landet mit einem Tipp auf seiner
 * Karte. Alles auf einen Blick, ohne Scrollen. Ein Tipp daneben schließt sie.
 */
@Composable
internal fun LetterIndexOverlay(
    entries: List<LetterIndex.Entry>,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    contentTop: androidx.compose.ui.unit.Dp,
) {
    Box(
        modifier
            .fillMaxSize()
            .background(DuskSkyTop.copy(alpha = 0.94f))
            .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
            .testTag("letter_index"),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 14.dp, end = 14.dp, top = contentTop, bottom = 16.dp),
        ) {
            val columns = LetterIndex.columns(entries.size, maxWidth.value, maxHeight.value)
            val rows = entries.chunked(columns)
            val width = (maxWidth.value - (columns - 1) * TileGapDp) / columns
            val height = (maxHeight.value - (rows.size - 1) * TileGapDp) / rows.size
            Column(verticalArrangement = Arrangement.spacedBy(TileGapDp.dp)) {
                rows.forEach { row ->
                    Row(
                        Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(TileGapDp.dp),
                    ) {
                        row.forEach { entry ->
                            LetterTile(entry, width, height, Modifier.weight(1f)) { onPick(entry.page) }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LetterTile(entry: LetterIndex.Entry, width: Float, height: Float, modifier: Modifier, onClick: () -> Unit) {
    val inner = width - 2 * TilePadDp
    val glyph = minOf(height * 0.32f, inner / LessonCardLayout.glyphEm(entry.block.glyph))
    Box(
        modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .testTag("letter_${entry.block.atomId}")
            .clickable(onClick = onClick)
            .paper(LessonCardTones.forGroup(entry.group), grains = 24)
            .padding(TilePadDp.dp)
            .clearAndSetSemantics { contentDescription = entry.block.glyph },
    ) {
        SoundPicture(
            block = entry.block,
            width = inner,
            height = height - 2 * TilePadDp,
            glyphDp = glyph,
            corner = 10.dp,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private const val TileGapDp = 7f
private const val TilePadDp = 5f
