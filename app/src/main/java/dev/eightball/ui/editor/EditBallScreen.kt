package dev.eightball.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.eightball.appViewModel
import dev.eightball.data.Ball
import dev.eightball.data.textColorOn
import dev.eightball.ui.components.BallPreview

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditBallScreen(onBack: () -> Unit, onSaved: () -> Unit) {
    val vm = appViewModel { container, savedState -> EditBallViewModel(container, savedState) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var confirmDiscard by remember { mutableStateOf(false) }
    val leave = { if (vm.hasChanges) confirmDiscard = true else onBack() }
    BackHandler(enabled = vm.hasChanges) { confirmDiscard = true }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text(if (vm.isNew) "This ball won't be saved." else "Your edits to this ball won't be saved.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onBack()
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } },
        )
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(if (vm.isNew) "New ball" else "Edit ball") },
                navigationIcon = {
                    IconButton(onClick = leave) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close")
                    }
                },
                actions = {
                    Button(
                        onClick = { vm.save(onSaved) },
                        enabled = vm.canSave,
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text("Save") }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        if (!vm.loaded) return@Scaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // A close-up of an oversized ball, as on the main screen, so the answer is legible.
            BallPreview(
                prismColor = vm.prismColor,
                liquidColor = vm.liquidColor,
                textColor = textColorOn(vm.prismColor),
                text = vm.previewText,
                zoom = 1.7f,
                billiard = vm.billiard,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
            )

            OutlinedTextField(
                value = vm.name,
                onValueChange = { vm.name = it.take(Ball.MAX_NAME_LENGTH) },
                label = { Text("Name") },
                placeholder = { Text("Untitled ball") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )

            EditorCard("Ball", "Rack 'em up and pick one") {
                BilliardRack(vm.billiard, onSelect = { vm.billiard = it })
            }

            EditorCard("Prism", "The floating die that shows the answer") {
                ColorPicker("Prism", PrismColors, vm.prismColor, onColorChange = { vm.prismColor = it }, shadeRange = 0.3f..1f)
            }

            EditorCard("Liquid", "Darker liquids hide the die until it reaches the window") {
                ColorPicker("Liquid", LiquidColors, vm.liquidColor, onColorChange = { vm.liquidColor = it }, shadeRange = 0.03f..0.45f)
            }

            AnswersCard(vm)

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AnswersCard(vm: EditBallViewModel) {
    EditorCard(
        title = "Answers · ${vm.answers.size}/${Ball.MAX_ANSWERS}",
        subtitle = "The die has 20 faces. With fewer answers, they repeat around it.",
        action = { AnswerPresetsButton(onPick = vm::useAnswers) },
    ) {
        // One requester per row; rows are positional, so a freshly inserted row reuses its slot's.
        val requesters = remember { mutableListOf<FocusRequester>() }
        while (requesters.size < vm.answers.size) requesters += FocusRequester()
        var focusIndex by remember { mutableStateOf<Int?>(null) }
        LaunchedEffect(focusIndex) {
            val index = focusIndex ?: return@LaunchedEffect
            withFrameNanos { } // let the new row attach first
            requesters.getOrNull(index)?.requestFocus()
            focusIndex = null
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            vm.answers.forEachIndexed { index, answer ->
                val onEnter: () -> Unit = { vm.answerAfter(index)?.let { focusIndex = it } }
                OutlinedTextField(
                    value = answer,
                    onValueChange = { vm.setAnswer(index, it) },
                    placeholder = { Text("Answer ${index + 1}") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { onEnter() }),
                    trailingIcon = {
                        IconButton(onClick = { vm.removeAnswer(index) }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Remove answer ${index + 1}")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(requesters[index])
                        .onFocusChanged { if (it.isFocused) vm.previewIndex = index }
                        // A hardware Enter key does the same as the keyboard's action key.
                        .onPreviewKeyEvent {
                            val enter = it.key == Key.Enter || it.key == Key.NumPadEnter
                            if (enter && it.type == KeyEventType.KeyDown) onEnter()
                            enter
                        },
                )
            }
            if (vm.answers.size < Ball.MAX_ANSWERS) {
                OutlinedButton(onClick = { vm.addAnswer()?.let { focusIndex = it } }) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Add answer")
                }
            }
        }
    }
}

@Composable
private fun AnswerPresetsButton(onPick: (List<String>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text("Presets")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            EditBallViewModel.AnswerPresets.forEach { (name, answers) ->
                DropdownMenuItem(
                    text = { Text("$name (${answers.size})") },
                    onClick = {
                        open = false
                        onPick(answers)
                    },
                )
            }
        }
    }
}

@Composable
private fun EditorCard(
    title: String,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                action?.invoke()
            }
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
            content()
        }
    }
}
