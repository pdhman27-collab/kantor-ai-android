package com.muse.kantorai.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muse.kantorai.data.ChatMessage
import com.muse.kantorai.data.SeedData
import com.muse.kantorai.ui.KantorViewModel
import com.muse.kantorai.ui.theme.BrandTealDark
import com.muse.kantorai.ui.theme.CardSurface
import com.muse.kantorai.ui.theme.Gold
import com.muse.kantorai.ui.theme.GoldBorder
import com.muse.kantorai.ui.theme.GoldLight
import com.muse.kantorai.ui.theme.KantorBackground
import com.muse.kantorai.ui.theme.OnDark
import com.muse.kantorai.ui.theme.OnDarkMuted

/** Obrolan Kantor: perintah pemilik diklasifikasi Director, hasil kerja muncul di chat. */
@Composable
fun ChatScreen(vm: KantorViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.size - 1)
        }
    }

    KantorBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                "Obrolan Kantor",
                style = MaterialTheme.typography.headlineSmall,
                color = OnDark,
                modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp)
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.messages) { message ->
                    MessageBubble(message)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "Buatkan kampanye serum niacinamide",
                    "Posting sekarang",
                    "Halo"
                ).forEach { suggestion ->
                    SuggestionChip(
                        onClick = { vm.sendMessage(suggestion) },
                        label = { Text(suggestion) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = CardSurface,
                            labelColor = OnDark
                        ),
                        border = androidx.compose.foundation.BorderStroke(1.dp, GoldBorder)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Tulis perintah...") },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = OnDark,
                        unfocusedTextColor = OnDark,
                        focusedPlaceholderColor = OnDarkMuted,
                        unfocusedPlaceholderColor = OnDarkMuted,
                        focusedContainerColor = CardSurface,
                        unfocusedContainerColor = CardSurface,
                        focusedBorderColor = Gold,
                        unfocusedBorderColor = Color(0xFF4A6076),
                        cursorColor = Gold
                    )
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    onClick = {
                        vm.sendMessage(text)
                        text = ""
                    },
                    enabled = text.isNotBlank(),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Gold,
                        contentColor = Color(0xFF241A05),
                        disabledContainerColor = Color(0xFF3A4A5E),
                        disabledContentColor = Color(0xFF8FA3B8)
                    )
                ) {
                    Icon(Icons.Filled.Send, contentDescription = "Kirim")
                }
            }
        }
    }
}

@Composable
fun MessageBubble(message: ChatMessage) {
    if (message.isSystem) {
        Text(
            message.text,
            style = MaterialTheme.typography.bodySmall,
            color = OnDarkMuted,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        )
        return
    }
    val isOwner = message.senderId == SeedData.OWNER_ID
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isOwner) Arrangement.End else Arrangement.Start
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isOwner) BrandTealDark else CardSurface
            ),
            modifier = Modifier.fillMaxWidth(0.85f)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!isOwner) {
                    Text(
                        message.senderName,
                        style = MaterialTheme.typography.labelLarge,
                        color = GoldLight
                    )
                }
                Text(
                    annotatedWithMentions(message.text, GoldLight),
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnDark
                )
            }
        }
    }
}

/** Tebalkan dan warnai @Nama di dalam teks pesan. */
fun annotatedWithMentions(text: String, mentionColor: Color): AnnotatedString {
    val regex = Regex("@(Ara|Bimo|Citra|Damar|Elara|Faris|Galih|Muse)")
    return buildAnnotatedString {
        var last = 0
        for (match in regex.findAll(text)) {
            if (match.range.first > last) {
                append(text.substring(last, match.range.first))
            }
            withStyle(SpanStyle(color = mentionColor, fontWeight = FontWeight.Bold)) {
                append(match.value)
            }
            last = match.range.last + 1
        }
        if (last < text.length) {
            append(text.substring(last))
        }
    }
}
