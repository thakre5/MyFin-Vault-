package com.example.myfin.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.R
import com.example.myfin.domain.BankBrandCatalog
import com.example.myfin.domain.BankBrandId
import com.example.myfin.ui.theme.*

data class ResolvedBankVisual(
    val brand: BankBrandId,
    @DrawableRes val logoRes: Int,
    val accentColor: Color,
    val softTint: Color
)

fun resolveBankVisual(accountName: String?): ResolvedBankVisual? {
    val brand = BankBrandCatalog.resolve(accountName) ?: return null
    val logoRes = when (brand) {
        BankBrandId.HDFC -> R.drawable.ic_bank_hdfc
        BankBrandId.SBI -> R.drawable.ic_bank_sbi
        BankBrandId.ICICI -> R.drawable.ic_bank_icici
        BankBrandId.AXIS -> R.drawable.ic_bank_axis
        BankBrandId.KOTAK -> R.drawable.ic_bank_kotak
        BankBrandId.INDUSIND -> R.drawable.ic_bank_indusind
        BankBrandId.BOM -> R.drawable.ic_bank_maharashtra
        BankBrandId.IDFC -> R.drawable.ic_bank_idfc
        BankBrandId.YES -> R.drawable.ic_bank_yes
        BankBrandId.PNB -> R.drawable.ic_bank_pnb
        BankBrandId.BOB -> R.drawable.ic_bank_bob
        BankBrandId.CANARA -> R.drawable.ic_bank_canara
        BankBrandId.UNION -> R.drawable.ic_bank_union
        BankBrandId.FEDERAL -> R.drawable.ic_bank_federal
        BankBrandId.CHASE -> R.drawable.ic_bank_chase
        BankBrandId.CITI -> R.drawable.ic_bank_citi
        BankBrandId.HSBC -> R.drawable.ic_bank_hsbc
        BankBrandId.BOFA -> R.drawable.ic_bank_bofa
        BankBrandId.AMEX -> R.drawable.ic_bank_amex
        BankBrandId.CAPITAL_ONE -> R.drawable.ic_bank_capital_one
        BankBrandId.REVOLUT -> R.drawable.ic_bank_revolut
    }
    return ResolvedBankVisual(
        brand = brand,
        logoRes = logoRes,
        accentColor = Color(brand.brandAccentHex),
        softTint = Color(brand.brandTintHex)
    )
}

@Composable
fun BankCardEmblemBadge(
    accountName: String,
    fallbackIcon: ImageVector,
    fallbackTint: Color,
    fallbackBgTint: Color,
    size: Dp = 38.dp
) {
    val matched = resolveBankVisual(accountName)
    if (matched != null) {
        // Keep clean white tile behind brand vectors so colors remain crisp on Pitch Black AMOLED too
        Surface(
            modifier = Modifier.size(size),
            shape = CircleShape,
            color = Color.White,
            border = BorderStroke(1.dp, matched.accentColor.copy(alpha = 0.35f))
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = matched.logoRes),
                    contentDescription = "${matched.brand.displayName} logo",
                    modifier = Modifier.size(size * 0.66f)
                )
            }
        }
    } else {
        Surface(
            modifier = Modifier.size(size),
            shape = CircleShape,
            color = fallbackBgTint
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = null,
                    tint = fallbackTint,
                    modifier = Modifier.size(size * 0.50f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrademarkLegalPolicySheet(
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Primary50,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Gavel,
                            contentDescription = null,
                            tint = PrimaryAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Trademarks & Non-Affiliation Policy",
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Black,
                        color = TextDark
                    )
                    Text(
                        text = "Nominative Offline Display Disclosure",
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.panel,
                color = if (AppThemeState.isPitchBlack) CanvasLight else Primary50,
                border = BorderStroke(0.8.dp, PrimaryAccent.copy(alpha = 0.30f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = PrimaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "MyFin Vault is an independent, 100% offline personal accounting tool. It has zero network permissions and is not affiliated with, endorsed by, or connected to any bank or financial institution.",
                        fontSize = 12.sp,
                        color = TextDark,
                        lineHeight = 17.sp
                    )
                }
            }

            PolicyClauseBlock(
                title = "1. Nominative & Local-Only Visual Purpose",
                body = "Bank icons and institution names matched from account labels you manually enter are stored offline inside the app solely as local visual identifiers so you can recognize your own vaults at a glance."
            )
            PolicyClauseBlock(
                title = "2. Non-Commercial & Zero Banking Access",
                body = "These visual identifiers are never used for advertising, monetization, bank impersonation, credential harvesting, account aggregation, or automated transaction scraping. MyFin Vault cannot connect to bank servers or move money."
            )
            PolicyClauseBlock(
                title = "3. Intellectual Property Ownership",
                body = "All bank names, logos, and emblems remain the exclusive trademarks and property of their respective owners, including: " +
                    BankBrandId.entries.joinToString(", ") { it.legalOwner } + "."
            )
            PolicyClauseBlock(
                title = "4. Rights Holder Inquiry",
                body = "If any trademark holder requests modification or removal of an offline visual mark, it will be updated or removed promptly in the next release."
            )

            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = AppShapes.pill,
                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
            ) {
                Text("Acknowledge & Close", fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600))
            }
        }
    }
}

@Composable
private fun PolicyClauseBlock(
    title: String,
    body: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = TextDark
        )
        Text(
            text = body,
            fontSize = 11.5.sp,
            color = TextMuted,
            lineHeight = 16.5.sp
        )
    }
}
