package com.infinitydesigners.finance.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.infinitydesigners.finance.BuildConfig
import com.infinitydesigners.finance.core.InterestMath
import com.infinitydesigners.finance.core.Money
import com.infinitydesigners.finance.core.Dates
import com.infinitydesigners.finance.data.SetupInput
import com.infinitydesigners.finance.ui.MainViewModel
import com.infinitydesigners.finance.ui.components.DateField
import com.infinitydesigners.finance.ui.components.MoneyField
import com.infinitydesigners.finance.ui.components.SectionCard
import com.infinitydesigners.finance.ui.components.StatRow
import com.infinitydesigners.finance.ui.components.TextInput
import java.time.LocalDate

/** First-run setup: every preset value is shown and editable before anything is saved. */
@Composable
fun SetupScreen(vm: MainViewModel) {
    val me = BuildConfig.PERSONAL
    fun p(v: String) = if (me) v else ""
    var budget by remember { mutableStateOf(p("100000")) }
    var reserve by remember { mutableStateOf("") }
    var usd by remember { mutableStateOf(p("337")) }
    var bank by remember { mutableStateOf(p("21099.96")) }
    var cash by remember { mutableStateOf(p("5020")) }
    var loan by remember { mutableStateOf("") }
    var fdBank by remember { mutableStateOf(p("Commercial Bank of Ceylon")) }
    var fdPrincipal by remember { mutableStateOf(p("2300000")) }
    var fdRate by remember { mutableStateOf(p("11.25")) }
    var fdStart by remember { mutableStateOf(if (me) LocalDate.of(2026, 11, 26) else LocalDate.now(Money.ZONE)) }
    var fdDays by remember { mutableStateOf(p("100")) }
    var fdWht by remember { mutableStateOf("") }
    var mmOpening by remember { mutableStateOf(p("100000")) }
    var mmRate by remember { mutableStateOf("") }
    var mmMin by remember { mutableStateOf(p("100000")) }

    val fdPreview = run {
        val p = Money.parse(fdPrincipal); val r = Money.parseRate(fdRate); val d = fdDays.toLongOrNull()
        if (p != null && r != null && d != null) InterestMath.deposit(p, r, fdStart, d, Money.parseRate(fdWht) ?: 0) else null
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Infinity Finance", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Text("Confirm your starting figures. Everything can be changed later in Settings.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        SectionCard(title = "Budget") {
            MoneyField("Maximum monthly expenditure (LKR)", budget, { budget = it })
            Spacer(Modifier.height(8.dp))
            MoneyField("Emergency reserve inside the budget (LKR, optional)", reserve, { reserve = it })
            Spacer(Modifier.height(8.dp))
            MoneyField("USD exchange rate (LKR per USD, optional)", usd, { usd = it })
            Text(if (me) "Your bills are added automatically: Internet 7,500 · ChatGPT USD 20 · Claude AI USD 20 · Google Drive 250 · Loan 22,000. Credit card starts at Rs. 165.55 credit." else "Add your monthly bills and subscriptions later in Budget › Monthly Commitments.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
        SectionCard(title = "Opening balances") {
            MoneyField("Bank account balance (LKR)", bank, { bank = it })
            Spacer(Modifier.height(8.dp))
            MoneyField("Cash wallet (LKR)", cash, { cash = it })
            Spacer(Modifier.height(8.dp))
            MoneyField("Loan outstanding (LKR, 0 to skip)", loan, { loan = it })
        }
        SectionCard(title = "Fixed deposit (optional — leave blank to skip)") {
            TextInput("Bank", fdBank, { fdBank = it })
            Spacer(Modifier.height(8.dp))
            MoneyField("Principal (LKR)", fdPrincipal, { fdPrincipal = it })
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField("Annual rate", fdRate, { fdRate = it }, Modifier.weight(1f), "%")
                MoneyField("Days", fdDays, { fdDays = it }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            DateField("Start date", fdStart, { fdStart = it })
            Spacer(Modifier.height(8.dp))
            MoneyField("Withholding tax", fdWht, { fdWht = it }, suffix = "%")
            if (fdPreview != null) {
                Spacer(Modifier.height(8.dp))
                StatRow("Estimated gross interest", Money.format(fdPreview.grossInterest))
                StatRow("Estimated maturity value", Money.format(fdPreview.maturityValue))
                StatRow("Expected maturity date", Dates.fmt(fdPreview.maturityDate))
            }
        }
        SectionCard(title = "Money market (optional — leave blank to skip)") {
            MoneyField("Opening investment (LKR)", mmOpening, { mmOpening = it })
            Spacer(Modifier.height(8.dp))
            MoneyField("Annual interest rate (enter current bank rate)", mmRate, { mmRate = it }, suffix = "%")
            Spacer(Modifier.height(8.dp))
            MoneyField("Minimum interest-earning balance (LKR)", mmMin, { mmMin = it })
        }
        Button(
            enabled = (Money.parse(budget) ?: 0L) > 0,
            onClick = {
                val input = SetupInput(
                    budget = Money.parse(budget) ?: 0L,
                    usdRate = Money.parseRate(usd) ?: 0L,
                    bankOpening = Money.parse(bank) ?: 0, cashOpening = Money.parse(cash) ?: 0,
                    loanOutstanding = Money.parse(loan) ?: 0, fdBank = fdBank.ifBlank { "Bank" },
                    fdPrincipal = Money.parse(fdPrincipal) ?: 0, fdRate = Money.parseRate(fdRate) ?: 0,
                    fdStart = fdStart, fdDays = fdDays.toLongOrNull() ?: 0L, fdWht = Money.parseRate(fdWht) ?: 0,
                    mmOpening = Money.parse(mmOpening) ?: 0, mmRate = Money.parseRate(mmRate) ?: 0,
                    mmMinimum = Money.parse(mmMin) ?: 0, emergencyReserve = Money.parse(reserve) ?: 0,
                )
                vm.act { completeSetup(input) }
            },
            modifier = Modifier.fillMaxWidth().height(54.dp),
        ) { Text("Confirm and start") }
        Spacer(Modifier.height(24.dp))
    }
}
