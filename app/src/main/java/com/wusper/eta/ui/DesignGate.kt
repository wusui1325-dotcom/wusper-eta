package com.wusper.eta.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.wusper.eta.R
import com.wusper.eta.data.DesignStyle
import com.wusper.eta.data.UiPrefs

/** Holds a pending Liquid Glass confirmation across Settings / Onboarding. */
object DesignGate {
    var pendingLiquidGlass by mutableStateOf(false)

    fun request(context: Context, style: DesignStyle) {
        if (style == DesignStyle.LiquidGlass && Ink.designStyle != DesignStyle.LiquidGlass) {
            pendingLiquidGlass = true
            return
        }
        UiPrefs.setDesignStyle(context, style)
        pendingLiquidGlass = false
    }

    fun confirm(context: Context) {
        UiPrefs.setDesignStyle(context, DesignStyle.LiquidGlass)
        pendingLiquidGlass = false
    }

    fun cancel() {
        pendingLiquidGlass = false
    }
}

@Composable
fun LiquidGlassConfirmDialog(context: Context) {
    if (!DesignGate.pendingLiquidGlass) return
    val shape = RoundedCornerShape(20.dp)
    AlertDialog(
        onDismissRequest = { DesignGate.cancel() },
        properties = DialogProperties(dismissOnClickOutside = false),
        title = {
            BasicText(
                stringResource(R.string.liquid_glass_confirm_title),
                style = TextStyle(color = Ink.black, fontSize = 20.sp, fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(Color(0xFFFFF1F0))
                    .border(2.dp, Color(0xFFD4380D), shape)
                    .padding(14.dp),
            ) {
                BasicText(
                    stringResource(R.string.liquid_glass_warning),
                    style = TextStyle(
                        color = Color(0xFF820014),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 24.sp,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { DesignGate.confirm(context) }) {
                BasicText(
                    stringResource(R.string.liquid_glass_confirm),
                    style = TextStyle(color = Color(0xFFD4380D), fontWeight = FontWeight.Bold, fontSize = 16.sp),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { DesignGate.cancel() }) {
                BasicText(
                    stringResource(R.string.liquid_glass_cancel),
                    style = TextStyle(color = Ink.black, fontSize = 16.sp),
                )
            }
        },
    )
}
