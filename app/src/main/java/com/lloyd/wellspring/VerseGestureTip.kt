package com.lloyd.wellspring

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun VerseGestureTip(viewModel: VerseSearchViewModel) {
    val hasSeenTip by viewModel.hasSeenVerseGestureTip.collectAsState()
    if (hasSeenTip) return

    val animation = rememberInfiniteTransition(label = "Verse gestures")
    val pressScale by animation.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(keyframes {
            durationMillis = 3600
            1f at 250
            0.72f at 400
            0.72f at 1150
            1f at 1350
        }),
        label = "Long press"
    )
    val swipeOffset by animation.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(keyframes {
            durationMillis = 3600
            val left = -1f
            0f at 1500
            1f at 1750
            left at 2200
            left at 2400
            1f at 2850
            0f at 3100
        }),
        label = "Swipe left and right"
    )

    AlertDialog(
        onDismissRequest = viewModel::markVerseGestureTipSeen,
        title = { Text(stringResource(R.string.verse_gesture_tip_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                GestureTipRow(
                    text = stringResource(R.string.verse_gesture_tip_hold),
                    iconModifier = Modifier.graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    }
                )
                GestureTipRow(
                    text = stringResource(R.string.verse_gesture_tip_swipe),
                    iconModifier = Modifier.graphicsLayer {
                        translationX = 12.dp.toPx() * swipeOffset
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = viewModel::markVerseGestureTipSeen) {
                Text(stringResource(R.string.verse_gesture_tip_dismiss))
            }
        }
    )
}

@Composable
private fun GestureTipRow(text: String, iconModifier: Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ) {
            Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.TouchApp,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp).then(iconModifier)
                )
            }
        }
        Text(text)
    }
}
