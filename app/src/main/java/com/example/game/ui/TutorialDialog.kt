package com.example.game.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.example.game.model.toColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.game.model.EnemyType
import com.example.game.model.TowerType

@Composable
fun TutorialDialog(
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
            border = BorderStroke(1.dp, Brush.linearGradient(listOf(Color(0xFF00E5FF), Color(0xFFD500F9)))),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .testTag("tutorial_dialog_root")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 12.dp)
                ) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = "Tactical Manual Icon",
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "TACTICAL MANUAL",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFF1F5F9),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }

                Divider(color = Color(0xFF1E293B))

                // Scroll content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Quick guide section
                    ManualSectionCard(title = "OBJECTIVE", headerColor = Color(0xFF00E676)) {
                        Text(
                            text = "Survive incoming waves of alien invaders! Tap empty sectors along the grid to deploy defensive turrets. Slaying enemies yields cosmic gold. Upgrades level up turrets to withstand intense higher waves.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF94A3B8),
                            lineHeight = 20.sp
                        )
                    }

                    // Towers section
                    ManualSectionCard(title = "COMBAT TOWERS", headerColor = Color(0xFF00E5FF)) {
                        TowerType.values().forEach { t ->
                            TowerDetailRow(t = t)
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }

                    // Enemies section
                    ManualSectionCard(title = "THREAT PROFILES", headerColor = Color(0xFFFF1744)) {
                        EnemyType.values().forEach { e ->
                            EnemyDetailRow(e = e)
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }

                    // Tips section
                    ManualSectionCard(title = "SURVIVAL INTEL", headerColor = Color(0xFFFFD700)) {
                        BulletPoint("Double speed toggle allows fast-forwarding the simulated waves.")
                        BulletPoint("Place Cryorail cryo engines at strategic corners to maximize local crowd control.")
                        BulletPoint("Selling upgraded towers recovers half of the total level-weighted gold investment.")
                        BulletPoint("Plasma Artillery explodes on impact. Excellent against thick packs of runners or heavy brutes!")
                    }
                }

                Divider(color = Color(0xFF1E293B), modifier = Modifier.padding(bottom = 12.dp))

                // Close Button
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("tutorial_close_btn"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1E293B),
                        contentColor = Color(0xFFE2E8F0)
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("DISMISS DATA", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ManualSectionCard(
    title: String,
    headerColor: Color,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                fontSize = 12.sp,
                color = headerColor,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            content()
        }
    }
}

@Composable
fun BulletPoint(text: String) {
    Row(
        modifier = Modifier.padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("•", color = Color(0xFFFFD700), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(text, color = Color(0xFF94A3B8), fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
fun TowerDetailRow(t: TowerType) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0F172A))
            .border(0.5.dp, t.colorHex.toColor().copy(alpha = 0.3f), RoundedCornerShape(8.dp))
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Colored indicator
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(t.colorHex.toColor())
        )

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(t.title, color = Color(0xFFF1F5F9), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("${t.baseCost}G", color = Color(0xFFFFD700), fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Text(t.description, color = Color(0xFF64748B), fontSize = 11.sp, lineHeight = 14.sp)

            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Dmg: ${t.baseDamage.toInt()}", color = Color(0xFF94A3B8), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Text("Rng: ${t.baseRange}c", color = Color(0xFF94A3B8), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Text("Delay: ${t.baseFireDelayMs}ms", color = Color(0xFF94A3B8), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
fun EnemyDetailRow(e: EnemyType) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0F172A))
            .border(0.5.dp, e.baseColorHex.toColor().copy(alpha = 0.3f), RoundedCornerShape(8.dp))
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Colored indicator
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(e.baseColorHex.toColor())
        )

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(e.title, color = Color(0xFFF1F5F9), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("+${e.goldReward}G", color = Color(0xFFFFD700), fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Health: ${e.maxHealth.toInt()}", color = Color(0xFF94A3B8), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Text("Spd: ${e.speed}", color = Color(0xFF94A3B8), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Text("Weight: ${e.valueWeight}", color = Color(0xFFEF4444), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}
