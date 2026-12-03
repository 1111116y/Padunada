package com.padunada.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padunada.app.model.AudienceNotification
import com.padunada.app.model.NotificationKind
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.OrangeSoftTint
import com.padunada.app.ui.theme.StatusCancelledFg
import com.padunada.app.ui.theme.StatusClarificationFg
import com.padunada.app.ui.theme.SubtleOutline
import com.padunada.app.ui.theme.VibrantOrange

/**
 * Tombol lonceng di kanan atas Jelajah dengan jumlah notifikasi belum dibaca. Diketuk, muncul kotak
 * notifikasi (perubahan jadwal, konser ditunda/dibatalkan, pesanan dibatalkan); semua ditandai sudah dibaca.
 */
@Composable
fun NotificationBell(
    notifications: List<AudienceNotification>,
    accountId: String?,
    onMarkRead: () -> Unit,
    onOpen: (AudienceNotification) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    // Notifikasi yang belum dibaca saat kotak dibuka tetap disorot selama kotak terbuka.
    var highlighted by remember { mutableStateOf(emptySet<String>()) }
    val unread = notifications.count { accountId != null && accountId !in it.readBy }

    Box {
        Surface(
            shape = CircleShape,
            color = DeepTeal,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = "Buka notifikasi") {
                    highlighted = notifications.filter { accountId != null && accountId !in it.readBy }.map { it.id }.toSet()
                    open = true
                    onMarkRead()
                }
                .semantics {
                    contentDescription = if (unread > 0) "Notifikasi, $unread belum dibaca" else "Notifikasi"
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Notifications, contentDescription = null, tint = CreamBackground, modifier = Modifier.size(22.dp))
            }
        }
        if (unread > 0) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .widthIn(min = 18.dp)
                    .clip(CircleShape)
                    .background(VibrantOrange)
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    if (unread > 9) "9+" else "$unread",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = CardSurface,
            modifier = Modifier.width(320.dp)
        ) {
            Text(
                "Notifikasi",
                style = MaterialTheme.typography.titleMedium,
                color = DeepTeal,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            HorizontalDivider(color = SubtleOutline)
            if (notifications.isEmpty()) {
                Text(
                    "Belum ada notifikasi. Perubahan jadwal konser dan pembatalan pesanan akan muncul di sini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate,
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    notifications.forEachIndexed { i, n ->
                        NotificationItem(n, isNew = n.id in highlighted) {
                            open = false
                            onOpen(n)
                        }
                        if (i < notifications.lastIndex) HorizontalDivider(color = SubtleOutline)
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationItem(n: AudienceNotification, isNew: Boolean, onClick: () -> Unit) {
    val (icon, tint) = when (n.kind) {
        NotificationKind.SCHEDULE_CHANGED -> Icons.Rounded.Update to DeepTeal
        NotificationKind.CONCERT_POSTPONED -> Icons.Rounded.PauseCircle to StatusClarificationFg
        NotificationKind.CONCERT_CANCELLED -> Icons.Rounded.EventBusy to StatusCancelledFg
        NotificationKind.ORDER_CANCELLED -> Icons.Rounded.Cancel to StatusCancelledFg
    }
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isNew) OrangeSoftTint else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(n.title, style = MaterialTheme.typography.titleSmall, color = DeepTeal)
            Spacer(modifier = Modifier.size(2.dp))
            Text(n.body, style = MaterialTheme.typography.bodySmall, color = CharcoalText)
            Spacer(modifier = Modifier.size(4.dp))
            Text(n.createdAtLabel, style = MaterialTheme.typography.labelSmall, color = MutedSlate)
        }
        if (isNew) {
            Box(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(VibrantOrange)
            )
        }
    }
}
