package com.example.myfin.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.myfin.BuildConfig
import com.example.myfin.ui.theme.Error500
import com.example.myfin.ui.theme.HeroErrorText
import com.example.myfin.ui.theme.AppShapes
import com.example.myfin.ui.theme.Neutral400
import com.example.myfin.ui.theme.Primary300
import com.example.myfin.ui.theme.Primary400
import com.example.myfin.ui.theme.Primary600
import java.io.File

@Composable
fun DrawerMenuContent(
    displayName: String,
    profileImageUri: String?,
    onUpdateProfileImageUri: (String) -> Unit = {},
    currentSelection: NavigationTarget,
    onSelectTarget: (NavigationTarget) -> Unit,
    onEditProfile: () -> Unit,
    onLockApp: () -> Unit
) {
    val scrollState = rememberScrollState()

    val imageModel = remember(profileImageUri) {
        if (!profileImageUri.isNullOrBlank()) {
            val file = File(profileImageUri)
            if (file.exists()) file else profileImageUri
        } else null
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(scrollState)
        ) {
            // Profile Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onEditProfile() }
                    .padding(vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Primary600),
                    contentAlignment = Alignment.Center
                ) {
                    if (imageModel != null) {
                        SubcomposeAsyncImage(
                            model = imageModel,
                            contentDescription = "Profile Picture",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            error = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Primary600),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = displayName.take(1).uppercase().ifBlank { "M" },
                                        fontWeight = FontWeight.Black,
                                        fontSize = 18.sp,
                                        color = Color.White
                                    )
                                }
                            },
                            loading = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Primary600),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = displayName.take(1).uppercase().ifBlank { "M" },
                                        fontWeight = FontWeight.Black,
                                        fontSize = 18.sp,
                                        color = Color.White
                                    )
                                }
                            }
                        )
                    } else {
                        Text(
                            text = displayName.take(1).uppercase().ifBlank { "M" },
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName.ifBlank { "MyFin Vault" },
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Tap to manage profile",
                        fontSize = 11.sp,
                        color = Neutral400
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Core Navigation Items
            DrawerNavItem(
                icon = Icons.Default.Assessment,
                label = "Monthly Dashboard",
                isSelected = currentSelection == NavigationTarget.MONTHLY_VIEW,
                onClick = { onSelectTarget(NavigationTarget.MONTHLY_VIEW) }
            )
            DrawerNavItem(
                icon = Icons.Default.DateRange,
                label = "Annual Overview",
                isSelected = currentSelection == NavigationTarget.YEARLY_VIEW,
                onClick = { onSelectTarget(NavigationTarget.YEARLY_VIEW) }
            )
            DrawerNavItem(
                icon = Icons.Default.Tune,
                label = "Budget Planner",
                isSelected = currentSelection == NavigationTarget.BUDGET_PLANNER,
                onClick = { onSelectTarget(NavigationTarget.BUDGET_PLANNER) }
            )
            DrawerNavItem(
                icon = Icons.Default.Category,
                label = "Master Taxonomy",
                isSelected = currentSelection == NavigationTarget.DATA_SET,
                onClick = { onSelectTarget(NavigationTarget.DATA_SET) }
            )
            DrawerNavItem(
                icon = Icons.Default.AccountBalance,
                label = "Vault Accounts",
                isSelected = currentSelection == NavigationTarget.VAULT_ACCOUNTS,
                onClick = { onSelectTarget(NavigationTarget.VAULT_ACCOUNTS) }
            )
            DrawerNavItem(
                icon = Icons.AutoMirrored.Filled.TrendingUp,
                label = "Investments & Goals",
                isSelected = currentSelection == NavigationTarget.WEALTH_GOALS,
                onClick = { onSelectTarget(NavigationTarget.WEALTH_GOALS) }
            )
            DrawerNavItem(
                icon = Icons.Default.Analytics,
                label = "Reports & Analytics",
                isSelected = currentSelection == NavigationTarget.REPORTS_ANALYTICS,
                onClick = { onSelectTarget(NavigationTarget.REPORTS_ANALYTICS) }
            )

            // Workspace Utilities Divider
            HorizontalDivider(
                color = Color.White.copy(alpha = 0.12f),
                thickness = 0.7.dp,
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp)
            )

            DrawerNavItem(
                icon = Icons.Default.Calculate,
                label = "Calculator & SIP",
                isSelected = currentSelection == NavigationTarget.CALCULATOR,
                onClick = { onSelectTarget(NavigationTarget.CALCULATOR) }
            )
            DrawerNavItem(
                icon = Icons.Default.EditNote,
                label = "Notes & Checklists",
                isSelected = currentSelection == NavigationTarget.NOTES,
                onClick = { onSelectTarget(NavigationTarget.NOTES) }
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.12f),
                thickness = 0.7.dp,
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp)
            )

            DrawerNavItem(
                icon = Icons.Default.Settings,
                label = "Vault Settings",
                isSelected = currentSelection == NavigationTarget.SETTINGS,
                onClick = { onSelectTarget(NavigationTarget.SETTINGS) }
            )
            DrawerNavItem(
                icon = Icons.AutoMirrored.Filled.MenuBook,
                label = "User Guide",
                isSelected = currentSelection == NavigationTarget.USER_GUIDE,
                onClick = { onSelectTarget(NavigationTarget.USER_GUIDE) }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Bottom Section: Centered Lock Action + Version Footer
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = AppShapes.panel,
                color = Error500.copy(alpha = 0.16f),
                border = BorderStroke(0.6.dp, Error500.copy(alpha = 0.35f)),
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(AppShapes.panel)
                    .clickable(role = Role.Button, onClick = onLockApp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = HeroErrorText,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Lock Vault",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = HeroErrorText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = Primary300,
                        modifier = Modifier.size(11.dp)
                    )
                }
                Text(
                    text = "MyFin Vault v${BuildConfig.VERSION_NAME}",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.88f)
                )
                Text(
                    text = "100% Offline SQLite • Zero Cloud Telemetry",
                    fontSize = 10.sp,
                    color = Neutral400,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun DrawerNavItem(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = AppShapes.pill,
        color = if (isSelected) Primary600.copy(alpha = 0.32f) else Color.Transparent,
        border = if (isSelected) BorderStroke(0.7.dp, Primary400.copy(alpha = 0.45f)) else null,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(AppShapes.pill)
            .semantics {
                role = Role.Tab
                selected = isSelected
            }
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 1.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) Primary300 else Color.White.copy(alpha = 0.80f),
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.sp,
                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
