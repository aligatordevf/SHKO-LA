package com.example.netschooldiary.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.netschooldiary.ui.components.FaIcons
import com.example.netschooldiary.ui.components.WhiteCard
import com.example.netschooldiary.ui.theme.AppColors
import com.example.netschooldiary.ui.theme.AppText
import com.example.netschooldiary.web.ServerEndpoint
import com.example.netschooldiary.web.SgoAuth
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.window.WindowBottomSheet
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    selectedUrl: String,
    errorMessage: String?,
    onUrlChange: (String) -> Unit,
    onGosuslugiLogin: () -> Unit,
) {
    var showServerPicker by remember { mutableStateOf(false) }
    var servers by remember { mutableStateOf<List<ServerEndpoint>>(emptyList()) }
    var loadingServers by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        TextButton(
            onClick = {
                showServerPicker = true
                if (servers.isEmpty() && !loadingServers) {
                    loadingServers = true
                    scope.launch {
                        servers = runCatching { SgoAuth.fetchServers() }.getOrDefault(emptyList())
                        loadingServers = false
                    }
                }
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .defaultMinSize(minHeight = 48.dp)
                .testTag("server_picker_button"),
        ) {
            Text(
                text = selectedUrl.removePrefix("https://").removePrefix("http://"),
                fontSize = 12.sp,
                color = AppColors.TextMuted,
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(bottom = 12.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.school_emblem),
                contentDescription = "Эмблема гимназии №79",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(width = 76.dp, height = 64.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Электронный дневник",
                fontSize = 18.sp,
                fontWeight = FontWeight.Normal,
                color = AppColors.TextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append("ШКО-ЛА для гимназии ")
                    }
                    withStyle(SpanStyle(fontWeight = FontWeight.Normal)) {
                        append("№79")
                    }
                },
                fontSize = 18.sp,
                color = AppColors.TextPrimary,
            )

            if (!errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AppColors.Grade2Bg, SquircleShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = errorMessage,
                        fontSize = 13.sp,
                        color = AppColors.Grade2Fg,
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            Button(
                onClick = onGosuslugiLogin,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("login_gosuslugi_button"),
                minHeight = 58.dp,
                cornerRadius = 20.dp,
                colors = ButtonDefaults.buttonColorsPrimary(
                    color = AppColors.Ink,
                    contentColor = AppColors.OnInk,
                ),
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Normal)) {
                                append("Войти через ")
                            }
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                append("Госуслуги")
                            }
                        },
                        fontSize = 17.sp,
                        color = AppColors.OnInk,
                    )
                    Spacer(Modifier.size(10.dp))
                    Icon(
                        imageVector = FaIcons.ArrowRight,
                        contentDescription = "Войти",
                        tint = AppColors.OnInk,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }

    var customUrl by remember(selectedUrl, showServerPicker) { mutableStateOf(selectedUrl) }
    val serverSheetBg = if (AppColors.IsDark) {
        if (AppColors.Background == androidx.compose.ui.graphics.Color.Black) androidx.compose.ui.graphics.Color(0xFF0C0D11)
        else androidx.compose.ui.graphics.Color(0xFF181920)
    } else {
        androidx.compose.ui.graphics.Color(0xFFFFFFFF)
    }
    WindowBottomSheet(
        show = showServerPicker,
        onDismissRequest = { showServerPicker = false },
        backgroundColor = serverSheetBg,
        enableWindowDim = true,
        cornerRadius = 28.dp,
        showDragHandle = true,
        materialStroke = false,
        defaultWindowInsetsPadding = false,
        insideMargin = DpSize(0.dp, 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Сервер «Сетевого города»", style = AppText.LessonTitle)
            OutlinedTextField(
                value = customUrl,
                onValueChange = { customUrl = it },
                label = { Text("Адрес СГО") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = AppColors.TextPrimary,
                    unfocusedTextColor = AppColors.TextPrimary,
                    focusedBorderColor = AppColors.Accent,
                    unfocusedBorderColor = AppColors.Divider,
                    focusedLabelColor = AppColors.Accent,
                    unfocusedLabelColor = AppColors.TextSecondary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("server_url_input"),
            )
            Button(
                onClick = {
                    onUrlChange(customUrl.trim().trimEnd('/'))
                    showServerPicker = false
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_server_button"),
                cornerRadius = 16.dp,
                colors = ButtonDefaults.buttonColorsPrimary(
                    color = AppColors.Accent,
                    contentColor = AppColors.OnAccent,
                ),
            ) {
                Text("Сохранить адрес", fontWeight = FontWeight.SemiBold, color = AppColors.OnAccent)
            }
            if (loadingServers) {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AppColors.Accent)
                }
            } else if (servers.isNotEmpty()) {
                LazyColumn(
                    Modifier.height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(servers) { s ->
                        WhiteCard(
                            padding = PaddingValues(16.dp),
                            spacing = 4.dp,
                            onClick = {
                                onUrlChange(s.url)
                                showServerPicker = false
                            },
                        ) {
                            Text(s.name, style = AppText.ItemTitle)
                            Text(s.url, style = AppText.Date)
                        }
                    }
                }
            }
        }
    }
}
