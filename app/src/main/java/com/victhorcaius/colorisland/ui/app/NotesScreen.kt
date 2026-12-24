/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.R

private class Note(val icon: ImageVector, val title: Int, val text: Int)

private val Notes = listOf(
    Note(Icons.Rounded.DeleteOutline, R.string.note_uninstall_title, R.string.note_uninstall),
    Note(Icons.Rounded.AccountBalance, R.string.note_bank_title, R.string.note_bank)
)

/** What to know about the app, once, right after the setup. */
@Composable
internal fun NotesScreen(onDone: () -> Unit) {
    val c = LocalAppColors.current
    val lens = rememberLensSource()
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().lensSource(lens).verticalScroll(rememberScrollState())
                .statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 8.dp, start = 4.dp)) {
                Text(stringResource(R.string.notes_title), style = AppType.title, color = c.ink)
                Text(
                    stringResource(R.string.notes_intro), style = AppType.body, color = c.inkSoft,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            Notes.forEach { note ->
                GlassPane(Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
                    Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                        RowIcon(note.icon)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(stringResource(note.title), style = AppType.section, color = c.ink)
                            Text(stringResource(note.text), style = AppType.body, color = c.inkSoft)
                        }
                    }
                }
            }
            Spacer(Modifier.height(96.dp))
        }
        LensPane(
            lens, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp)
                .widthIn(max = 560.dp).fillMaxWidth(), radius = 30.dp
        ) { GlassButton(stringResource(R.string.notes_done), onDone, Modifier.fillMaxWidth().padding(7.dp), strong = true) }
    }
}

/** The same thing in small at the end of the first tab; it leads to where the button is. */
@Composable
internal fun UninstallNote(onOpen: () -> Unit) {
    val c = LocalAppColors.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Rounded.Info, null, Modifier.size(18.dp), c.inkSoft)
        Text(stringResource(R.string.note_uninstall), style = AppType.note, color = c.inkSoft, modifier = Modifier.weight(1f))
    }
}
