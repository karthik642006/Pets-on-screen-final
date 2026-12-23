package com.petsonscreen.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** Shared accessible controls. Explicit colors/borders remain available for dark surfaces. */
@Composable
fun PetButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(12.dp),
    colors: ButtonColors = ButtonDefaults.buttonColors(
        containerColor = PetColors.ObsidianInk,
        contentColor = Color.White,
        disabledContainerColor = PetColors.DisabledSurface,
        disabledContentColor = PetColors.SecondaryMuted
    ),
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    Button(
        onClick = onClick, modifier = modifier.heightIn(min = 52.dp),
        enabled = enabled, shape = shape, colors = colors,
        contentPadding = contentPadding, content = content
    )
}

@Composable
fun PetOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(12.dp),
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(
        containerColor = PetColors.CardSurface,
        contentColor = PetColors.ObsidianInk,
        disabledContentColor = PetColors.SecondaryMuted
    ),
    border: BorderStroke = BorderStroke(1.5.dp, if (enabled) PetColors.ControlBorder else PetColors.HairlineBorder),
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.heightIn(min = 52.dp),
        enabled = enabled, shape = shape, colors = colors, border = border,
        contentPadding = contentPadding, content = content
    )
}

@Composable
fun PetTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    content: @Composable RowScope.() -> Unit
) {
    TextButton(
        onClick = onClick, modifier = modifier.heightIn(min = 48.dp),
        contentPadding = contentPadding, content = content
    )
}
