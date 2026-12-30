package com.example.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.chat.ChatMessageType
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeIconKind
import com.example.ui.profile.ProfilePalette

@Composable
internal fun ModuleAttachmentDialog(
    palette: ProfilePalette,
    onDismiss: () -> Unit,
    onSendModule: (ChatMessageType, String, String) -> Unit
) {
    var selectedType by remember { mutableStateOf<ChatMessageType?>(null) }
    var cardTitle by remember { mutableStateOf("") }
    var cardSubtitle by remember { mutableStateOf("") }

    val modules = listOf(
        ChatMessageType.NOTE,
        ChatMessageType.SCHEDULE,
        ChatMessageType.LECTURE,
        ChatMessageType.LIBRARY,
        ChatMessageType.FOCUS_INVITE
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.border)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val active = selectedType
                if (active == null) {
                    Text(
                        text = "Modul yuborish",
                        color = palette.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    modules.forEach { mod ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.cardMuted,
                            border = BorderStroke(1.dp, mod.accentColor.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedType = mod
                                    cardTitle = when (mod) {
                                        ChatMessageType.FOCUS_INVITE -> "Focus sessiya"
                                        else -> ""
                                    }
                                    cardSubtitle = when (mod) {
                                        ChatMessageType.FOCUS_INVITE -> "50 daq · Pomodoro"
                                        else -> ""
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(mod.accentColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    EmeAnimatedIcon(kind = iconForModule(mod), tint = mod.accentColor, size = 18.dp)
                                }
                                Text(
                                    text = mod.labelUz,
                                    color = palette.textPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                EmeAnimatedIcon(kind = EmeIconKind.CHEVRON_RIGHT, tint = palette.textTertiary, size = 16.dp)
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(active.accentColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            EmeAnimatedIcon(kind = iconForModule(active), tint = active.accentColor, size = 16.dp)
                        }
                        Text(active.labelUz, color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(
                        value = cardTitle,
                        onValueChange = { cardTitle = it.take(60) },
                        label = { Text("Nomi") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cardSubtitle,
                        onValueChange = { cardSubtitle = it.take(100) },
                        label = { Text("Qisqacha") },
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { selectedType = null },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Orqaga", color = palette.textSecondary)
                        }
                        Button(
                            onClick = { onSendModule(active, cardTitle, cardSubtitle) },
                            enabled = cardTitle.trim().isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = active.accentColor, contentColor = Color.White),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Yuborish", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
