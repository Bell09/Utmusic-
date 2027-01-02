package com.usic.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens

@Composable
fun NewPlaylistMiniDialog(
    name: String,
    onNameChange: (String) -> Unit,
    accent: Color,
    onCreate: () -> Unit,
    onDismiss: () -> Unit,
    description: String? = null,
    onDescriptionChange: ((String) -> Unit)? = null,
    nameTestTag: String = "new_playlist_name_input",
    confirmTestTag: String = "new_playlist_confirm_button",
) {
    val tokens = LocalUsicTokens.current
    val glassFill = if (tokens.isLight) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.26f)
    val glassBorder = if (tokens.isLight) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.20f)
    val fieldFill = if (tokens.isLight) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.07f)
    val fieldBorder = if (tokens.isLight) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.16f)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.82f)
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(glassFill)
                .border(1.dp, glassBorder, RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("new_playlist_mini_dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "New playlist",
                color = tokens.textHeading,
                fontFamily = LocalAlloFontFamily.current,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(fieldFill)
                    .border(0.85.dp, fieldBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (name.isEmpty()) {
                    Text(
                        text = "Playlist name",
                        color = tokens.textMuted.copy(alpha = 0.80f),
                        fontSize = 13.5.sp,
                    )
                }
                BasicTextField(
                    value = name,
                    onValueChange = onNameChange,
                    singleLine = true,
                    cursorBrush = SolidColor(accent),
                    textStyle = TextStyle(
                        color = tokens.text,
                        fontFamily = LocalAlloFontFamily.current,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    keyboardOptions = KeyboardOptions(
                        imeAction = if (onDescriptionChange != null) ImeAction.Next else ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (name.trim().isNotEmpty()) onCreate()
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(nameTestTag),
                )
            }

            if (description != null && onDescriptionChange != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(fieldFill)
                        .border(0.85.dp, fieldBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (description.isEmpty()) {
                        Text(
                            text = "Description (optional)",
                            color = tokens.textMuted.copy(alpha = 0.72f),
                            fontSize = 12.5.sp,
                        )
                    }
                    BasicTextField(
                        value = description,
                        onValueChange = onDescriptionChange,
                        singleLine = true,
                        cursorBrush = SolidColor(accent),
                        textStyle = TextStyle(
                            color = tokens.text,
                            fontFamily = LocalAlloFontFamily.current,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (name.trim().isNotEmpty()) onCreate()
                            },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Cancel",
                        color = tokens.textMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.22f))
                        .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                        .clickable(enabled = name.trim().isNotEmpty(), onClick = onCreate)
                        .padding(horizontal = 16.dp)
                        .testTag(confirmTestTag),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Create",
                        color = if (name.trim().isNotEmpty()) accent else tokens.textMuted.copy(alpha = 0.55f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
