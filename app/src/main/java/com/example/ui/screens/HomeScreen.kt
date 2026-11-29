package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.AppSettings
import com.example.data.model.BonusCampaign
import com.example.data.model.PromoBanner
import com.example.data.model.TelecomOperator
import com.example.data.model.UserProfile
import com.example.ui.components.OperatorLogoBadge
import com.example.ui.components.PromoHighlightBanner
import com.example.ui.components.formatTaka
import com.example.ui.components.parseColorSafe
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandSecondary
import com.example.ui.theme.PoppinsFontFamily

private data class HomeFeatureItem(
    val title: String,
    val icon: ImageVector,
    val color: Color,
    val route: String,
    val isExtra: Boolean = false
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    profile: UserProfile?,
    settings: AppSettings,
    operators: List<TelecomOperator>,
    banners: List<PromoBanner>,
    campaigns: List<BonusCampaign>,
    balanceVisible: Boolean,
    isAdmin: Boolean,
    onToggleBalance: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    var moreExpanded by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }

    val primary = parseColorSafe(settings.primaryColor, BrandPrimary)
    val secondary = parseColorSafe(settings.secondaryColor, BrandSecondary)

    val mainFeatures = remember {
        listOf(
            HomeFeatureItem("সেন্ড মানি", Icons.Filled.SwapHoriz, Color(0xFFE5126F), "send"),
            HomeFeatureItem("মোবাইল রিচার্জ", Icons.Filled.PhoneAndroid, Color(0xFF16A34A), "recharge"),
            HomeFeatureItem("ক্যাশ আউট", Icons.Filled.Payments, Color(0xFF0EA5E9), "cashout"),
            HomeFeatureItem("অ্যাড মানি", Icons.Filled.AccountBalanceWallet, Color(0xFF7C3AED), "deposit"),
            HomeFeatureItem("পে বিল", Icons.Filled.Lightbulb, Color(0xFFF59E0B), "service/bill"),
            HomeFeatureItem("স্পেশাল অফার", Icons.Filled.CardGiftcard, Color(0xFFEC4899), "offers"),
            HomeFeatureItem("পার্টনার", Icons.Filled.Share, Color(0xFF4F46E5), "refer"),
            HomeFeatureItem("মাই ইউজার", Icons.Filled.Group, Color(0xFF06B6D4), "myusers")
        )
    }

    val extraFeatures = remember {
        listOf(
            HomeFeatureItem("গেম টপ-আপ", Icons.Filled.SportsEsports, Color(0xFFEF4444), "service/game", true),
            HomeFeatureItem("গিফট কার্ড", Icons.Filled.LocalOffer, Color(0xFF14B8A6), "service/gift", true),
            HomeFeatureItem("সাপোর্ট", Icons.Filled.HeadsetMic, Color(0xFFF97316), "support", true),
            HomeFeatureItem("স্টেটমেন্ট", Icons.AutoMirrored.Filled.ListAlt, Color(0xFF64748B), "statement", true)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
        ) {
            // Gradient Hero Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
                    .background(Brush.linearGradient(listOf(primary, secondary)))
                    .statusBarsPadding()
                    .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 78.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Avatar
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(2.5.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                            .clickable { onNavigate("profile") }
                            .testTag("home_avatar_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = (profile?.name?.firstOrNull()?.uppercase() ?: "U"),
                            color = primary,
                            fontFamily = PoppinsFontFamily,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile?.name?.ifBlank { "স্বাগতম" } ?: "লোড হচ্ছে...",
                            fontFamily = PoppinsFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        // Tap to reveal balance pill
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color.White,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .clickable { onToggleBalance() }
                                .testTag("home_balance_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                val balText = if (balanceVisible && profile != null) {
                                    buildString {
                                        append(formatTaka(profile.balance))
                                        if (profile.bonus > 0) append(" + ${formatTaka(profile.bonus)}")
                                    }
                                } else {
                                    "ট্যাপ করে ব্যালেন্স দেখুন"
                                }
                                Text(
                                    text = balText,
                                    color = primary,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = if (balanceVisible) PoppinsFontFamily else null,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Bell button
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { showNotifications = true }
                            .testTag("home_bell_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Notifications,
                            contentDescription = "নোটিফিকেশন",
                            tint = primary,
                            modifier = Modifier.size(22.dp)
                        )
                        if (campaigns.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF4D4D))
                            )
                        }
                    }
                }
            }

            // Overlapping Feature Grid Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .offset(y = (-54).dp)
            ) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 18.dp)
                    ) {
                        FeatureRow(mainFeatures.subList(0, 4), onNavigate)
                        Spacer(modifier = Modifier.height(14.dp))
                        FeatureRow(mainFeatures.subList(4, 8), onNavigate)

                        AnimatedVisibility(visible = moreExpanded) {
                            Column {
                                Spacer(modifier = Modifier.height(14.dp))
                                FeatureRow(extraFeatures, onNavigate)
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }

                // Expand pill button at bottom center
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = 14.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(99.dp))
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { moreExpanded = !moreExpanded }
                        .testTag("home_more_features_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (moreExpanded) "কম দেখুন" else "আরো দেখুন",
                            color = primary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (moreExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Admin Banner if verified admin
            if (isAdmin) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 10.dp)
                        .offset(y = (-24).dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onNavigate("admin") }
                        .testTag("home_admin_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "এডমিন প্যানেল সক্রিয়",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "অর্ডার, অ্যাড মানি, অফার ও সেটিংস ম্যানেজ করতে ট্যাপ করুন",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            // Notice Marquee
            if (settings.noticeText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = primary.copy(alpha = 0.08f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .offset(y = (-22).dp)
                        .border(1.dp, primary.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Campaign,
                            contentDescription = "নোটিশ",
                            tint = primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = settings.noticeText,
                            color = primary,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier
                                .weight(1f)
                                .basicMarquee()
                        )
                    }
                }
            }

            // Promo Banner Slider
            if (banners.isNotEmpty()) {
                val pagerState = rememberPagerState(pageCount = { banners.size })
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .offset(y = (-8).dp)
                ) {
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(0.dp),
                        pageSpacing = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(144.dp)
                    ) { page ->
                        val banner = banners[page]
                        BannerCard(
                            banner = banner,
                            primary = primary,
                            secondary = secondary,
                            onClick = {
                                when (banner.linkType) {
                                    "offers" -> onNavigate("offers")
                                    "operator" -> if (banner.linkValue.isNotBlank()) onNavigate("offers/${banner.linkValue}")
                                    "deposit" -> onNavigate("deposit")
                                    "refer" -> onNavigate("refer")
                                    "recharge" -> onNavigate("recharge")
                                    "url" -> if (banner.linkValue.isNotBlank()) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(banner.linkValue)))
                                        }
                                    }
                                }
                            }
                        )
                    }
                    if (banners.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            repeat(banners.size) { idx ->
                                val selected = pagerState.currentPage == idx
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 3.dp)
                                        .height(6.dp)
                                        .width(if (selected) 18.dp else 6.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(if (selected) primary else primary.copy(alpha = 0.25f))
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Quick Social / Support Links (if configured)
            val quickLinks = listOfNotNull(
                settings.linkTelegram.takeIf { it.isNotBlank() }?.let { Triple("Telegram", Icons.Filled.Send, Color(0xFF229ED9)) to it },
                settings.linkWhatsapp.takeIf { it.isNotBlank() }?.let { Triple("WhatsApp", Icons.Filled.HeadsetMic, Color(0xFF16A34A)) to it },
                settings.linkWebsite.takeIf { it.isNotBlank() }?.let { Triple("Website", Icons.Filled.Language, Color(0xFF0D9488)) to it },
                settings.linkAgent.takeIf { it.isNotBlank() }?.let { Triple("Agent", Icons.Filled.HeadsetMic, Color(0xFFEA580C)) to it }
            )
            if (quickLinks.isNotEmpty()) {
                Text(
                    text = "কুইক ফিচারসমূহ",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                )
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        quickLinks.take(4).forEach { (meta, url) ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        val finalUrl = if (url.startsWith("http")) url else "https://$url"
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(finalUrl)))
                                        }
                                    }
                                    .padding(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(meta.third.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(meta.second, contentDescription = meta.first, tint = meta.third)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(meta.first, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            // Partners / Operators Section
            if (operators.isNotEmpty()) {
                Text(
                    text = "অপারেটর (Partners)",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp)) {
                        operators.take(8).chunked(4).forEachIndexed { rowIdx, rowOps ->
                            if (rowIdx > 0) Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                rowOps.forEach { op ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onNavigate("offers/${op.id}") }
                                            .padding(4.dp)
                                    ) {
                                        OperatorLogoBadge(
                                            logoUrl = op.logoUrl,
                                            name = op.name,
                                            colorHex = op.colorHex,
                                            size = 46.dp
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = op.shortName.ifBlank { op.name },
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNotifications) {
        AlertDialog(
            onDismissRequest = { showNotifications = false },
            title = { Text("নোটিফিকেশন ও অফার", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (settings.noticeText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = primary.copy(alpha = 0.08f)
                        ) {
                            Text(
                                text = settings.noticeText,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    if (campaigns.isEmpty()) {
                        Text(
                            text = "নতুন কোনো বোনাস ক্যাম্পেইন নেই।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        campaigns.forEach { c ->
                            val bonusText = if (c.valueType == "fixed") formatTaka(c.value) else "${c.value.toInt()}%"
                            val typeLabel = if (c.type == "deposit") "অ্যাড মানি" else "রিচার্জ"
                            PromoHighlightBanner("${c.name}: $typeLabel-এ $bonusText বোনাস!")
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showNotifications = false }) {
                    Text("বন্ধ করুন")
                }
            }
        )
    }
}

@Composable
private fun FeatureRow(
    items: List<HomeFeatureItem>,
    onNavigate: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        items.forEach { item ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onNavigate(item.route) }
                    .padding(horizontal = 2.dp, vertical = 4.dp)
                    .testTag("feature_${item.route}")
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(item.color.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.title,
                        tint = item.color,
                        modifier = Modifier.size(25.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BannerCard(
    banner: PromoBanner,
    primary: Color,
    secondary: Color,
    onClick: () -> Unit
) {
    val c1 = parseColorSafe(banner.bg1, primary)
    val c2 = parseColorSafe(banner.bg2, secondary)
    Card(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxSize()
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(listOf(c1, c2)))
        ) {
            if (banner.imageUrl.isNotBlank()) {
                AsyncImage(
                    model = banner.imageUrl,
                    contentDescription = banner.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = banner.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    if (banner.subtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = banner.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 2
                        )
                    }
                    if (banner.buttonText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color.White
                        ) {
                            Text(
                                text = banner.buttonText,
                                color = Color(0xFF1D1F2B),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
