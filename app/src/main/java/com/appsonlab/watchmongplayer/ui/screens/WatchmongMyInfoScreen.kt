package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.localizedStatus
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.appsonlab.watchmongplayer.BuildConfig
import com.appsonlab.watchmongplayer.ui.WatchmongUiState
import com.appsonlab.watchmongplayer.ui.theme.WmAccent
import com.appsonlab.watchmongplayer.ui.theme.WmGreen
import com.appsonlab.watchmongplayer.ui.theme.WmInk
import com.appsonlab.watchmongplayer.ui.theme.WmLine
import com.appsonlab.watchmongplayer.ui.theme.WmMuted
import com.appsonlab.watchmongplayer.ui.theme.WmSurface
import com.appsonlab.watchmongplayer.ui.theme.WmTeal

/**
 * Watchmong Account — My Info screen (visible ONLY to the signed-in user).
 * Shows the 8 personal sections (Profile, Premium, Points, Attendance, OTT Subscriptions,
 * OTT Parties, My Activity, Notifications) plus masked public Point Ranking (first 3 chars + "**", no admins).
 */
@Composable
fun WatchmongMyInfoScreen(
    state: WatchmongUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onLogin: (String, String) -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val base = BuildConfig.WATCHMONG_BASE_URL.trimEnd('/')
    var showLoginDialog by remember { mutableStateOf(false) }

    fun openExternal(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    LaunchedEffect(state.watchmongToken) {
        onRefresh()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MenuBackButton(onClick = onBack)
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(8.dp)) {
                    Text(appText(R.string.ui_refresh), color = WmInk, fontSize = 12.sp)
                }
            }
            Text(appText(R.string.ui_my_watchmong_account), color = WmInk, fontSize = 21.sp, fontWeight = FontWeight.Black)
            Text(appText(R.string.ui_your_personal_information_is_available_only_when_you), color = WmMuted, fontSize = 12.sp)
        }

        if (state.watchmongEmail.isNullOrBlank()) {
            item {
                MyInfoCard(appText(R.string.ui_sign_in_to_watchmong_2)) {
                    Text(
                        appText(R.string.ui_sign_in_to_your_watchmong_account_to_see),
                        color = WmMuted,
                        fontSize = 12.5.sp
                    )
                    Button(
                        onClick = { showLoginDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = WmAccent),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text(appText(R.string.ui_sign_in_to_watchmong), fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
                }
            }
        } else {
            item {
                MyInfoCard(appText(R.string.ui_signed_in_account)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(state.watchmongEmail, color = WmGreen, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = onLogout, shape = RoundedCornerShape(8.dp)) {
                            Text(appText(R.string.ui_sign_out), color = WmInk, fontSize = 11.5.sp)
                        }
                    }
                    if (state.isLoadingMyInfo) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = WmAccent)
                            Text(appText(R.string.ui_loading_your_account_from_watchmong_com), color = WmMuted, fontSize = 12.sp)
                        }
                    } else if (state.watchmongMyInfoError != null) {
                        Text(localizedStatus(state.watchmongMyInfoError), color = WmAccent, fontSize = 12.sp)
                        OutlinedButton(onClick = { openExternal("$base/mypage.php") }, shape = RoundedCornerShape(8.dp)) {
                            Text(appText(R.string.ui_view_my_account_on_watchmong_com), color = WmInk, fontSize = 12.sp)
                        }
                    }
                }
            }

            state.watchmongMyInfo?.let { info ->
                // 1. 프로필
                item {
                    MyInfoCard(appText(R.string.ui_1_profile)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!info.profile.avatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = info.profile.avatarUrl,
                                    contentDescription = info.profile.nickname,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(48.dp).clip(CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier.size(48.dp).clip(CircleShape).background(WmAccent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(info.profile.nickname.take(1).ifBlank { "W" }, color = androidx.compose.material3.MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Black, fontSize = 18.sp)
                                }
                            }
                            Column {
                                Text(info.profile.nickname.ifBlank { state.watchmongEmail }, color = WmInk, fontSize = 16.sp, fontWeight = FontWeight.Black)
                                Text(appText(R.string.ui_tier, info.profile.tier), color = if (info.premium.isPremium) WmAccent else WmMuted, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (info.profile.badges.isNotEmpty()) {
                            Text(appText(R.string.ui_badges, info.profile.badges.joinToString(" · ")), color = WmMuted, fontSize = 12.sp)
                        }
                    }
                }

                // 2. 프리미엄
                item {
                    MyInfoCard(appText(R.string.ui_2_premium)) {
                        if (info.premium.isPremium) {
                            Text(appText(R.string.ui_premium_active_expires_days_left, info.premium.expiresAt, info.premium.remainingDays), color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            if (info.premium.remainingDays in 0..7) {
                                Button(
                                    onClick = { openExternal("$base/premium.php") },
                                    colors = ButtonDefaults.buttonColors(containerColor = WmAccent),
                                    shape = RoundedCornerShape(8.dp)
                                ) { Text(appText(R.string.ui_expires_soon_renew_on_watchmong), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            }
                        } else {
                            Text(appText(R.string.ui_basic_membership), color = WmMuted, fontSize = 12.5.sp)
                        }
                    }
                }

                // 3. 포인트
                item {
                    MyInfoCard(appText(R.string.ui_3_points)) {
                        Text(appText(R.string.ui_points_d_p).format(info.points.balance), color = WmInk, fontSize = 15.sp, fontWeight = FontWeight.Black)
                        info.points.recentHistory.take(5).forEach { h ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("[${h.category}] ${h.description} (${h.date})", color = WmMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text("${if (h.delta >= 0) "+" else ""}${h.delta}P", color = WmTeal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // 4. 출석
                item {
                    MyInfoCard(appText(R.string.ui_4_check_in)) {
                        Text(
                            appText(R.string.ui_today_days_in_a_row_days_this_month, if (info.attendance.checkedInToday) appText(R.string.ui_complete) else appText(R.string.ui_incomplete), info.attendance.streakDays, info.attendance.monthCount, info.attendance.monthTotalDays),
                            color = WmInk,
                            fontSize = 13.sp
                        )
                    }
                }

                // 5. OTT 구독
                item {
                    MyInfoCard(appText(R.string.ui_5_streaming_subscriptions_monthly_total_d).format(info.totalMonthlyOttCostKrw)) {
                        if (info.ottSubscriptions.isEmpty()) {
                            Text(appText(R.string.ui_no_subscriptions_registered), color = WmMuted, fontSize = 12.sp)
                        } else {
                            info.ottSubscriptions.forEach { sub ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${sub.platform} · ${sub.planName}", color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Text(appText(R.string.ui_d_month).format(sub.monthlyCostKrw), color = WmAccent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(appText(R.string.ui_billed_on_day_of_each_month_next_payment, sub.billingDay, sub.nextBillingDate), color = WmMuted, fontSize = 11.5.sp)
                                }
                                HorizontalDivider(color = WmLine)
                            }
                        }
                    }
                }

                // 6. OTT 파티
                item {
                    MyInfoCard(appText(R.string.ui_6_streaming_parties)) {
                        if (info.ottParties.isEmpty()) {
                            Text(appText(R.string.ui_no_active_parties_or_listings), color = WmMuted, fontSize = 12.sp)
                        } else {
                            info.ottParties.forEach { p ->
                                Text(
                                    appText(R.string.ui_party_price, p.role, p.platform, "%,d".format(p.monthlyFeeKrw), p.status, p.recruitingSummary).trim(),
                                    color = WmInk,
                                    fontSize = 12.5.sp
                                )
                            }
                        }
                    }
                }

                // 7. 내 활동
                item {
                    MyInfoCard(appText(R.string.ui_7_my_activity)) {
                        Text(appText(R.string.ui_posts_comments, info.activity.postCount, info.activity.commentCount), color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        if (info.activity.myReviews.isNotEmpty()) {
                            Text(appText(R.string.ui_my_reviews), color = WmMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            info.activity.myReviews.take(5).forEach { r ->
                                Text("• ${r.title} ${r.rating} (${r.date})", color = WmInk, fontSize = 12.sp, modifier = Modifier.clickable { if (r.url.isNotBlank()) openExternal(r.url) })
                            }
                        }
                        if (info.activity.myPosts.isNotEmpty()) {
                            Text(appText(R.string.ui_my_posts), color = WmMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            info.activity.myPosts.take(5).forEach { post ->
                                Text("• ${post.title} (${post.date})", color = WmInk, fontSize = 12.sp, modifier = Modifier.clickable { if (post.url.isNotBlank()) openExternal(post.url) })
                            }
                        }
                    }
                }

                // 8. 알림
                item {
                    MyInfoCard(appText(R.string.ui_8_notifications)) {
                        Text(
                            appText(R.string.ui_unread_messages_unread_notifications_total, info.notifications.unreadMessages, info.notifications.unreadAlerts, info.notifications.totalUnread),
                            color = if (info.notifications.totalUnread > 0) WmAccent else WmInk,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Public masked point ranking (앞 3자 + ** 마스킹, 관리자 제외)
        if (state.pointRanking.isNotEmpty()) {
            item {
                MyInfoCard(appText(R.string.ui_points_leaderboard_anonymous_excludes_admins)) {
                    state.pointRanking.take(10).forEach { r ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(appText(R.string.ui_rank_with_name, r.rank, r.maskedNickname), color = WmInk, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            Text("%,d P".format(r.points), color = WmTeal, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showLoginDialog) {
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showLoginDialog = false },
            title = { Text(appText(R.string.ui_sign_in_to_watchmong), fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text(appText(R.string.ui_email_2)) }, singleLine = true)
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(appText(R.string.ui_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onLogin(email, password); showLoginDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = WmAccent)
                ) { Text(appText(R.string.ui_sign_in)) }
            },
            dismissButton = { TextButton(onClick = { showLoginDialog = false }) { Text(appText(R.string.ui_cancel)) } }
        )
    }
}

@Composable
private fun MyInfoCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(WmSurface)
            .border(1.dp, WmLine, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = WmInk, fontSize = 14.5.sp, fontWeight = FontWeight.Black)
        content()
    }
}
