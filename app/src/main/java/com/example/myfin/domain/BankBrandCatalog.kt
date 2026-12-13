package com.example.myfin.domain

import java.util.Locale

enum class BankBrandId(
    val displayName: String,
    val legalOwner: String,
    val brandAccentHex: Long,
    val brandTintHex: Long
) {
    HDFC("HDFC Bank", "HDFC Bank Ltd.", 0xFF004C8F, 0xFFEAF2FF),
    SBI("State Bank of India", "State Bank of India", 0xFF0078C8, 0xFFE6F4FF),
    ICICI("ICICI Bank", "ICICI Bank Ltd.", 0xFFF37E20, 0xFFFFF3E6),
    AXIS("Axis Bank", "Axis Bank Ltd.", 0xFF97144D, 0xFFFCEAF2),
    KOTAK("Kotak Mahindra Bank", "Kotak Mahindra Bank Ltd.", 0xFFED1C24, 0xFFFFEBEE),
    INDUSIND("IndusInd Bank", "IndusInd Bank Ltd.", 0xFF832625, 0xFFFCECEC),
    BOM("Bank of Maharashtra", "Bank of Maharashtra", 0xFF004B8D, 0xFFEAF2FA),
    IDFC("IDFC FIRST Bank", "IDFC FIRST Bank Ltd.", 0xFF9D1D27, 0xFFFDECEF),
    YES("YES Bank", "YES Bank Ltd.", 0xFF005A9C, 0xFFE8F3FC),
    PNB("Punjab National Bank", "Punjab National Bank", 0xFFA20A3A, 0xFFFCEAF0),
    BOB("Bank of Baroda", "Bank of Baroda", 0xFFF26522, 0xFFFFF0E8),
    CANARA("Canara Bank", "Canara Bank", 0xFF00AEEF, 0xFFE6F8FF),
    UNION("Union Bank of India", "Union Bank of India", 0xFF004B8D, 0xFFEAF1FA),
    FEDERAL("Federal Bank", "The Federal Bank Ltd.", 0xFF004A8F, 0xFFEAF2FF),
    CHASE("Chase", "JPMorgan Chase & Co.", 0xFF117ACA, 0xFFE8F4FD),
    CITI("Citibank", "Citigroup Inc.", 0xFF003B70, 0xFFEAF2FA),
    HSBC("HSBC", "HSBC Holdings plc", 0xFFDB0011, 0xFFFFEBEE),
    BOFA("Bank of America", "Bank of America Corp.", 0xFF012169, 0xFFEAEFF8),
    AMEX("American Express", "American Express Co.", 0xFF006FCF, 0xFFE8F3FF),
    CAPITAL_ONE("Capital One", "Capital One Financial Corp.", 0xFF004879, 0xFFEAF2F8),
    REVOLUT("Revolut", "Revolut Ltd.", 0xFF191C1F, 0xFFF1F3F5)
}

object BankBrandCatalog {

    private val patternMatchers: List<Pair<Regex, BankBrandId>> = listOf(
        Regex("bank\\s+of\\s+maharashtra|mahabank|maha\\s*bank|\\bbom\\b", RegexOption.IGNORE_CASE) to BankBrandId.BOM,
        Regex("hdfc\\s*bank|housing\\s+development\\s+finance|\\bhdfc[a-z0-9]*\\b", RegexOption.IGNORE_CASE) to BankBrandId.HDFC,
        Regex("state\\s+bank(?:\\s+of\\s+india)?|\\bsbi[a-z0-9]*\\b", RegexOption.IGNORE_CASE) to BankBrandId.SBI,
        Regex("industrial\\s+credit\\s+and\\s+investment|\\bicici[a-z0-9]*\\b", RegexOption.IGNORE_CASE) to BankBrandId.ICICI,
        Regex("axis\\s*bank|axisbank|(?<![a-zA-Z-])axis(?![a-zA-Z-])", RegexOption.IGNORE_CASE) to BankBrandId.AXIS,
        Regex("kotak\\s*mahindra(?:\\s*bank)?|\\bkotak[a-z0-9]*\\b|\\bkmb\\b", RegexOption.IGNORE_CASE) to BankBrandId.KOTAK,
        Regex("indusind\\s*bank|indus\\s+ind(?:\\s*bank)?|\\bindusind[a-z0-9]*\\b", RegexOption.IGNORE_CASE) to BankBrandId.INDUSIND,
        Regex("idfc\\s*first(?:\\s*bank)?|\\bidfc[a-z0-9]*\\b", RegexOption.IGNORE_CASE) to BankBrandId.IDFC,
        Regex("yes\\s*bank|yesbank|\\byes\\s+(?:savings|salary|current|operating|commitments|fortress|card|account)\\b", RegexOption.IGNORE_CASE) to BankBrandId.YES,
        Regex("punjab\\s+national(?:\\s*bank)?|\\bpnb[a-z0-9]*\\b", RegexOption.IGNORE_CASE) to BankBrandId.PNB,
        Regex("bank\\s+of\\s+baroda|\\bbob[a-z0-9]*\\b|\\bbaroda\\b", RegexOption.IGNORE_CASE) to BankBrandId.BOB,
        Regex("canara\\s*bank|\\bcanara[a-z0-9]*\\b", RegexOption.IGNORE_CASE) to BankBrandId.CANARA,
        Regex("union\\s*bank(?:\\s+of\\s+india)?|unionbank|\\bubi\\b", RegexOption.IGNORE_CASE) to BankBrandId.UNION,
        Regex("federal\\s*bank|federalbank|(?<![a-zA-Z-])federal(?![a-zA-Z-])", RegexOption.IGNORE_CASE) to BankBrandId.FEDERAL,
        Regex("jp\\s*morgan\\s*chase|jpmorgan|\\bjpm\\b|chase\\s*bank|\\bchase\\b", RegexOption.IGNORE_CASE) to BankBrandId.CHASE,
        Regex("citigroup|citi\\s*bank|\\bciti(?:bank)?\\b", RegexOption.IGNORE_CASE) to BankBrandId.CITI,
        Regex("hongkong\\s+and\\s+shanghai|\\bhsbc[a-z0-9]*\\b", RegexOption.IGNORE_CASE) to BankBrandId.HSBC,
        Regex("bank\\s+of\\s+america|\\bbofa\\b|\\bboa\\b", RegexOption.IGNORE_CASE) to BankBrandId.BOFA,
        Regex("american\\s+express|\\bamex[a-z0-9]*\\b", RegexOption.IGNORE_CASE) to BankBrandId.AMEX,
        Regex("capital\\s*one|\\bcap\\s*one\\b|\\bcapone\\b", RegexOption.IGNORE_CASE) to BankBrandId.CAPITAL_ONE,
        Regex("\\brevolut[a-z0-9]*\\b", RegexOption.IGNORE_CASE) to BankBrandId.REVOLUT
    )

    fun resolve(accountName: String?): BankBrandId? {
        val clean = accountName?.trim().orEmpty()
        if (clean.isBlank()) return null
        return patternMatchers.firstOrNull { (regex, _) ->
            regex.containsMatchIn(clean)
        }?.second
    }

    fun isCashOrWalletName(accountName: String?): Boolean {
        val clean = accountName?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return clean.contains("cash") || clean.contains("wallet")
    }
}
