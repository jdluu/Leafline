package com.jdluu.leafline.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.jdluu.leafline.theme.leaflineEnterTransition
import com.jdluu.leafline.theme.leaflineExitTransition
import com.jdluu.leafline.theme.rememberReduceMotion

/**
 * A settings section whose form opens under its summary row. Opening it scrolls the whole
 * section into view once the form has finished growing; near the bottom of the screen the
 * form would otherwise open out of sight. A section restored open after rotation stays put.
 */
@Composable
internal fun ExpandableSettingsSection(
    expanded: Boolean,
    header: @Composable ColumnScope.(toggle: () -> Unit) -> Unit,
    onExpandedChange: (Boolean) -> Unit,
    form: @Composable () -> Unit
) {
    val reduceMotion = rememberReduceMotion()
    val requester = remember { BringIntoViewRequester() }
    var revealPending by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth().bringIntoViewRequester(requester)) {
        header {
            val opening = !expanded
            revealPending = opening
            onExpandedChange(opening)
        }
        AnimatedVisibility(
            visible = expanded,
            enter = leaflineEnterTransition(reduceMotion),
            exit = leaflineExitTransition(reduceMotion)
        ) {
            val settled = transition.currentState == EnterExitState.Visible &&
                transition.targetState == EnterExitState.Visible
            LaunchedEffect(settled) {
                if (settled && revealPending) {
                    revealPending = false
                    requester.bringIntoView()
                }
            }
            form()
        }
    }
}
