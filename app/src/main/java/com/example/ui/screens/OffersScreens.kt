package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.BonusCampaign
import com.example.data.model.TelecomOffer
import com.example.data.model.TelecomOperator
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateBox
import com.example.ui.components.OperatorLogoBadge
import com.example.ui.components.OrderSuccessDialog
import com.example.ui.components.PrimaryGradientButton
import com.example.ui.components.PromoHighlightBanner
import com.example.ui.components.TelecomTopBar
import com.example.ui.components.formatTaka
import com.example.ui.theme.PoppinsFontFamily
import com.example.ui.theme.StatusSuccess
import com.example.ui.viewmodel.TelecomViewModel
import kotlinx.coroutines.launch

@Composable
fun OperatorsScreen(
    operators: List<TelecomOperator>,
    onBack: () -> Unit,
    onSupport: () -> Unit,
    onSelectOperator: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TelecomTopBar(
            title = "স্পেশাল অফার",
            subtitle = "আপনার পছন্দের অপারেটর বেছে নিন",
            onBack = onBack,
            onSupportClick = onSupport
        )

        if (operators.isEmpty()) {
            EmptyStateBox(
                icon = Icons.Filled.CardGiftcard,
                message = "এখনো কোনো অপারেটর যোগ করা হয়নি।\nএডমিন অপারেটর যোগ করলে এখানে দেখাবে।"
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
            ) {
                items(operators, key = { it.id }) { op ->
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectOperator(op.id) }
                            .testTag("operator_card_${op.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            OperatorLogoBadge(
                                logoUrl = op.logoUrl,
                                name = op.name,
                                colorHex = op.colorHex,
                                size = 48.dp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = op.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = PoppinsFontFamily,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfferListScreen(
    operatorId: String,
    operators: List<TelecomOperator>,
    offers: List<TelecomOffer>,
    campaigns: List<BonusCampaign>,
    profile: UserProfile?,
    viewModel: TelecomViewModel,
    onBack: () -> Unit,
    onSupport: () -> Unit,
    onNavigateStatement: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val operator = operators.find { it.id == operatorId }
    val opOffers = remember(offers, operatorId) { offers.filter { it.operatorId == operatorId } }

    val categories = remember {
        listOf("all" to "সকল অফার", "internet" to "ইন্টারনেট", "minute" to "মিনিট", "bundle" to "বান্ডেল")
    }
    var selectedCatIdx by remember { mutableStateOf(0) }
    var selectedValidity by remember { mutableStateOf("all") }

    val validities = remember(opOffers) {
        opOffers.map { it.validityLabel }.filter { it.isNotBlank() }.distinct()
    }
    val selectedCategory = categories[selectedCatIdx].first
    val filteredOffers = remember(opOffers, selectedCategory, selectedValidity) {
        opOffers.filter {
            (selectedCategory == "all" || it.category == selectedCategory) &&
                (selectedValidity == "all" || it.validityLabel == selectedValidity)
        }
    }

    var activeOffer by remember { mutableStateOf<TelecomOffer?>(null) }
    var recipientNumber by remember { mutableStateOf(profile?.phone ?: "") }
    var isSubmitting by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var showSuccess by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TelecomTopBar(
            title = operator?.name ?: "অফারসমূহ",
            onBack = onBack,
            onSupportClick = onSupport
        )

        TabRow(
            selectedTabIndex = selectedCatIdx,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            categories.forEachIndexed { idx, (_, label) ->
                Tab(
                    selected = selectedCatIdx == idx,
                    onClick = { selectedCatIdx = idx },
                    text = { Text(label, maxLines = 1) }
                )
            }
        }

        if (validities.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedValidity == "all",
                    onClick = { selectedValidity = "all" },
                    label = { Text("সকল মেয়াদ") }
                )
                validities.forEach { v ->
                    FilterChip(
                        selected = selectedValidity == v,
                        onClick = { selectedValidity = v },
                        label = { Text(v) }
                    )
                }
            }
        }

        if (filteredOffers.isEmpty()) {
            EmptyStateBox(
                icon = Icons.Filled.CardGiftcard,
                message = "এই ক্যাটাগরিতে কোনো অফার নেই"
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
            ) {
                items(filteredOffers, key = { it.id }) { offer ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .clickable {
                                recipientNumber = profile?.phone ?: ""
                                formError = null
                                activeOffer = offer
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("offer_row_${offer.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OperatorLogoBadge(
                            logoUrl = operator?.logoUrl.orEmpty(),
                            name = operator?.name ?: "O",
                            colorHex = operator?.colorHex ?: "#E5126F",
                            size = 38.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = offer.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (offer.regularPrice > 0) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "রেগুলার মূল্য: ${formatTaka(offer.regularPrice)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (offer.tag.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primary
                                ) {
                                    Text(
                                        text = offer.tag,
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatTaka(offer.price),
                                fontFamily = PoppinsFontFamily,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (offer.regularPrice > offer.price) {
                                Text(
                                    text = "সাশ্রয় ${formatTaka(offer.regularPrice - offer.price)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StatusSuccess,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                }
            }
        }
    }

    val offerToBuy = activeOffer
    if (offerToBuy != null) {
        ModalBottomSheet(onDismissRequest = { if (!isSubmitting) activeOffer = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(offerToBuy.title, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = listOfNotNull(operator?.name, offerToBuy.validityLabel.takeIf { it.isNotBlank() }).joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (offerToBuy.note.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                    ) {
                        Text(
                            text = offerToBuy.note,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                val match = viewModel.bestCampaign(campaigns, "recharge", offerToBuy.price, operatorId = offerToBuy.operatorId)
                if (match != null) {
                    PromoHighlightBanner("${match.campaign.name}: কিনলেই ${formatTaka(match.bonusAmount)} ক্যাশব্যাক!")
                }

                OutlinedTextField(
                    value = recipientNumber,
                    onValueChange = { recipientNumber = it.filter(Char::isDigit).take(11) },
                    label = { Text("${operator?.name ?: "মোবাইল"} নম্বর") },
                    placeholder = { Text("01XXXXXXXXX") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("offer_phone_input")
                )

                val available = (profile?.balance ?: 0.0) + (profile?.bonus ?: 0.0)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("অফার মূল্য")
                            Text(formatTaka(offerToBuy.price), fontFamily = PoppinsFontFamily, fontWeight = FontWeight.Bold)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("আপনার ব্যালেন্স")
                            Text(formatTaka(available), fontFamily = PoppinsFontFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (!formError.isNullOrBlank()) {
                    Text(
                        text = formError ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                PrimaryGradientButton(
                    text = if (isSubmitting) "অর্ডার হচ্ছে..." else "অফারটি কিনুন",
                    enabled = !isSubmitting,
                    testTag = "offer_confirm_button",
                    onClick = {
                        val currentProfile = profile
                        if (currentProfile == null) {
                            formError = "প্রোফাইল লোড হচ্ছে, একটু অপেক্ষা করুন"
                            return@PrimaryGradientButton
                        }
                        if (!recipientNumber.matches(Regex("^01[3-9]\\d{8}$"))) {
                            formError = "সঠিক ১১ সংখ্যার মোবাইল নম্বর দিন (01XXXXXXXXX)"
                            return@PrimaryGradientButton
                        }
                        isSubmitting = true
                        formError = null
                        scope.launch {
                            val res = viewModel.placeOrder(
                                profile = currentProfile,
                                type = "offer",
                                title = offerToBuy.title,
                                number = recipientNumber,
                                amount = offerToBuy.price,
                                operatorName = operator?.name,
                                offerId = offerToBuy.id
                            )
                            isSubmitting = false
                            if (res.isSuccess) {
                                activeOffer = null
                                showSuccess = true
                            } else {
                                formError = res.exceptionOrNull()?.localizedMessage ?: "অর্ডার সম্পন্ন করা যায়নি"
                            }
                        }
                    }
                )
            }
        }
    }

    if (showSuccess) {
        OrderSuccessDialog(
            title = "অর্ডার সফল!",
            message = "আপনার অফারটি প্রসেসিং এ আছে। কিছুক্ষণের মধ্যে অ্যাক্টিভ হবে।",
            onDismiss = { showSuccess = false },
            onViewStatement = {
                showSuccess = false
                onNavigateStatement()
            }
        )
    }
}
