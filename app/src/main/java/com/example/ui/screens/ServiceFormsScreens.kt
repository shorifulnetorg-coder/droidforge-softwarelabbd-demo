package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AppSettings
import com.example.data.model.BonusCampaign
import com.example.data.model.TelecomOperator
import com.example.data.model.UserProfile
import com.example.ui.components.AmountInputSection
import com.example.ui.components.OrderSuccessDialog
import com.example.ui.components.PrimaryGradientButton
import com.example.ui.components.PromoHighlightBanner
import com.example.ui.components.TelecomTopBar
import com.example.ui.components.formatTaka
import com.example.ui.theme.BankColor
import com.example.ui.theme.BkashColor
import com.example.ui.theme.NagadColor
import com.example.ui.theme.PoppinsFontFamily
import com.example.ui.theme.RocketColor
import com.example.ui.theme.StatusSuccess
import com.example.ui.viewmodel.TelecomViewModel
import kotlinx.coroutines.launch

private data class PayMethodOption(
    val key: String,
    val label: String,
    val badge: String,
    val color: Color
)

private val PAY_METHODS = listOf(
    PayMethodOption("bkash", "বিকাশ", "b", BkashColor),
    PayMethodOption("nagad", "নগদ", "ন", NagadColor),
    PayMethodOption("rocket", "রকেট", "র", RocketColor),
    PayMethodOption("bank", "ব্যাংক", "B", BankColor)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RechargeScreen(
    settings: AppSettings,
    operators: List<TelecomOperator>,
    campaigns: List<BonusCampaign>,
    profile: UserProfile?,
    viewModel: TelecomViewModel,
    onBack: () -> Unit,
    onSupport: () -> Unit,
    onNavigateStatement: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val fallbackOperators = remember { listOf("Grameenphone", "Robi", "Banglalink", "Airtel", "Teletalk", "Skitto") }
    var selectedOpId by remember(operators) { mutableStateOf(operators.firstOrNull()?.id ?: "") }
    var selectedFallbackOp by remember { mutableStateOf(fallbackOperators.first()) }
    var mobileNumber by remember { mutableStateOf("") }
    var rechargeType by remember { mutableStateOf("প্রিপেইড") }
    var amountText by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showSuccess by remember { mutableStateOf(false) }

    val amountVal = amountText.toDoubleOrNull() ?: 0.0
    val activeOpName = operators.find { it.id == selectedOpId }?.name ?: selectedFallbackOp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TelecomTopBar("মোবাইল রিচার্জ", onBack = onBack, onSupportClick = onSupport)

        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("অপারেটর নির্বাচন করুন", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (operators.isNotEmpty()) {
                    operators.forEach { op ->
                        FilterChip(
                            selected = selectedOpId == op.id,
                            onClick = { selectedOpId = op.id },
                            label = { Text(op.name) }
                        )
                    }
                } else {
                    fallbackOperators.forEach { opName ->
                        FilterChip(
                            selected = selectedFallbackOp == opName,
                            onClick = { selectedFallbackOp = opName },
                            label = { Text(opName) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = mobileNumber,
                onValueChange = { mobileNumber = it.filter(Char::isDigit).take(11) },
                label = { Text("মোবাইল নম্বর") },
                placeholder = { Text("01XXXXXXXXX") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recharge_phone_input")
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("প্রিপেইড", "পোস্টপেইড").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = rechargeType == label,
                        onClick = { rechargeType = label },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2)
                    ) {
                        Text(label)
                    }
                }
            }

            AmountInputSection(
                value = amountText,
                onValueChange = { amountText = it },
                label = "রিচার্জের পরিমাণ",
                minAmount = settings.minRecharge,
                quickAmounts = listOf(20, 50, 100, 200, 500),
                testTag = "recharge_amount_input"
            )

            val promo = viewModel.bestCampaign(campaigns, "recharge", amountVal, operatorId = selectedOpId.ifBlank { null })
            if (promo != null) {
                PromoHighlightBanner("${promo.campaign.name}: ${formatTaka(promo.bonusAmount)} ক্যাশব্যাক পাবেন!")
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(errorMsg ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            PrimaryGradientButton(
                text = if (isSubmitting) "প্রসেস হচ্ছে..." else "রিচার্জ করুন",
                enabled = !isSubmitting,
                testTag = "recharge_submit_button",
                onClick = {
                    val p = profile ?: run {
                        errorMsg = "প্রোফাইল লোড হচ্ছে, অনুগ্রহ করে অপেক্ষা করুন"
                        return@PrimaryGradientButton
                    }
                    if (!mobileNumber.matches(Regex("^01[3-9]\\d{8}$"))) {
                        errorMsg = "সঠিক ১১ সংখ্যার মোবাইল নম্বর দিন (01XXXXXXXXX)"
                        return@PrimaryGradientButton
                    }
                    if (amountVal < settings.minRecharge) {
                        errorMsg = "সর্বনিম্ন রিচার্জ ${formatTaka(settings.minRecharge)}"
                        return@PrimaryGradientButton
                    }
                    isSubmitting = true
                    errorMsg = null
                    scope.launch {
                        val res = viewModel.placeOrder(
                            profile = p,
                            type = "recharge",
                            title = "$activeOpName রিচার্জ",
                            number = mobileNumber,
                            amount = amountVal,
                            operatorName = activeOpName,
                            sub = rechargeType
                        )
                        isSubmitting = false
                        if (res.isSuccess) {
                            showSuccess = true
                        } else {
                            errorMsg = res.exceptionOrNull()?.localizedMessage ?: "রিচার্জ ব্যর্থ হয়েছে"
                        }
                    }
                }
            )
        }
    }

    if (showSuccess) {
        OrderSuccessDialog(
            title = "রিচার্জ রিকোয়েস্ট সফল!",
            message = "${formatTaka(amountVal)} রিচার্জ প্রসেসিং এ আছে।",
            onDismiss = {
                showSuccess = false
                onBack()
            },
            onViewStatement = {
                showSuccess = false
                onNavigateStatement()
            }
        )
    }
}

@Composable
fun SendCashScreen(
    isCashOut: Boolean,
    settings: AppSettings,
    profile: UserProfile?,
    viewModel: TelecomViewModel,
    onBack: () -> Unit,
    onSupport: () -> Unit,
    onNavigateStatement: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var method by remember { mutableStateOf("bkash") }
    var targetNumber by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showSuccess by remember { mutableStateOf(false) }

    val minAmt = if (isCashOut) settings.minCash else settings.minSend
    val amountVal = amountText.toDoubleOrNull() ?: 0.0
    val fee = if (amountVal > 0) viewModel.calculateFee(settings, isCashOut, amountVal) else 0.0
    val total = amountVal + fee

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TelecomTopBar(if (isCashOut) "ক্যাশ আউট" else "সেন্ড মানি", onBack = onBack, onSupportClick = onSupport)

        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
            ) {
                Text(
                    text = if (isCashOut) {
                        "আপনার ওয়ালেট থেকে টাকা বিকাশ/নগদ/রকেটে তুলুন। এডমিন যাচাই করে দ্রুত পাঠিয়ে দেবে।"
                    } else {
                        "যেকোনো বিকাশ/নগদ/রকেট বা ব্যাংক অ্যাকাউন্টে টাকা পাঠান। এডমিন যাচাই করে পাঠিয়ে দেবে।"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp)
                )
            }

            PayMethodSelector(selected = method, onSelect = { method = it })

            OutlinedTextField(
                value = targetNumber,
                onValueChange = { targetNumber = it.filter(Char::isDigit).take(16) },
                label = { Text(if (isCashOut) "আপনার ${if (method == "bank") "অ্যাকাউন্ট" else "নম্বর"}" else "প্রাপকের ${if (method == "bank") "অ্যাকাউন্ট" else "নম্বর"}") },
                placeholder = { Text("01XXXXXXXXX") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("send_cash_number_input")
            )

            AmountInputSection(
                value = amountText,
                onValueChange = { amountText = it },
                label = "পরিমাণ",
                minAmount = minAmt,
                quickAmounts = listOf(100, 500, 1000, 2000),
                testTag = "send_cash_amount_input"
            )

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("পরিমাণ", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatTaka(amountVal), fontFamily = PoppinsFontFamily, fontWeight = FontWeight.SemiBold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("ফি", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatTaka(fee), fontFamily = PoppinsFontFamily, fontWeight = FontWeight.SemiBold)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("মোট কাটা হবে", fontWeight = FontWeight.Bold)
                        Text(formatTaka(total), fontFamily = PoppinsFontFamily, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(errorMsg ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            PrimaryGradientButton(
                text = if (isSubmitting) "প্রসেস হচ্ছে..." else if (isCashOut) "ক্যাশ আউট রিকোয়েস্ট" else "সেন্ড মানি রিকোয়েস্ট",
                enabled = !isSubmitting,
                testTag = "send_cash_submit_button",
                onClick = {
                    val p = profile ?: run {
                        errorMsg = "প্রোফাইল লোড হচ্ছে, অপেক্ষা করুন"
                        return@PrimaryGradientButton
                    }
                    if (targetNumber.length < 8) {
                        errorMsg = "সঠিক নম্বর বা অ্যাকাউন্ট নম্বর দিন"
                        return@PrimaryGradientButton
                    }
                    if (amountVal < minAmt) {
                        errorMsg = "সর্বনিম্ন পরিমাণ ${formatTaka(minAmt)}"
                        return@PrimaryGradientButton
                    }
                    isSubmitting = true
                    errorMsg = null
                    scope.launch {
                        val methodLabel = PAY_METHODS.find { it.key == method }?.label ?: method
                        val res = viewModel.placeOrder(
                            profile = p,
                            type = if (isCashOut) "cashout" else "sendmoney",
                            title = "${if (isCashOut) "ক্যাশ আউট" else "সেন্ড মানি"} ($methodLabel)",
                            number = targetNumber,
                            amount = amountVal,
                            fee = fee,
                            method = method
                        )
                        isSubmitting = false
                        if (res.isSuccess) {
                            showSuccess = true
                        } else {
                            errorMsg = res.exceptionOrNull()?.localizedMessage ?: "রিকোয়েস্ট ব্যর্থ হয়েছে"
                        }
                    }
                }
            )
        }
    }

    if (showSuccess) {
        OrderSuccessDialog(
            title = "রিকোয়েস্ট জমা হয়েছে!",
            message = "এডমিন যাচাই করে দ্রুত প্রসেস করবে।",
            onDismiss = {
                showSuccess = false
                onBack()
            },
            onViewStatement = {
                showSuccess = false
                onNavigateStatement()
            }
        )
    }
}

@Composable
fun DepositScreen(
    settings: AppSettings,
    campaigns: List<BonusCampaign>,
    viewModel: TelecomViewModel,
    onBack: () -> Unit,
    onSupport: () -> Unit,
    onNavigateStatement: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var method by remember { mutableStateOf("bkash") }
    var amountText by remember { mutableStateOf("") }
    var fromNumber by remember { mutableStateOf("") }
    var trxId by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var copiedFeedback by remember { mutableStateOf(false) }
    var showSuccess by remember { mutableStateOf(false) }

    val payNumber = when (method) {
        "bkash" -> settings.payBkash
        "nagad" -> settings.payNagad
        "rocket" -> settings.payRocket
        else -> settings.payBank
    }
    val amountVal = amountText.toDoubleOrNull() ?: 0.0
    val depositCampaigns = remember(campaigns) { campaigns.filter { it.type == "deposit" } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TelecomTopBar("অ্যাড মানি", onBack = onBack, onSupportClick = onSupport)

        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            depositCampaigns.forEach { camp ->
                val bonusTxt = if (camp.valueType == "fixed") formatTaka(camp.value) else "${camp.value.toInt()}%"
                val minTxt = if (camp.minAmount > 0) " (সর্বনিম্ন ${formatTaka(camp.minAmount)})" else ""
                PromoHighlightBanner("${camp.name} — $bonusTxt বোনাস$minTxt")
            }

            PayMethodSelector(selected = method, onSelect = {
                method = it
                copiedFeedback = false
            })

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = if (method == "bank") "নিচের ব্যাংক অ্যাকাউন্টে ট্রান্সফার করে TrxID দিন:" else "নিচের নম্বরে Send Money করে ট্রানজ্যাকশন আইডি দিন:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = payNumber.ifBlank { "এডমিন এখনো নম্বর সেট করেননি" },
                            fontFamily = PoppinsFontFamily,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        if (payNumber.isNotBlank()) {
                            Button(
                                onClick = {
                                    clipboard.setText(AnnotatedString(payNumber))
                                    copiedFeedback = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "কপি", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (copiedFeedback) "কপি হয়েছে" else "কপি")
                            }
                        }
                    }
                }
            }

            AmountInputSection(
                value = amountText,
                onValueChange = { amountText = it },
                label = "টাকার পরিমাণ",
                minAmount = settings.minDeposit,
                quickAmounts = listOf(100, 500, 1000, 2000),
                testTag = "deposit_amount_input"
            )

            val match = viewModel.bestCampaign(campaigns, "deposit", amountVal, method = method)
            if (match != null) {
                PromoHighlightBanner("এখন অ্যাড করলে ${formatTaka(match.bonusAmount)} বোনাস পাবেন! (${match.campaign.name})")
            }

            OutlinedTextField(
                value = fromNumber,
                onValueChange = { fromNumber = it.filter(Char::isDigit).take(16) },
                label = { Text("যে নম্বর থেকে পাঠিয়েছেন") },
                placeholder = { Text("01XXXXXXXXX") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("deposit_from_input")
            )

            OutlinedTextField(
                value = trxId,
                onValueChange = { trxId = it.uppercase().take(40) },
                label = { Text("ট্রানজ্যাকশন আইডি (TrxID)") },
                placeholder = { Text("8N7A6D5E4C") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("deposit_trx_input")
            )

            if (!errorMsg.isNullOrBlank()) {
                Text(errorMsg ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            PrimaryGradientButton(
                text = if (isSubmitting) "সাবমিট হচ্ছে..." else "সাবমিট করুন",
                enabled = !isSubmitting,
                testTag = "deposit_submit_button",
                onClick = {
                    if (amountVal < settings.minDeposit) {
                        errorMsg = "সর্বনিম্ন অ্যাড মানি ${formatTaka(settings.minDeposit)}"
                        return@PrimaryGradientButton
                    }
                    if (fromNumber.length < 8) {
                        errorMsg = "সঠিক প্রেরক নম্বর দিন"
                        return@PrimaryGradientButton
                    }
                    if (trxId.trim().length < 4) {
                        errorMsg = "সঠিক ট্রানজ্যাকশন আইডি দিন"
                        return@PrimaryGradientButton
                    }
                    isSubmitting = true
                    errorMsg = null
                    scope.launch {
                        val res = viewModel.submitDeposit(amountVal, method, fromNumber, trxId)
                        isSubmitting = false
                        if (res.isSuccess) {
                            showSuccess = true
                        } else {
                            errorMsg = res.exceptionOrNull()?.localizedMessage ?: "সাবমিট ব্যর্থ হয়েছে"
                        }
                    }
                }
            )
        }
    }

    if (showSuccess) {
        OrderSuccessDialog(
            title = "অ্যাড মানি রিকোয়েস্ট জমা!",
            message = "এডমিন যাচাই শেষে আপনার মেইন ব্যালেন্সে টাকা যোগ হবে।",
            onDismiss = {
                showSuccess = false
                onBack()
            },
            onViewStatement = {
                showSuccess = false
                onNavigateStatement()
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UtilityServiceScreen(
    serviceKey: String,
    profile: UserProfile?,
    viewModel: TelecomViewModel,
    onBack: () -> Unit,
    onSupport: () -> Unit,
    onNavigateStatement: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val (screenTitle, types, accLabel) = remember(serviceKey) {
        when (serviceKey) {
            "game" -> Triple(
                "গেম টপ-আপ",
                listOf("Free Fire", "PUBG Mobile", "Mobile Legends", "অন্যান্য গেম"),
                "প্লেয়ার ID"
            )
            "gift" -> Triple(
                "গিফট কার্ড",
                listOf("Google Play", "App Store", "Steam", "Netflix", "অন্যান্য"),
                "ইমেইল / মোবাইল নম্বর"
            )
            else -> Triple(
                "বিল পেমেন্ট",
                listOf("বিদ্যুৎ বিল", "গ্যাস বিল", "পানি বিল", "ইন্টারনেট বিল", "ডিশ/টিভি বিল", "অন্যান্য"),
                "অ্যাকাউন্ট / মিটার নম্বর"
            )
        }
    }

    var selectedType by remember(serviceKey) { mutableStateOf(types.first()) }
    var expanded by remember { mutableStateOf(false) }
    var accountId by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showSuccess by remember { mutableStateOf(false) }

    val amountVal = amountText.toDoubleOrNull() ?: 0.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TelecomTopBar(screenTitle, onBack = onBack, onSupportClick = onSupport)

        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                OutlinedTextField(
                    value = selectedType,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("ধরন") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    types.forEach { t ->
                        DropdownMenuItem(
                            text = { Text(t) },
                            onClick = {
                                selectedType = t
                                expanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = accountId,
                onValueChange = { accountId = it.take(60) },
                label = { Text(accLabel) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("service_account_input")
            )

            AmountInputSection(
                value = amountText,
                onValueChange = { amountText = it },
                label = "টাকার পরিমাণ",
                minAmount = 10.0,
                quickAmounts = listOf(100, 200, 500, 1000),
                testTag = "service_amount_input"
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(200) },
                label = { Text("নোট (ঐচ্ছিক)") },
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (!errorMsg.isNullOrBlank()) {
                Text(errorMsg ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            PrimaryGradientButton(
                text = if (isSubmitting) "পাঠানো হচ্ছে..." else "রিকোয়েস্ট পাঠান",
                enabled = !isSubmitting,
                testTag = "service_submit_button",
                onClick = {
                    val p = profile ?: run {
                        errorMsg = "প্রোফাইল লোড হচ্ছে, অপেক্ষা করুন"
                        return@PrimaryGradientButton
                    }
                    if (accountId.trim().length < 3) {
                        errorMsg = "সঠিক $accLabel দিন"
                        return@PrimaryGradientButton
                    }
                    if (amountVal < 10.0) {
                        errorMsg = "সর্বনিম্ন পরিমাণ ${formatTaka(10.0)}"
                        return@PrimaryGradientButton
                    }
                    isSubmitting = true
                    errorMsg = null
                    scope.launch {
                        val res = viewModel.placeOrder(
                            profile = p,
                            type = "service",
                            title = "$screenTitle - $selectedType",
                            number = accountId.trim(),
                            amount = amountVal,
                            sub = serviceKey,
                            note = note.trim().takeIf { it.isNotEmpty() }
                        )
                        isSubmitting = false
                        if (res.isSuccess) {
                            showSuccess = true
                        } else {
                            errorMsg = res.exceptionOrNull()?.localizedMessage ?: "রিকোয়েস্ট ব্যর্থ হয়েছে"
                        }
                    }
                }
            )
        }
    }

    if (showSuccess) {
        OrderSuccessDialog(
            title = "রিকোয়েস্ট সফল!",
            message = "আপনার রিকোয়েস্ট প্রসেসিং এ আছে।",
            onDismiss = {
                showSuccess = false
                onBack()
            },
            onViewStatement = {
                showSuccess = false
                onNavigateStatement()
            }
        )
    }
}

@Composable
private fun PayMethodSelector(
    selected: String,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PAY_METHODS.forEach { pm ->
            val isSelected = selected == pm.key
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .weight(1f)
                    .border(
                        width = 1.5.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelect(pm.key) }
                    .testTag("pay_method_${pm.key}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(pm.color),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(pm.badge, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = pm.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
