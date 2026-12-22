package app.abcvorschule.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.abcvorschule.R
import app.abcvorschule.progress.ParentMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentSheet(
    currentMode: ParentMode,
    finishedLessons: Int,
    totalLessons: Int,
    onSelectMode: (ParentMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.parent_title),
                style = MaterialTheme.typography.headlineMedium,
            )
            // onSurface (WarmInk) statt WarmMuted: titleMedium ist in dieser App
            // nicht überschrieben, bleibt also bei Material3s 16sp/Medium — Kleintext
            // im Sinne von WCAG, und der Abschnitt ist reiner Erwachsenentext. Auf
            // der Fläche des Sheets (CreamPanel) kam WarmMuted nur auf 4.04:1 und
            // verfehlte die 4.5:1; WarmInk liegt dort bei 10.07:1. Die Rangfolge
            // gegenüber den Optionen darunter trägt weiterhin die Größe (16sp gegen
            // titleLarge 22sp), nicht die Farbe.
            SectionTitle(stringResource(R.string.parent_section_difficulty))
            Column(modifier = Modifier.selectableGroup()) {
                ModeOption(
                    label = stringResource(R.string.mode_auto),
                    explanation = stringResource(R.string.mode_auto_explanation),
                    selected = currentMode == ParentMode.Auto,
                    onSelect = { onSelectMode(ParentMode.Auto) },
                )
                ModeOption(
                    label = stringResource(R.string.mode_beginner),
                    explanation = stringResource(R.string.mode_beginner_explanation),
                    selected = currentMode == ParentMode.Beginner,
                    onSelect = { onSelectMode(ParentMode.Beginner) },
                )
                ModeOption(
                    label = stringResource(R.string.mode_advanced),
                    explanation = stringResource(R.string.mode_advanced_explanation),
                    selected = currentMode == ParentMode.Advanced,
                    onSelect = { onSelectMode(ParentMode.Advanced) },
                )
            }
            HorizontalDivider()
            SectionTitle(stringResource(R.string.parent_section_progress))
            Text(
                text = stringResource(R.string.parent_progress, finishedLessons, totalLessons),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun ModeOption(
    label: String,
    explanation: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(
                selected = selected,
                onClick = onSelect,
                role = Role.RadioButton,
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Nur die Zeile ist Klickziel; ein zweites am Knopf lässt TalkBack sie doppelt vorlesen.
        RadioButton(selected = selected, onClick = null)
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
