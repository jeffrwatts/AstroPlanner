package com.jeffrwatts.astroplanner.android.feedback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.feedback.AttachedInfo
import com.jeffrwatts.astroplanner.feedback.FeedbackStatus
import com.jeffrwatts.astroplanner.feedback.FeedbackTopic
import com.jeffrwatts.astroplanner.feedback.FeedbackUiState
import com.jeffrwatts.astroplanner.feedback.FeedbackViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

/** Tools › Send feedback, or Report a problem from a photometry target's details ([topic] names it). */
@Composable
fun FeedbackRoute(topic: FeedbackTopic, onBack: () -> Unit) {
    val viewModel: FeedbackViewModel = koinViewModel(key = "feedback-${topic.objectId}-${topic.timeEpochMillis}") { parametersOf(topic) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    FeedbackScreen(uiState, onBack = onBack, onEdit = viewModel::edit, onSend = viewModel::send)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackScreen(uiState: FeedbackUiState, onBack: () -> Unit, onEdit: (String) -> Unit, onSend: () -> Unit) {
    val title = if (uiState.subjectName != null) R.string.feedback_report_title else R.string.feedback_title
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (uiState.status) {
                FeedbackStatus.SENT -> Done(stringResource(R.string.feedback_sent), onBack)
                FeedbackStatus.NOT_SENT_IN_DEVELOPMENT -> Done(stringResource(R.string.feedback_not_sent_debug), onBack)
                FeedbackStatus.EDITING -> {
                    uiState.subjectName?.let { Text(stringResource(R.string.feedback_about, it), style = MaterialTheme.typography.titleLarge) }
                    OutlinedTextField(
                        value = uiState.text,
                        onValueChange = onEdit,
                        label = { Text(stringResource(R.string.feedback_hint)) },
                        minLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(stringResource(R.string.feedback_attached_header), style = MaterialTheme.typography.titleMedium)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.attached.forEach { Text("• " + stringResource(it.label), style = MaterialTheme.typography.bodyLarge) }
                    }
                    Text(stringResource(R.string.feedback_privacy), style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = onSend, enabled = uiState.canSend, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                        Text(stringResource(R.string.feedback_send))
                    }
                }
            }
        }
    }
}

@Composable
private fun Done(message: String, onBack: () -> Unit) {
    Text(message, style = MaterialTheme.typography.titleLarge)
    Button(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Text(stringResource(R.string.feedback_done))
    }
}

private val AttachedInfo.label: Int
    get() = when (this) {
        AttachedInfo.APP_AND_SCREENS -> R.string.feedback_attached_app
        AttachedInfo.SITE_TIME -> R.string.feedback_attached_site
        AttachedInfo.STAR_DETAILS -> R.string.feedback_attached_star
        AttachedInfo.FIELD_OF_VIEW -> R.string.feedback_attached_fov
    }

@Preview
@Composable
private fun FeedbackScreenPreview() {
    AstroPlannerTheme {
        FeedbackScreen(
            FeedbackUiState(subjectName = "MP UMa", text = "The maximum came an hour late.", attached = AttachedInfo.entries),
            onBack = {}, onEdit = {}, onSend = {},
        )
    }
}
