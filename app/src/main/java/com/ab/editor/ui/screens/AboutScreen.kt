package com.ab.editor.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ab.editor.R
import com.ab.editor.model.EsrganAvailability
import com.ab.editor.ui.components.AbEditorLogoBadge
import com.ab.editor.ui.components.HazratBrandFooter
import com.ab.editor.ui.components.StudioCard
import com.ab.editor.ui.theme.AbBackground
import com.ab.editor.ui.theme.AbCyan
import com.ab.editor.ui.theme.AbSuccess
import com.ab.editor.ui.theme.AbTextSecondary
import com.ab.editor.ui.theme.AbWarning

@Composable
fun AboutScreen(
    esrganAvailability: EsrganAvailability,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AbBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("about_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = Color.White
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.about_title),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AbEditorLogoBadge(size = 86.dp)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.brand_footer),
                style = MaterialTheme.typography.labelLarge,
                color = AbCyan
            )
            Spacer(modifier = Modifier.height(22.dp))

            // Promises card
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Built for Creators",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    AboutInfoRow(
                        icon = Icons.Rounded.Security,
                        tint = AbSuccess,
                        title = "100% Free & Offline",
                        body = "No ads, no account login, no watermarks, no cloud uploads, and no paid API keys."
                    )
                    AboutInfoRow(
                        icon = Icons.Rounded.Bolt,
                        tint = AbCyan,
                        title = "Mode 1 — Fast HDR",
                        body = "Real-time GLSL Media3 shader with bilateral denoise, halo-free sharpening, dual local contrast, skin protection, warm highlights and teal shadows."
                    )
                    val aiTint = when (esrganAvailability) {
                        is EsrganAvailability.AvailableVulkan -> AbSuccess
                        is EsrganAvailability.AvailableCpuSlow -> AbWarning
                        is EsrganAvailability.Unavailable -> AbWarning
                    }
                    val aiStatusText = when (esrganAvailability) {
                        is EsrganAvailability.AvailableVulkan ->
                            "Ready (Vulkan GPU: ${esrganAvailability.deviceName})"
                        is EsrganAvailability.AvailableCpuSlow ->
                            "CPU Fallback Active (slower without Vulkan GPU)"
                        is EsrganAvailability.Unavailable ->
                            "${esrganAvailability.reason} — ${esrganAvailability.detail}"
                    }
                    AboutInfoRow(
                        icon = if (esrganAvailability is EsrganAvailability.AvailableVulkan) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.WarningAmber
                        },
                        tint = aiTint,
                        title = "Mode 2 — AI Ultra (Real-ESRGAN x4)",
                        body = aiStatusText
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = AbCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Architecture & Licenses",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                    Text(
                        text = "• Target ABI: arm64-v8a (64-bit native)\n• Video Engine: AndroidX Media3 (ExoPlayer, GlEffect, Transformer)\n• AI Engine: Tencent ncnn (BSD-3-Clause) with Vulkan compute\n• Model: Real-ESRGAN x4 (BSD-3-Clause, 128px tiled inference with 12px padding)\n• Storage: Zero broad storage permissions — uses Android Photo Picker & MediaStore",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AbTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
            HazratBrandFooter()
        }
    }
}

@Composable
private fun AboutInfoRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    body: String
) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = AbTextSecondary
            )
        }
    }
}
