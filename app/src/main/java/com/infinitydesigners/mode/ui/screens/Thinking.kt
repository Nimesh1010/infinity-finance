package com.infinitydesigners.mode.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.infinitydesigners.mode.data.ThoughtRecordEntity
import com.infinitydesigners.mode.engine.Emotions
import com.infinitydesigners.mode.engine.Thinking
import com.infinitydesigners.mode.data.Clock
import com.infinitydesigners.mode.ui.LocalNav
import com.infinitydesigners.mode.ui.LocalRepo
import com.infinitydesigners.mode.ui.Route
import com.infinitydesigners.mode.ui.components.*
import com.infinitydesigners.mode.ui.theme.P
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun ThinkingScreen() {
    val nav = LocalNav.current
    val records by LocalRepo.current.dao.thoughtsFlow().collectAsState(initial = emptyList())
    Screen("Thinking patterns", nav::pop) {
        block { Text("Thoughts are not facts. Learning to notice common thinking patterns makes it easier to respond rather than react — without suppressing what you feel.", style = MaterialTheme.typography.bodyMedium, color = P.c.text2) }
        block { PrimaryButton("New thought record", Modifier.fillMaxWidth()) { nav.push(Route.ThoughtRecord("OVERTHINKING")) } }
        for (p in Thinking.patterns) block(key = p.id) {
            val count = records.count { it.pattern == p.id }
            ModeCard(onClick = { nav.push(Route.Pattern(p.id)) }, padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleMedium, color = P.c.text)
                        Text(p.summary, style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                    }
                    if (count > 0) { Spacer(Modifier.width(8.dp)); Pill("$count", P.c.accent) }
                }
            }
        }
        if (records.isNotEmpty()) block { SecondaryButton("View all thought records (${records.size})", Modifier.fillMaxWidth()) { nav.push(Route.History("thoughts")) } }
    }
}

@Composable
fun PatternScreen(id: String) {
    val nav = LocalNav.current
    val p = Thinking.byId(id) ?: return Screen("Pattern", nav::pop) { block { Empty("Not found.") } }
    Screen(p.title, nav::pop) {
        block { Text(p.summary, style = MaterialTheme.typography.bodyLarge, color = P.c.text) }
        block { ModeCard { Label("Common signs"); Spacer(Modifier.height(6.dp)); for (s in p.signs) Bullet(s) } }
        block { ModeCard { Label("Example"); Spacer(Modifier.height(6.dp)); Text(p.example, style = MaterialTheme.typography.bodyLarge, color = P.c.text2) } }
        block { ModeCard { Label("Reframing questions"); Spacer(Modifier.height(6.dp)); for (q in p.questions) Bullet(q) } }
        block { ModeCard(border = P.c.accent.copy(alpha = 0.5f)) { Label("Practice", color = P.c.accent); Spacer(Modifier.height(6.dp)); Text(p.exercise, style = MaterialTheme.typography.bodyMedium, color = P.c.text) } }
        block { PrimaryButton("Work through a thought", Modifier.fillMaxWidth()) { nav.push(Route.ThoughtRecord(p.id)) } }
    }
}

@Composable
fun ThoughtRecordScreen(patternId: String, taskId: Long?) {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var pattern by rememberSaveable { mutableStateOf(patternId) }
    var situation by rememberSaveable { mutableStateOf("") }
    var thought by rememberSaveable { mutableStateOf("") }
    var emotion by rememberSaveable { mutableStateOf("") }
    var before by rememberSaveable { mutableFloatStateOf(6f) }
    var evFor by rememberSaveable { mutableStateOf("") }
    var evAgainst by rememberSaveable { mutableStateOf("") }
    var alternative by rememberSaveable { mutableStateOf("") }
    var response by rememberSaveable { mutableStateOf("") }
    var after by rememberSaveable { mutableFloatStateOf(4f) }
    var saved by remember { mutableStateOf(false) }
    val p = Thinking.byId(pattern) ?: Thinking.patterns.first()
    val valid = situation.isNotBlank() && thought.isNotBlank() && alternative.isNotBlank()

    Screen("Thought record", nav::pop) {
        if (saved) {
            block {
                SessionDone(
                    "Recorded", if (after < before) "The emotion's intensity dropped from ${before.toInt()} to ${after.toInt()}. That's the effect of looking at a thought from another angle."
                    else "Even when feelings don't shift straight away, practising a balanced view builds the skill.", taskId,
                ) { nav.pop() }
            }
            return@Screen
        }
        block {
            Label("Pattern")
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (x in Thinking.patterns) SelectChip(x.title, x.id == pattern) { pattern = x.id }
            }
        }
        block { ModeTextField(situation, { situation = it.take(800) }, "Situation — what happened?", minLines = 2) }
        block { ModeTextField(thought, { thought = it.take(800) }, "Automatic thought — what went through your mind?", minLines = 2, placeholder = p.example) }
        block {
            ModeTextField(emotion, { emotion = it.take(80) }, "Emotion", singleLine = true)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (e in listOf("Anxious", "Frustrated", "Sad", "Ashamed", "Worried", "Angry", "Insecure", "Overwhelmed")) SelectChip(e, emotion == e) { emotion = e }
            }
            Spacer(Modifier.height(8.dp))
            Text("Intensity now: ${before.toInt()} / 10", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
            Slider(before, { before = it }, valueRange = 0f..10f, steps = 9, colors = SliderDefaults.colors(thumbColor = P.c.warning, activeTrackColor = P.c.warning, inactiveTrackColor = P.c.border))
        }
        block { ModeTextField(evFor, { evFor = it.take(800) }, "Evidence that supports the thought", minLines = 2) }
        block { ModeTextField(evAgainst, { evAgainst = it.take(800) }, "Evidence that doesn't fit the thought", minLines = 2) }
        block {
            ModeCard(padding = 14.dp) {
                Label("Questions to help", color = P.c.accent)
                Spacer(Modifier.height(6.dp))
                for (q in p.questions) Bullet(q)
            }
        }
        block { ModeTextField(alternative, { alternative = it.take(800) }, "A more balanced perspective", minLines = 3) }
        block { ModeTextField(response, { response = it.take(800) }, "How I'd like to respond", minLines = 2) }
        block {
            Text("Intensity after reflecting: ${after.toInt()} / 10", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
            Slider(after, { after = it }, valueRange = 0f..10f, steps = 9, colors = SliderDefaults.colors(thumbColor = P.c.success, activeTrackColor = P.c.success, inactiveTrackColor = P.c.border))
        }
        block {
            PrimaryButton("Save", Modifier.fillMaxWidth(), enabled = valid) {
                scope.launch {
                    repo.dao.insertThought(
                        ThoughtRecordEntity(
                            timestamp = Clock.now(), pattern = pattern, situation = situation.trim(), automaticThought = thought.trim(),
                            emotion = emotion.trim(), intensityBefore = before.toInt(), evidenceFor = evFor.trim(), evidenceAgainst = evAgainst.trim(),
                            alternative = alternative.trim(), response = response.trim(), intensityAfter = after.toInt(),
                        )
                    )
                    repo.completeTask(taskId)
                    saved = true
                }
            }
            if (!valid) { Spacer(Modifier.height(6.dp)); Text("Add the situation, the thought and a balanced perspective to save.", style = MaterialTheme.typography.bodySmall, color = P.c.text2) }
        }
    }
}

@Composable
fun HistoryScreen(type: String) {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    var deleteId by remember { mutableStateOf<Long?>(null) }
    when (type) {
        "emotions" -> {
            val list by repo.dao.emotionsFlow().collectAsState(initial = emptyList())
            Screen("Emotion journal", nav::pop) {
                if (list.isEmpty()) block { Empty("No reflections yet. Use the emotion wheel in Reset.") }
                for (e in list) block(key = e.id) {
                    ModeCard {
                        Row { Text(fmt.format(Date(e.timestamp)), style = MaterialTheme.typography.bodySmall, color = P.c.text2, modifier = Modifier.weight(1f)); TextButton(onClick = { deleteId = e.id }) { Text("Delete", color = P.c.text2) } }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for ((n, v) in Emotions.decode(e.emotions)) Pill("$n · $v", Color(Emotions.colorOf(n)))
                        }
                        Field("What happened", e.happened); Field("Thoughts", e.thoughts); Field("Possible contributors", e.contributors); Field("Needs", e.needs); Field("Action", e.action)
                    }
                }
            }
            deleteId?.let { id -> ConfirmDialog("Delete entry?", "This reflection will be permanently deleted.", "Delete", true, { deleteId = null }) { scope.launch { repo.dao.deleteEmotion(id); deleteId = null } } }
        }
        "thoughts" -> {
            val list by repo.dao.thoughtsFlow().collectAsState(initial = emptyList())
            Screen("Thought records", nav::pop) {
                if (list.isEmpty()) block { Empty("No thought records yet.") }
                for (t in list) block(key = t.id) {
                    ModeCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(Thinking.byId(t.pattern)?.title ?: t.pattern, style = MaterialTheme.typography.titleSmall, color = P.c.accent)
                                Text(fmt.format(Date(t.timestamp)), style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                            }
                            TextButton(onClick = { deleteId = t.id }) { Text("Delete", color = P.c.text2) }
                        }
                        Field("Situation", t.situation); Field("Automatic thought", t.automaticThought)
                        Field("Emotion", "${t.emotion} ${t.intensityBefore}/10 → ${t.intensityAfter}/10")
                        Field("Evidence for", t.evidenceFor); Field("Evidence against", t.evidenceAgainst)
                        Field("Balanced perspective", t.alternative); Field("Response", t.response)
                    }
                }
            }
            deleteId?.let { id -> ConfirmDialog("Delete record?", "This thought record will be permanently deleted.", "Delete", true, { deleteId = null }) { scope.launch { repo.dao.deleteThought(id); deleteId = null } } }
        }
        else -> {
            val list by repo.dao.journalFlow().collectAsState(initial = emptyList())
            Screen("Journal", nav::pop) {
                if (list.isEmpty()) block { Empty("No journal entries yet.") }
                for (j in list) block(key = j.id) {
                    ModeCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(j.prompt, style = MaterialTheme.typography.titleSmall, color = P.c.accent)
                                Text(fmt.format(Date(j.timestamp)), style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                            }
                            TextButton(onClick = { deleteId = j.id }) { Text("Delete", color = P.c.text2) }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(j.body, style = MaterialTheme.typography.bodyMedium, color = P.c.text)
                    }
                }
            }
            deleteId?.let { id -> ConfirmDialog("Delete entry?", "This entry will be permanently deleted.", "Delete", true, { deleteId = null }) { scope.launch { repo.dao.deleteJournal(id); deleteId = null } } }
        }
    }
}

@Composable
private fun Field(label: String, value: String) {
    if (value.isBlank()) return
    Spacer(Modifier.height(10.dp))
    Text(label, style = MaterialTheme.typography.labelMedium, color = P.c.text2)
    Text(value, style = MaterialTheme.typography.bodyMedium, color = P.c.text)
}
