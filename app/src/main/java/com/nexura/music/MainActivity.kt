package com.nexura.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Night = Color(0xFF090A10)
private val Glass = Color(0x22FFFFFF)
private val Muted = Color(0xFFAAAAB8)
private val Accent = Color(0xFFFF4778)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                NexuraMusicApp()
            }
        }
    }
}

@Composable
private fun NexuraMusicApp() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Night)
    ) {
        Box(
            Modifier
                .size(280.dp)
                .align(Alignment.TopEnd)
                .blur(90.dp)
                .background(Brush.radialGradient(listOf(Color(0x885B35A8), Color.Transparent)))
        )
        Box(
            Modifier
                .size(240.dp)
                .align(Alignment.BottomStart)
                .blur(90.dp)
                .background(Brush.radialGradient(listOf(Color(0x886E1C48), Color.Transparent)))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("NEXURA", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Text("MUSIC", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 4.sp)
                }
                Surface(shape = CircleShape, color = Glass, modifier = Modifier.border(1.dp, Color(0x33FFFFFF), CircleShape)) {
                    Icon(Icons.Rounded.Headphones, contentDescription = "Nexura Music", tint = Color.White, modifier = Modifier.padding(12.dp))
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("Твоя музыка.
Твой ритм.", color = Color.White, fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.Bold)
            Text("Яндекс Музыка — в новом интерфейсе.", color = Muted, fontSize = 15.sp)

            Surface(
                modifier = Modifier.fillMaxWidth().height(190.dp).border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(28.dp)),
                shape = RoundedCornerShape(28.dp),
                color = Glass
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("ВАША МУЗЫКА", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Column {
                        Text("Подключим Яндекс ID", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text("Авторизация и синхронизация библиотеки появятся после настройки безопасного OAuth.", color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
            }

            Text("БЫСТРЫЙ ДОСТУП", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickTile("Поиск", Icons.Rounded.Search, Modifier.weight(1f))
                QuickTile("Моя музыка", Icons.Rounded.LibraryMusic, Modifier.weight(1f))
                QuickTile("Избранное", Icons.Rounded.Favorite, Modifier.weight(1f))
            }
            Spacer(Modifier.weight(1f))
            Text("ПРЕДВАРИТЕЛЬНЫЙ ЭКРАН · 0.1.0", color = Color(0xFF777785), fontSize = 10.sp, letterSpacing = 1.4.sp)
        }
    }
}

@Composable
private fun QuickTile(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .height(92.dp)
            .background(Glass, RoundedCornerShape(20.dp))
            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(20.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Icon(icon, contentDescription = title, tint = Color.White, modifier = Modifier.size(21.dp))
        Text(title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}
