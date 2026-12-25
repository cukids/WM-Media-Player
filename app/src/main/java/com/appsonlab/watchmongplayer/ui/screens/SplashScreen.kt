package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.appText
import com.appsonlab.watchmongplayer.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appsonlab.watchmongplayer.ui.components.WatchmongLogo
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(850L)
        onFinished()
    }
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0B0C0F)).navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WatchmongLogo(size = 112.dp)
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.app_name), color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(4.dp))
        Text(appText(R.string.ui_my_videos_my_library), color = Color(0xFF8B929C), fontSize = 12.5.sp)
        Spacer(Modifier.height(18.dp))
        LinearProgressIndicator(
            modifier = Modifier.width(148.dp).height(4.dp).clip(RoundedCornerShape(99.dp)),
            color = Color.White,
            trackColor = Color(0xFF26292F)
        )
        Spacer(Modifier.height(20.dp))
        Text("© 2026 appsonlab", color = Color(0xFF6F7680), fontSize = 11.5.sp)
    }
}
