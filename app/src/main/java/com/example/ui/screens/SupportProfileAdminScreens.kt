package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.auth.signOutWithCleanup
import com.example.data.model.AppSettings
import com.example.data.model.TelecomOrder
import com.example.data.model.UserProfile
import com.example.data.model.WalletDeposit
import com.example.ui.components.EmptyStateBox
import com.example.ui.components.PrimaryGradientButton
import com.example.ui.components.TelecomTopBar
import com.example.ui.components.formatTaka
import com.example.ui.components.formatTimestampBn
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandSecondary
import com.example.ui.theme.PoppinsFontFamily
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.viewmodel.TelecomViewModel
import kotlinx.coroutines.launch

@Composable
fun SupportScreen(
    settings: AppSettings,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val items = listOfNotNull(
        settings.linkWhatsapp.takeIf { it.isNotBlank() }?.let { Triple("WhatsApp সাপোর্ট", Icons.Filled.HeadsetMic, Color(0xFF16A34A)) to it },
        settings.linkTelegram.takeIf { it.isNotBlank() }?.let { Triple("Telegram চ্যানেল", Icons.Filled.Send, Color(0xFF229ED9)) to it },
        settings.linkFacebook.takeIf { it.isNotBlank() }?.let { Triple("Facebook পেজ", Icons.Filled.Language, Color(0xFF1877F2)) to it },
        settings.supportPhone.takeIf { it.isNotBlank() }?.let { Triple("কল করুন: $it", Icons.Filled.Call, Color(0xFFF97316)) to "tel:$it" },
        settings.linkWebsite.takeIf { it.isNotBlank() }?.let { Triple("ওয়েবসাইট ভিজিট করুন", Icons.Filled.Language, Color(0xFF0D9488)) to it }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TelecomTopBar("সাপোর্ট", onBack = onBack)

        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.HeadsetMic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(46.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("কীভাবে সাহায্য করতে পারি?", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = settings.supportText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            if (items.isEmpty()) {
                EmptyStateBox(
                    icon = Icons.Filled.HeadsetMic,
                    message = "এডমিন এখনো সাপোর্ট লিংক সেট করেননি"
                )
            } else {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column {
                        items.forEachIndexed { idx, (meta, url) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val finalUrl = if (url.startsWith("http") || url.startsWith("tel:")) url else "https://$url"
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(finalUrl)))
                                        }
                                    }
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(meta.third.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(meta.second, contentDescription = null, tint = meta.third)
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(meta.first, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (idx < items.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(
    profile: UserProfile?,
    settings: AppSettings,
    darkTheme: Boolean,
    isAdmin: Boolean,
    viewModel: TelecomViewModel,
    onToggleTheme: () -> Unit,
    onOpenRefer: () -> Unit,
    onOpenAdmin: () -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var showEditDialog by remember { mutableStateOf(false) }
    var editName by remember { mutableStateOf("") }
    var editPhone by remember { mutableStateOf("") }
    var editError by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Curved Profile Hero
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
                .background(Brush.linearGradient(listOf(BrandPrimary, BrandSecondary)))
                .statusBarsPadding()
                .padding(top = 24.dp, bottom = 68.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = (profile?.name?.firstOrNull()?.uppercase() ?: "U"),
                    fontFamily = PoppinsFontFamily,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.headlineLarge,
                    color = BrandPrimary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = profile?.name?.ifBlank { "MyTelecom ইউজার" } ?: "...",
                fontFamily = PoppinsFontFamily,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
            Text(
                text = profile?.phone?.ifBlank { profile.email } ?: "",
                fontFamily = PoppinsFontFamily,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.9f)
            )
        }

        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .offset(y = (-42).dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Balance Cards
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = formatTaka(profile?.balance ?: 0.0),
                            fontFamily = PoppinsFontFamily,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text("মেইন ব্যালেন্স", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = formatTaka(profile?.bonus ?: 0.0),
                            fontFamily = PoppinsFontFamily,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text("বোনাস ওয়ালেট", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Menu List
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column {
                    ProfileMenuItem(
                        icon = Icons.Filled.Edit,
                        iconColor = Color(0xFF4F46E5),
                        title = "প্রোফাইল এডিট করুন",
                        subtitle = listOfNotNull(profile?.name, profile?.phone?.takeIf { it.isNotBlank() }).joinToString(" • "),
                        onClick = {
                            editName = profile?.name.orEmpty()
                            editPhone = profile?.phone.orEmpty()
                            editError = null
                            showEditDialog = true
                        },
                        testTag = "profile_edit_button"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    ProfileMenuItem(
                        icon = Icons.Filled.Share,
                        iconColor = StatusSuccess,
                        title = "রেফার কোড",
                        subtitle = profile?.refCode.orEmpty(),
                        onClick = onOpenRefer,
                        testTag = "profile_refer_button"
                    )
                    if (isAdmin) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        ProfileMenuItem(
                            icon = Icons.Filled.AdminPanelSettings,
                            iconColor = BrandPrimary,
                            title = "এডমিন প্যানেল",
                            subtitle = "অ্যাড মানি, অর্ডার ও ডাটাবেস সেটআপ",
                            onClick = onOpenAdmin,
                            testTag = "profile_admin_button"
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleTheme() }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF64748B).copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.DarkMode, contentDescription = null, tint = Color(0xFF64748B))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("ডার্ক মোড", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Switch(checked = darkTheme, onCheckedChange = { onToggleTheme() })
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                signOutWithCleanup(credentialManager, scope) {
                                    onSignedOut()
                                }
                            }
                            .padding(16.dp)
                            .testTag("profile_logout_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(StatusError.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = StatusError)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("লগআউট", style = MaterialTheme.typography.titleMedium, color = StatusError)
                    }
                }
            }

            Text(
                text = settings.siteName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { if (!isSaving) showEditDialog = false },
            title = { Text("প্রোফাইল আপডেট") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it.take(60) },
                        label = { Text("আপনার নাম") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editPhone,
                        onValueChange = { editPhone = it.filter(Char::isDigit).take(11) },
                        label = { Text("মোবাইল নম্বর") },
                        placeholder = { Text("01XXXXXXXXX") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!editError.isNullOrBlank()) {
                        Text(editError ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSaving,
                    onClick = {
                        isSaving = true
                        editError = null
                        scope.launch {
                            val res = viewModel.updateProfile(editName, editPhone)
                            isSaving = false
                            if (res.isSuccess) {
                                showEditDialog = false
                            } else {
                                editError = res.exceptionOrNull()?.localizedMessage ?: "আপডেট ব্যর্থ"
                            }
                        }
                    }
                ) {
                    Text(if (isSaving) "সেভ হচ্ছে..." else "সেভ করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!isSaving) showEditDialog = false }) {
                    Text("বাতিল")
                }
            }
        )
    }
}

@Composable
private fun ProfileMenuItem(
    icon: ImageVector,
    iconColor: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconColor)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun AdminPanelScreen(
    settings: AppSettings,
    orders: List<TelecomOrder>,
    deposits: List<WalletDeposit>,
    viewModel: TelecomViewModel,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var tabIdx by remember { mutableStateOf(0) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    var siteName by remember(settings) { mutableStateOf(settings.siteName) }
    var noticeText by remember(settings) { mutableStateOf(settings.noticeText) }
    var payBkash by remember(settings) { mutableStateOf(settings.payBkash) }
    var payNagad by remember(settings) { mutableStateOf(settings.payNagad) }
    var payRocket by remember(settings) { mutableStateOf(settings.payRocket) }
    var payBank by remember(settings) { mutableStateOf(settings.payBank) }
    var supportPhone by remember(settings) { mutableStateOf(settings.supportPhone) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TelecomTopBar("এডমিন প্যানেল", onBack = onBack)

        TabRow(selectedTabIndex = tabIdx, containerColor = MaterialTheme.colorScheme.surface) {
            Tab(selected = tabIdx == 0, onClick = { tabIdx = 0 }, text = { Text("সেটআপ") })
            Tab(selected = tabIdx == 1, onClick = { tabIdx = 1 }, text = { Text("ডিপোজিট (${deposits.count { it.status == "pending" }})") })
            Tab(selected = tabIdx == 2, onClick = { tabIdx = 2 }, text = { Text("অর্ডার (${orders.count { it.status == "pending" }})") })
        }

        if (!statusBanner.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = statusBanner ?: "",
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        when (tabIdx) {
            0 -> {
                Column(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PrimaryGradientButton(
                        text = if (busy) "কাজ চলছে..." else "ডিফল্ট অপারেটর ও অফার সিড করুন",
                        enabled = !busy,
                        testTag = "admin_seed_button",
                        onClick = {
                            busy = true
                            scope.launch {
                                val res = viewModel.seedDefaultCatalog()
                                busy = false
                                statusBanner = if (res.isSuccess) "ডাটাবেসে ডিফল্ট অপারেটর, অফার ও ব্যানার যোগ হয়েছে!" else res.exceptionOrNull()?.localizedMessage
                            }
                        }
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("অ্যাপ ও পেমেন্ট কনফিগারেশন", style = MaterialTheme.typography.titleMedium)

                    OutlinedTextField(value = siteName, onValueChange = { siteName = it }, label = { Text("অ্যাপের নাম") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = noticeText, onValueChange = { noticeText = it }, label = { Text("নোটিশ টেক্সট") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = payBkash, onValueChange = { payBkash = it }, label = { Text("বিকাশ নম্বর") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = payNagad, onValueChange = { payNagad = it }, label = { Text("নগদ নম্বর") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = payRocket, onValueChange = { payRocket = it }, label = { Text("রকেট নম্বর") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = payBank, onValueChange = { payBank = it }, label = { Text("ব্যাংক তথ্য") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = supportPhone, onValueChange = { supportPhone = it }, label = { Text("সাপোর্ট ফোন") }, modifier = Modifier.fillMaxWidth())

                    Button(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                val updated = settings.copy(
                                    siteName = siteName,
                                    noticeText = noticeText,
                                    payBkash = payBkash,
                                    payNagad = payNagad,
                                    payRocket = payRocket,
                                    payBank = payBank,
                                    supportPhone = supportPhone
                                )
                                val res = viewModel.saveAppSettings(updated)
                                busy = false
                                statusBanner = if (res.isSuccess) "সেটিংস সেভ হয়েছে!" else res.exceptionOrNull()?.localizedMessage
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("সেটিংস সেভ করুন")
                    }
                }
            }
            1 -> {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(deposits, key = { it.id }) { dep ->
                        Card(shape = RoundedCornerShape(16.dp)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${dep.method.uppercase()} • ${dep.trxId}", fontWeight = FontWeight.Bold)
                                    Text(formatTaka(dep.amount), fontFamily = PoppinsFontFamily, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                                Text("প্রেরক: ${dep.fromNumber} • স্ট্যাটাস: ${dep.status}", style = MaterialTheme.typography.bodyMedium)
                                Text(formatTimestampBn(dep.createdAt), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (dep.status == "pending") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            enabled = !busy,
                                            onClick = {
                                                busy = true
                                                scope.launch {
                                                    val res = viewModel.approveDeposit(dep)
                                                    busy = false
                                                    statusBanner = if (res.isSuccess) "ডিপোজিট অনুমোদিত ও ব্যালেন্স যোগ হয়েছে" else res.exceptionOrNull()?.localizedMessage
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("অনুমোদন") }
                                        OutlinedButton(
                                            enabled = !busy,
                                            onClick = {
                                                busy = true
                                                scope.launch {
                                                    val res = viewModel.rejectDeposit(dep)
                                                    busy = false
                                                    statusBanner = if (res.isSuccess) "ডিপোজিট বাতিল হয়েছে" else res.exceptionOrNull()?.localizedMessage
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("বাতিল", color = StatusError) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(orders, key = { it.id }) { ord ->
                        Card(shape = RoundedCornerShape(16.dp)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(ord.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    Text(formatTaka(ord.total), fontFamily = PoppinsFontFamily, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                                Text("নম্বর/আইডি: ${ord.number} • স্ট্যাটাস: ${ord.status}", style = MaterialTheme.typography.bodyMedium)
                                Text(formatTimestampBn(ord.createdAt), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (ord.status == "pending") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            enabled = !busy,
                                            onClick = {
                                                busy = true
                                                scope.launch {
                                                    val res = viewModel.approveOrder(ord)
                                                    busy = false
                                                    statusBanner = if (res.isSuccess) "অর্ডার সম্পন্ন করা হয়েছে" else res.exceptionOrNull()?.localizedMessage
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("সম্পন্ন") }
                                        OutlinedButton(
                                            enabled = !busy,
                                            onClick = {
                                                busy = true
                                                scope.launch {
                                                    val res = viewModel.rejectOrderWithRefund(ord)
                                                    busy = false
                                                    statusBanner = if (res.isSuccess) "অর্ডার বাতিল ও ব্যালেন্স রিফান্ড হয়েছে" else res.exceptionOrNull()?.localizedMessage
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("রিফান্ডসহ বাতিল", color = StatusError) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
