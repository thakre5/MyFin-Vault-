package com.example.myfin.ui.onboarding.steps

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.SubcomposeAsyncImage
import com.example.myfin.ui.components.MyFinBrandHeader
import com.example.myfin.ui.onboarding.CountryCurrencyMapping
import com.example.myfin.ui.onboarding.components.MyFinTiltedCardsHero
import com.example.myfin.ui.theme.*
import java.io.File
import java.util.Locale

@Composable
fun OnboardingStep6VaultSealing(
    displayName: String,
    emailAddress: String,
    profileImageUri: String?,
    country: CountryCurrencyMapping,
    strategy: String,
    totalLiquidity: Double,
    totalCommitments: Double,
    @Suppress("UNUSED_PARAMETER") remainingSeconds: Int = 0,
    onGoBack: () -> Unit = {},
    onSealImmediately: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()

    // Allow users to go back to edit onboarding settings instead of accidentally sealing prematurely
    BackHandler(enabled = true) {
        onGoBack()
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulseTransition")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    val formattedLiquidity = remember(totalLiquidity) {
        String.format(Locale.US, "%,.2f", totalLiquidity)
    }
    val formattedCommitments = remember(totalCommitments) {
        String.format(Locale.US, "%,.2f", totalCommitments)
    }
    val compactCommitments = remember(totalCommitments) {
        String.format(Locale.US, "%,.0f", totalCommitments)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Primary100.copy(alpha = 0.75f),
                        Primary50.copy(alpha = 0.85f),
                        Neutral50,
                        CanvasLight
                    )
                )
            )
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val minScreenHeight = maxHeight

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .defaultMinSize(minHeight = minScreenHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Spacer(modifier = Modifier.heightIn(min = 60.dp))

                // Hero Cards with User's Real Balances
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 128.dp),
                    contentAlignment = Alignment.Center
                ) {
                    MyFinTiltedCardsHero(
                        currencySymbol = country.currencySymbol,
                        primaryCardLabel = "Total Net Balance",
                        primaryBalance = formattedLiquidity,
                        secondaryCardLabel = if (strategy == "3-VAULT") "Monthly AutoPay" else "Monthly Outflow",
                        secondaryBalance = formattedCommitments,
                        modifier = Modifier.graphicsLayer {
                            scaleX = 0.54f
                            scaleY = 0.54f
                        }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Ready to Seal Vault",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                        color = TextDark,
                        textAlign = TextAlign.Center,
                        letterSpacing = (-0.5).sp
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = "Review your setup before encrypting with Hardware Keystore",
                        fontSize = 12.sp,
                        color = TextMuted,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Ready to Seal Banner
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                        shape = RoundedCornerShape(22.dp),
                        color = Primary50,
                        border = BorderStroke(0.8.dp, Primary200)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Primary600.copy(alpha = pulseAlpha))
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Ready to seal & enter vault",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextDark
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Primary100
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = PrimaryTextOnSoft,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "READY TO SEAL",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryTextOnSoft,
                                        letterSpacing = 0.5.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Configuration Summary Cards
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 1. User & Currency Setup
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp),
                            shape = RoundedCornerShape(27.dp),
                            color = CardWhite,
                            border = BorderStroke(1.dp, BorderLight.copy(alpha = 0.9f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, top = 5.dp, bottom = 5.dp, end = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    val imageModel = remember(profileImageUri) {
                                        if (!profileImageUri.isNullOrBlank()) {
                                            File(profileImageUri).takeIf { it.exists() } ?: profileImageUri
                                        } else null
                                    }

                                    Surface(
                                        modifier = Modifier.size(32.dp),
                                        shape = CircleShape,
                                        color = Primary600
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (imageModel != null) {
                                                SubcomposeAsyncImage(
                                                    model = imageModel,
                                                    contentDescription = "Profile Picture",
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop,
                                                    error = {
                                                        Text(
                                                            text = displayName.take(1).uppercase().ifBlank { "V" },
                                                            fontWeight = FontWeight.Black,
                                                            fontSize = 14.sp,
                                                            color = contrastOnColor(Primary600)
                                                        )
                                                    }
                                                )
                                            } else {
                                                Text(
                                                    text = displayName.take(1).uppercase().ifBlank { "V" },
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 14.sp,
                                                    color = contrastOnColor(Primary600)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(verticalArrangement = Arrangement.Center) {
                                        Text(
                                            text = displayName.ifBlank { "Vault User" },
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (emailAddress.isNotBlank()) emailAddress else "Offline Account",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = PrimaryAccent,
                                            lineHeight = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Surface(
                                    modifier = Modifier
                                        .heightIn(min = 46.dp)
                                        .widthIn(min = 104.dp),
                                    shape = RoundedCornerShape(23.dp),
                                    color = CanvasLight,
                                    border = BorderStroke(0.8.dp, BorderLight)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Text(country.flagEmoji, fontSize = 14.sp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "${country.currencySymbol} ${country.currencyCode}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                }
                            }
                        }

                        // 2. Vault Architecture Setup
                        val is3Tier = strategy == "3-VAULT"
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp),
                            shape = RoundedCornerShape(27.dp),
                            color = CardWhite,
                            border = BorderStroke(1.dp, BorderLight.copy(alpha = 0.9f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, top = 5.dp, bottom = 5.dp, end = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier.size(32.dp),
                                        shape = CircleShape,
                                        color = Primary50
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (is3Tier) Icons.Outlined.AccountBalance else Icons.Outlined.AccountBalanceWallet,
                                                contentDescription = null,
                                                tint = Primary600,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(verticalArrangement = Arrangement.Center) {
                                        Text(
                                            text = if (is3Tier) "Smart 3-Tier Strategy" else "Simple Unified Vault",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (is3Tier) "Operating • Commitments • Fortress" else "Unified Cash Flow Ledger",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = PrimaryAccent,
                                            lineHeight = 11.sp
                                        )
                                    }
                                }

                                Surface(
                                    modifier = Modifier
                                        .heightIn(min = 46.dp)
                                        .widthIn(min = 104.dp),
                                    shape = RoundedCornerShape(23.dp),
                                    color = CanvasLight,
                                    border = BorderStroke(0.8.dp, BorderLight)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Active",
                                            tint = SoftGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "CONFIGURED",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextDark,
                                            letterSpacing = 0.5.sp
                                        )
                                    }
                                }
                            }
                        }

                        // 3. Opening Liquidity & Scheduled Commitments
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp),
                            shape = RoundedCornerShape(27.dp),
                            color = CardWhite,
                            border = BorderStroke(1.dp, BorderLight.copy(alpha = 0.9f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, top = 5.dp, bottom = 5.dp, end = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier.size(32.dp),
                                        shape = CircleShape,
                                        color = Primary50
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Outlined.Payments,
                                                contentDescription = null,
                                                tint = Primary600,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(verticalArrangement = Arrangement.Center) {
                                        Text(
                                            text = "Opening Capital",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextDark
                                        )
                                        Text(
                                            text = "${country.currencySymbol} $formattedLiquidity Initial",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = PrimaryAccent,
                                            lineHeight = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                }

                                Surface(
                                    modifier = Modifier
                                        .heightIn(min = 46.dp)
                                        .widthIn(min = 104.dp, max = 132.dp),
                                    shape = RoundedCornerShape(23.dp),
                                    color = CanvasLight,
                                    border = BorderStroke(0.8.dp, BorderLight)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "AutoPay",
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = TextMuted,
                                            lineHeight = 9.sp
                                        )
                                        Text(
                                            text = "${country.currencySymbol} $compactCommitments",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryAccent,
                                            lineHeight = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = Primary600.copy(alpha = 0.85f),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Air-gapped security active. Zero network calls or cloud telemetry leave this device.",
                            fontSize = 10.sp,
                            color = TextMuted,
                            lineHeight = 13.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSealImmediately()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(min = 200.dp)
                            .heightIn(min = 52.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                    ) {
                        Text(
                            text = "Enter Vault Now",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = contrastOnColor(Primary600)
                        )
                    }
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onGoBack()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Back to Edit Setup",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = TextMuted
                        )
                    }
                }
            }
        }

        // Pinned Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .zIndex(10f)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Primary100.copy(alpha = 0.95f),
                            Primary50.copy(alpha = 0.70f),
                            Color.Transparent
                        )
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
            MyFinBrandHeader(
                logoSize = 34.dp,
                showVaultBadge = true,
                subtitle = "OFFLINE 3-TIER WEALTH LEDGER"
            )
        }
    }
}
