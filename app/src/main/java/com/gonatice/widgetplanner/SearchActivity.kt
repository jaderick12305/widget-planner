package com.gonatice.widgetplanner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.gonatice.widgetplanner.ui.theme.WidgetPlannerTheme

/** Floating search box opened from the search widget. Enter uses the button that opened it. */
class SearchActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = intent.getStringExtra(EXTRA_TARGET) ?: TARGET_GOOGLE
        setContent {
            WidgetPlannerTheme {
                var query by rememberSaveable { mutableStateOf("") }
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

                fun go(t: String) {
                    if (t == TARGET_CLAUDE) Launch.claude(this, query) else Launch.google(this, query)
                    finish()
                }

                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { finish() }
                        .imePadding()
                        .padding(16.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Card(
                        Modifier
                            .padding(top = 48.dp)
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                if (target == TARGET_CLAUDE) "Ask Claude" else "Search Google",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                placeholder = { Text(if (target == TARGET_CLAUDE) "Type a question…" else "Search the web…") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { go(target) }),
                                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (target == TARGET_CLAUDE) {
                                    Button(onClick = { go(TARGET_CLAUDE) }) { Text("Ask Claude") }
                                    FilledTonalButton(onClick = { go(TARGET_GOOGLE) }) { Text("Google") }
                                } else {
                                    Button(onClick = { go(TARGET_GOOGLE) }) { Text("Google") }
                                    FilledTonalButton(onClick = { go(TARGET_CLAUDE) }) { Text("Ask Claude") }
                                }
                                Box(Modifier.weight(1f))
                                TextButton(onClick = { finish() }) { Text("Close") }
                            }
                            Text(
                                if (target == TARGET_CLAUDE) "Leave it empty to just open the Claude app."
                                else "Leave it empty to just open Google.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_TARGET = "target"
        const val TARGET_GOOGLE = "google"
        const val TARGET_CLAUDE = "claude"
    }
}
