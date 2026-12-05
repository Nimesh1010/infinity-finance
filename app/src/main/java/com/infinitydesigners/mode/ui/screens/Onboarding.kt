package com.infinitydesigners.mode.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.infinitydesigners.mode.data.Clock
import com.infinitydesigners.mode.data.Settings
import com.infinitydesigners.mode.engine.*
import com.infinitydesigners.mode.ui.LocalRepo
import com.infinitydesigners.mode.ui.components.*
import com.infinitydesigners.mode.ui.theme.P
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun Splash() {
    Box(Modifier.fillMaxSize().background(P.c.bg), contentAlignment = Alignment.Center) { Wordmark() }
}

private enum class OnbStep { WELCOME, INTRO, QUESTIONS, LIFESTYLE, PROFILE, MODE, PROGRAM }

@Composable
fun Onboarding() {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf<Settings?>(null) }
    LaunchedEffect(Unit) { settings = repo.settings() }
    val s = settings
    if (s == null) { Splash(); return }

    var step by remember { mutableStateOf(if (s.onboardingAnswers != null) OnbStep.QUESTIONS else OnbStep.WELCOME) }
    var name by remember { mutableStateOf(s.name) }
    var answers by remember { mutableStateOf(Answers.fromJson(s.onboardingAnswers).map) }
    var qIndex by remember { mutableIntStateOf(0) }
    var wake by remember { mutableIntStateOf(s.wake) }
    var sleep by remember { mutableIntStateOf(s.sleep) }
    var workStart by remember { mutableIntStateOf(s.workStart) }
    var workEnd by remember { mutableIntStateOf(s.workEnd) }
    var workDays by remember { mutableStateOf(s.workDays) }
    var available by remember { mutableIntStateOf(s.available) }
    var profile by remember { mutableStateOf<Profile?>(null) }
    var selected by remember { mutableStateOf(setOf<ModeType>()) }
    var hybrid by remember { mutableStateOf(false) }
    var duration by remember { mutableIntStateOf(30) }
    var intensity by remember { mutableIntStateOf(2) }
    var busy by remember { mutableStateOf(false) }

    val visible = Assessment.visible(Answers(answers))
    if (qIndex > visible.lastIndex) qIndex = visible.lastIndex.coerceAtLeast(0)

    fun saveAnswers(m: Map<String, List<String>>) {
        answers = m
        scope.launch { repo.put(Settings.K.ONB_ANSWERS, Answers(m).toJson()) }
    }

    BackHandler(enabled = step != OnbStep.WELCOME) {
        step = when (step) {
            OnbStep.INTRO -> OnbStep.WELCOME
            OnbStep.QUESTIONS -> if (qIndex > 0) { qIndex--; OnbStep.QUESTIONS } else OnbStep.INTRO
            OnbStep.LIFESTYLE -> OnbStep.QUESTIONS
            OnbStep.PROFILE -> OnbStep.LIFESTYLE
            OnbStep.MODE -> OnbStep.PROFILE
            OnbStep.PROGRAM -> OnbStep.MODE
            OnbStep.WELCOME -> OnbStep.WELCOME
        }
    }

    Column(Modifier.fillMaxSize().background(P.c.bg).systemBarsPadding().imePadding()) {
        AnimatedContent(step, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "onb", modifier = Modifier.weight(1f)) { st ->
            when (st) {
                OnbStep.WELCOME -> Welcome { step = OnbStep.INTRO }
                OnbStep.INTRO -> Intro(name, { name = it }) {
                    scope.launch { repo.put(Settings.K.NAME, name.trim()) }
                    step = OnbStep.QUESTIONS
                }
                OnbStep.QUESTIONS -> {
                    val q = visible.getOrNull(qIndex)
                    if (q == null) step = OnbStep.LIFESTYLE else QuestionPage(
                        q, qIndex, visible.size, Answers(answers),
                        onAnswer = { v -> saveAnswers(answers + (q.id to v)) },
                        onNext = {
                            val nowVisible = Assessment.visible(Answers(answers))
                            val idx = nowVisible.indexOfFirst { it.id == q.id }
                            if (idx >= nowVisible.lastIndex) step = OnbStep.LIFESTYLE else qIndex = idx + 1
                        },
                        onBack = { if (qIndex > 0) qIndex-- else step = OnbStep.INTRO },
                    )
                }
                OnbStep.LIFESTYLE -> Lifestyle(
                    wake, { wake = it }, sleep, { sleep = it }, workStart, { workStart = it }, workEnd, { workEnd = it },
                    workDays, { workDays = it }, available, { available = it },
                ) {
                    scope.launch {
                        repo.putAll(
                            mapOf(
                                Settings.K.WAKE to wake.toString(), Settings.K.SLEEP to sleep.toString(),
                                Settings.K.WORK_START to workStart.toString(), Settings.K.WORK_END to workEnd.toString(),
                                Settings.K.WORK_DAYS to workDays.sorted().joinToString(","), Settings.K.AVAILABLE to available.toString(),
                            )
                        )
                    }
                    profile = Assessment.profile(Answers(answers))
                    selected = profile!!.suggestedModes.take(1).toSet()
                    step = OnbStep.PROFILE
                }
                OnbStep.PROFILE -> profile?.let { ProfileResult(it) { step = OnbStep.MODE } }
                OnbStep.MODE -> ChooseMode(profile?.suggestedModes ?: emptyList(), selected, hybrid, { hybrid = it; if (!it && selected.size > 1) selected = setOf(selected.first()) }) { m ->
                    selected = if (hybrid) { if (m in selected) selected - m else if (selected.size < 3) selected + m else selected } else setOf(m)
                }
                OnbStep.PROGRAM -> ProgramSetup(duration, { duration = it }, intensity, { intensity = it }, busy) {
                    busy = true
                    scope.launch {
                        val a = Answers(answers)
                        repo.saveAssessment(a, "INITIAL")
                        val mix = ModeMix(selected.associateWith { 1f })
                        repo.startProgram(mix, intensity, duration, resumeIfPossible = false)
                        repo.dao.deleteSetting(Settings.K.ONB_ANSWERS)
                        repo.put(Settings.K.ONBOARDED, true)
                    }
                }
            }
        }
        if (step == OnbStep.MODE) {
            Box(Modifier.padding(20.dp)) {
                PrimaryButton(
                    if (selected.isEmpty()) "Choose a mode" else "Continue with ${if (selected.size > 1) "Hybrid" else selected.first().title}",
                    Modifier.fillMaxWidth(), enabled = selected.isNotEmpty(),
                ) { step = OnbStep.PROGRAM }
            }
        }
    }
}

@Composable
private fun Welcome(onNext: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Wordmark()
        Spacer(Modifier.height(48.dp))
        for (line in listOf("Understand yourself.", "Choose your direction.", "Develop sustainably.", "Become your desired self.")) {
            Text(line, style = MaterialTheme.typography.titleMedium, color = P.c.text2, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
        }
        Spacer(Modifier.weight(1f))
        PrimaryButton("Begin", Modifier.fillMaxWidth(), onClick = onNext)
        Spacer(Modifier.height(10.dp))
        Text("About 5 minutes · Everything stays on your device", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
    }
}

@Composable
private fun Intro(name: String, onName: (String) -> Unit, onNext: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Spacer(Modifier.height(24.dp))
        Heading("Before we begin", "A short assessment helps MODE understand where you are today, so your programme fits your life.")
        Spacer(Modifier.height(24.dp))
        ModeTextField(name, onName, "What should we call you?", singleLine = true)
        Spacer(Modifier.height(24.dp))
        ModeCard {
            Label("Good to know")
            Spacer(Modifier.height(10.dp))
            Bullet("Your answers create a descriptive development profile, not a psychological diagnosis.")
            Bullet("The modes are lifestyle frameworks, not scientific personality types.")
            Bullet("MODE supports everyday wellbeing. It is not a substitute for medical or psychological care.")
            Bullet("All data is encrypted and stored only on this device.")
        }
        Spacer(Modifier.height(28.dp))
        PrimaryButton("Start assessment", Modifier.fillMaxWidth(), onClick = onNext)
    }
}

@Composable
fun QuestionPage(q: Question, index: Int, total: Int, a: Answers, onAnswer: (List<String>) -> Unit, onNext: () -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Back", color = P.c.text2) }
            Spacer(Modifier.weight(1f))
            Text("${index + 1} of $total", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
        }
        LinearBar((index + 1f) / total)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(32.dp))
            Label(q.section, color = P.c.accent)
            Spacer(Modifier.height(10.dp))
            Text(q.text, style = MaterialTheme.typography.headlineSmall, color = P.c.text)
            if (q.hint.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(q.hint, style = MaterialTheme.typography.bodySmall, color = P.c.text2) }
            Spacer(Modifier.height(28.dp))
            when (q.type) {
                QType.SINGLE -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    q.options.forEachIndexed { i, o ->
                        SelectChip(o.label, a.single(q.id) == i, Modifier.fillMaxWidth()) {
                            onAnswer(listOf(i.toString()))
                            scope.launch { delay(260); onNext() }
                        }
                    }
                }
                QType.MULTI -> {
                    val cur = a.multi(q.id)
                    val max = if (q.id == "priorities") 3 else 99
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        q.options.forEachIndexed { i, o ->
                            SelectChip(o.label, i in cur) {
                                val none = q.options.indexOfFirst { it.label.startsWith("None") }
                                val next = when {
                                    i in cur -> cur - i
                                    i == none -> listOf(i)
                                    cur.size >= max -> cur
                                    else -> (cur - none) + i
                                }
                                onAnswer(next.map { it.toString() })
                            }
                        }
                    }
                }
                QType.SCALE -> RatingRow("", a.single(q.id) ?: 0, q.scaleLow, q.scaleHigh) { onAnswer(listOf(it.toString())) }
                QType.TEXT -> ModeTextField(a.text(q.id), { onAnswer(listOf(it)) }, "Your answer", minLines = 3)
            }
        }
        val canNext = when (q.type) { QType.SINGLE, QType.SCALE -> a.has(q.id); QType.MULTI, QType.TEXT -> true }
        PrimaryButton(if (q.type == QType.TEXT && a.text(q.id).isBlank()) "Skip" else "Next", Modifier.fillMaxWidth().padding(bottom = 16.dp), enabled = canNext, onClick = onNext)
    }
}

@Composable
private fun Lifestyle(
    wake: Int, onWake: (Int) -> Unit, sleep: Int, onSleep: (Int) -> Unit, ws: Int, onWs: (Int) -> Unit, we: Int, onWe: (Int) -> Unit,
    days: Set<Int>, onDays: (Set<Int>) -> Unit, available: Int, onAvailable: (Int) -> Unit, onNext: () -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Heading("Your daily rhythm", "Routines are built around your real schedule and available time.")
        Spacer(Modifier.height(24.dp))
        Label("Sleep")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeField("Wake up", wake, Modifier.weight(1f), onWake)
            TimeField("Bedtime", sleep, Modifier.weight(1f), onSleep)
        }
        Spacer(Modifier.height(20.dp))
        Label("Work, study or main responsibilities")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeField("Starts", ws, Modifier.weight(1f), onWs)
            TimeField("Ends", we, Modifier.weight(1f), onWe)
        }
        Spacer(Modifier.height(12.dp))
        DayPicker(days, onDays)
        Spacer(Modifier.height(20.dp))
        Label("Time for personal development each day")
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in listOf(15, 30, 45, 60, 90, 120)) SelectChip(if (m < 60) "$m min" else "${m / 60}h${if (m % 60 > 0) " ${m % 60}m" else ""}", available == m) { onAvailable(m) }
        }
        Spacer(Modifier.height(32.dp))
        PrimaryButton("See my profile", Modifier.fillMaxWidth(), onClick = onNext)
    }
}

@Composable
fun DayPicker(days: Set<Int>, onDays: (Set<Int>) -> Unit) {
    val names = listOf("M", "T", "W", "T", "F", "S", "S")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        for (d in 1..7) SelectChip(names[d - 1], d in days, Modifier.weight(1f)) { onDays(if (d in days) days - d else days + d) }
    }
}

@Composable
fun ProfileResult(p: Profile, buttonText: String = "Choose my direction", onNext: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Heading("Your development profile", "Based on your answers. Self-reported and descriptive — not a clinical assessment.")
        Spacer(Modifier.height(16.dp))
        RadarChart(Trait.entries.map { it.short }, listOf(RadarSeries(Trait.entries.map { (p.scores[it] ?: 50).toFloat() }, P.c.accent, "Today")))
        Text(p.summary, style = MaterialTheme.typography.bodyLarge, color = P.c.text)
        Spacer(Modifier.height(20.dp))
        if (p.strengths.isNotEmpty()) {
            Label("Relative strengths", color = P.c.success)
            Spacer(Modifier.height(8.dp))
            for (t in p.strengths) TraitLine(t, p.scores[t] ?: 50, P.c.success)
            Spacer(Modifier.height(16.dp))
        }
        Label("Areas to develop", color = P.c.warning)
        Spacer(Modifier.height(8.dp))
        for (t in p.growth) TraitLine(t, p.scores[t] ?: 50, P.c.warning)
        if (p.notes.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            ModeCard {
                Label("Notes for your programme")
                Spacer(Modifier.height(8.dp))
                for (n in p.notes) Bullet(n)
            }
        }
        Spacer(Modifier.height(28.dp))
        PrimaryButton(buttonText, Modifier.fillMaxWidth(), onClick = onNext)
    }
}

@Composable
fun TraitLine(t: Trait, score: Int, color: Color) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row {
            Text(t.label, style = MaterialTheme.typography.titleSmall, color = P.c.text, modifier = Modifier.weight(1f))
            Text(levelOf(score).label, style = MaterialTheme.typography.bodySmall, color = color)
        }
        Spacer(Modifier.height(6.dp))
        LinearBar(score / 100f, color, 4.dp)
        Spacer(Modifier.height(6.dp))
        Text(TraitText.describe(t, levelOf(score)), style = MaterialTheme.typography.bodySmall, color = P.c.text2)
    }
}

@Composable
private fun ChooseMode(suggested: List<ModeType>, selected: Set<ModeType>, hybrid: Boolean, onHybrid: (Boolean) -> Unit, onClick: (ModeType) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(24.dp))
        Heading("Choose your direction", "Pick the mode you want to grow towards. Suggested modes match your profile, but the choice is yours.")
        Spacer(Modifier.height(12.dp))
        ModeCard(padding = 12.dp) {
            SwitchRow("Hybrid mode", "Combine up to three modes into your own identity", hybrid, onHybrid)
        }
        Spacer(Modifier.height(16.dp))
        ModeGrid(selected, suggested, onClick)
        Spacer(Modifier.height(12.dp))
        Text("Modes are lifestyle frameworks, not scientifically established personality categories.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
fun ProgramOptions(duration: Int, onDuration: (Int) -> Unit, intensity: Int, onIntensity: (Int) -> Unit) = Column(Modifier.fillMaxWidth()) {
    Label("Programme length")
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (d in Program.DURATIONS) SelectChip("$d", d == duration, Modifier.weight(1f)) { onDuration(d) }
    }
    Spacer(Modifier.height(6.dp))
    Text("Days. A structure for your effort — real change takes as long as it takes, and continues after the programme ends.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
    Spacer(Modifier.height(22.dp))
    Label("Intensity")
    Spacer(Modifier.height(8.dp))
    val desc = mapOf(
        1 to "Fewer, shorter tasks. Ideal when life is busy or energy is low.",
        2 to "A sustainable mix of habits and gradual challenges.",
        3 to "More challenging tasks once your foundation is in place. Still adapts if you're struggling.",
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (i in 1..3) {
            ModeCard(onClick = { onIntensity(i) }, border = if (i == intensity) P.c.accent else null, padding = 14.dp) {
                Text(Program.intensityLabel(i), style = MaterialTheme.typography.titleMedium, color = if (i == intensity) P.c.accent else P.c.text)
                Text(desc[i]!!, style = MaterialTheme.typography.bodySmall, color = P.c.text2)
            }
        }
    }
}

@Composable
private fun ProgramSetup(duration: Int, onDuration: (Int) -> Unit, intensity: Int, onIntensity: (Int) -> Unit, busy: Boolean, onStart: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Heading("Shape your programme", "You can change any of this later.")
        Spacer(Modifier.height(24.dp))
        ProgramOptions(duration, onDuration, intensity, onIntensity)
        Spacer(Modifier.height(22.dp))
        ModeCard {
            Label("How it works")
            Spacer(Modifier.height(8.dp))
            Bullet("Foundation — basic healthy habits and emotional stability first.")
            Bullet("Transformation — gradually developing your chosen characteristics.")
            Bullet("Maintenance — sustaining what you've built without burnout.")
            Bullet("Daily check-ins let MODE ease off when you're struggling and step up when you're thriving.")
        }
        Spacer(Modifier.height(28.dp))
        PrimaryButton(if (busy) "Building your routine…" else "Begin my programme", Modifier.fillMaxWidth(), enabled = !busy, onClick = onStart)
    }
}
