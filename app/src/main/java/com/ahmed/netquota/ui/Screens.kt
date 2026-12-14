package com.ahmed.netquota.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmed.netquota.AppViewModel
import com.ahmed.netquota.LocaleManager
import com.ahmed.netquota.R
import com.ahmed.netquota.cloud.MemberInfo
import com.ahmed.netquota.data.HomeNetwork
import com.ahmed.netquota.data.QuotaLogic
import com.ahmed.netquota.member.NetUtil
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun fmtBytes(bytes: Long): String = QuotaLogic.formatBytes(
    bytes, stringResource(R.string.gb), stringResource(R.string.mb)
)

@Composable
fun AppRoot(vm: AppViewModel) {
    val policy by vm.policy.collectAsState()
    val busy by vm.busy.collectAsState()
    val errorRes by vm.errorRes.collectAsState()
    val infoRes by vm.infoRes.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val errorText = errorRes?.let { stringResource(it) }
    val infoText = infoRes?.let { stringResource(it) }
    LaunchedEffect(errorText, infoText) {
        val msg = errorText ?: infoText
        if (msg != null) {
            snackbar.showSnackbar(msg)
            vm.clearMessages()
        }
    }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Box(
            Modifier.fillMaxSize().background(BgCool).padding(padding)
        ) {
            when {
                policy == null || policy!!.role.isBlank() -> WelcomeScreen(vm)
                policy!!.role == "admin" -> AdminScreen(vm)
                else -> MemberScreen(vm)
            }
            if (busy) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
        }
    }
}

@Composable
private fun FirebaseBanner(vm: AppViewModel) {
    if (!vm.cloudPlaceholder) return
    Card(
        colors = CardDefaults.cardColors(containerColor = AmberTint),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.firebase_setup_title), fontWeight = FontWeight.Bold, color = AmberWarn)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.firebase_setup_body), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun AppCard(content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, LineColor, RoundedCornerShape(16.dp))
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun WelcomeScreen(vm: AppViewModel) {
    var name by remember { mutableStateOf("") }
    var isAdmin by remember { mutableStateOf(true) }
    var resetDay by remember { mutableIntStateOf(1) }
    var code by remember { mutableStateOf("") }
    LazyColumn(
        Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.tagline), color = Muted)
        }
        item { FirebaseBanner(vm) }
        item {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text(stringResource(R.string.your_name)) },
                placeholder = { Text(stringResource(R.string.name_hint)) },
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
        }
        item {
            Text(stringResource(R.string.role_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            RoleCard(
                title = stringResource(R.string.role_admin),
                desc = stringResource(R.string.role_admin_desc),
                selected = isAdmin
            ) { isAdmin = true }
            Spacer(Modifier.height(8.dp))
            RoleCard(
                title = stringResource(R.string.role_member),
                desc = stringResource(R.string.role_member_desc),
                selected = !isAdmin
            ) { isAdmin = false }
        }
        if (isAdmin) {
            item {
                AppCard {
                    Text(stringResource(R.string.reset_day), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.reset_day_desc), color = Muted, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.day_of_month, resetDay), fontWeight = FontWeight.Bold, color = PrimaryBlue)
                    Slider(
                        value = resetDay.toFloat(),
                        onValueChange = { resetDay = it.toInt().coerceIn(1, 28) },
                        valueRange = 1f..28f, steps = 26
                    )
                }
            }
            item {
                Button(
                    onClick = { vm.createRoomAsAdmin(name, resetDay) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text(stringResource(R.string.create_room)) }
            }
        } else {
            item {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter { c -> c.isDigit() }.take(6) },
                    label = { Text(stringResource(R.string.join_room)) },
                    placeholder = { Text(stringResource(R.string.join_code_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
            }
            item {
                Button(
                    onClick = { vm.joinRoomAsMember(name, code) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text(stringResource(R.string.join)) }
            }
        }
        item { HonestCard() }
        item { LanguageRow() }
    }
}

@Composable
private fun RoleCard(title: String, desc: String, selected: Boolean, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = if (selected) SkyTint else CardWhite),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
            .border(if (selected) 2.dp else 1.dp, if (selected) PrimaryBlue else LineColor, RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(desc, color = Muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun HonestCard() {
    AppCard {
        Text(stringResource(R.string.honest_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.honest_body), color = Muted, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LanguageRow() {
    val context = LocalContext.current
    val current = LocaleManager.currentLanguage(context)
    AppCard {
        Text(stringResource(R.string.language), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LanguageChip("العربية", current == "ar") {
                LocaleManager.setLanguage(context, "ar")
                (context as? Activity)?.recreate()
            }
            LanguageChip("English", current == "en") {
                LocaleManager.setLanguage(context, "en")
                (context as? Activity)?.recreate()
            }
        }
    }
}

@Composable
private fun LanguageChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(20.dp))
            .background(if (selected) PrimaryBlue else SkyTint)
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Text(label, color = if (selected) Color.White else PrimaryBlue, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AdminScreen(vm: AppViewModel) {
    val policy by vm.policy.collectAsState()
    val room by vm.room.collectAsState()
    val members by vm.members.collectAsState()
    var manualSsid by remember { mutableStateOf("") }
    var manualBssid by remember { mutableStateOf("") }
    var quotaTarget by remember { mutableStateOf<MemberInfo?>(null) }
    var showLeave by remember { mutableStateOf(false) }
    val p = policy ?: return
    val networks = room?.homeNetworks ?: p.homeNetworks
    val resetDay = room?.resetDay ?: p.resetDay

    LazyColumn(
        Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(stringResource(R.string.admin_dashboard), style = MaterialTheme.typography.headlineMedium)
            Text(p.name, color = Muted)
        }
        item { FirebaseBanner(vm) }
        item {
            AppCard {
                Text(stringResource(R.string.room_code), color = Muted, style = MaterialTheme.typography.bodyMedium)
                Text(p.roomCode, fontSize = 40.sp, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                Text(stringResource(R.string.room_code_share), color = Muted, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.reset_day_format, resetDay), fontWeight = FontWeight.SemiBold)
                var day by remember(resetDay) { mutableIntStateOf(resetDay) }
                Slider(
                    value = day.toFloat(),
                    onValueChange = { day = it.toInt().coerceIn(1, 28) },
                    onValueChangeFinished = { vm.setResetDay(day) },
                    valueRange = 1f..28f, steps = 26
                )
            }
        }
        item {
            AppCard {
                Text(stringResource(R.string.home_networks), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.home_networks_desc), color = Muted, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                if (networks.isEmpty()) {
                    Text(stringResource(R.string.no_home_networks), color = AmberWarn)
                }
                networks.forEach { net ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(net.ssid, fontWeight = FontWeight.SemiBold)
                            if (net.bssid.isNotBlank()) {
                                Text(net.bssid, color = Muted, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        TextButton(onClick = { vm.removeNetwork(net) }) {
                            Text(stringResource(R.string.delete), color = RedBlock)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                LocationPermissionGate {
                    Button(
                        onClick = { vm.addCurrentNetwork() },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text(stringResource(R.string.add_current_network)) }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = manualSsid, onValueChange = { manualSsid = it },
                    label = { Text(stringResource(R.string.ssid_hint)) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = manualBssid, onValueChange = { manualBssid = it },
                    label = { Text(stringResource(R.string.bssid_hint)) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        vm.addManualNetwork(manualSsid, manualBssid)
                        manualSsid = ""; manualBssid = ""
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) { Text(stringResource(R.string.add_network_manual)) }
            }
        }
        item {
            Text(
                stringResource(R.string.members) + " • " + stringResource(R.string.members_count, members.size),
                style = MaterialTheme.typography.titleLarge
            )
            if (members.isEmpty()) {
                Text(stringResource(R.string.no_members_yet), color = Muted)
            }
        }
        items(members, key = { it.uid }) { member ->
            MemberCard(
                member = member,
                onToggleBlock = { vm.toggleMemberBlocked(member) },
                onEditQuota = { quotaTarget = member }
            )
        }
        item { HonestCard() }
        item { LanguageRow() }
        item {
            OutlinedButton(
                onClick = { showLeave = true },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text(stringResource(R.string.leave_room), color = RedBlock) }
        }
    }

    quotaTarget?.let { target ->
        QuotaDialog(
            member = target,
            onDismiss = { quotaTarget = null },
            onSave = { gb ->
                vm.setMemberQuota(target, gb)
                quotaTarget = null
            }
        )
    }
    if (showLeave) {
        AlertDialog(
            onDismissRequest = { showLeave = false },
            title = { Text(stringResource(R.string.leave_room)) },
            text = { Text(stringResource(R.string.leave_room_confirm)) },
            confirmButton = {
                TextButton(onClick = { showLeave = false; vm.leaveRoom() }) {
                    Text(stringResource(R.string.leave_room), color = RedBlock)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeave = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun MemberCard(member: MemberInfo, onToggleBlock: () -> Unit, onEditQuota: () -> Unit) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(12.dp).clip(CircleShape)
                    .background(if (member.online) GreenOk else Muted)
            )
            Spacer(Modifier.width(8.dp))
            Text(member.name.ifBlank { "—" }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                stringResource(if (member.online) R.string.online else R.string.offline),
                color = if (member.online) GreenOk else Muted,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        if (!member.online && member.lastSeen > 0) {
            val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.US)
            Text(
                stringResource(R.string.last_seen_format, fmt.format(Date(member.lastSeen))),
                color = Muted, style = MaterialTheme.typography.bodyMedium
            )
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { QuotaLogic.fraction(member.usedBytes, member.quotaBytes) },
            modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
            color = when {
                member.blocked || member.exhausted -> RedBlock
                QuotaLogic.fraction(member.usedBytes, member.quotaBytes) > 0.85f -> AmberWarn
                else -> SkyAccent
            },
            trackColor = LineColor
        )
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.used_of, fmtBytes(member.usedBytes), fmtBytes(member.quotaBytes)),
                modifier = Modifier.weight(1f)
            )
            Text(
                stringResource(
                    R.string.remaining_format,
                    fmtBytes(QuotaLogic.remaining(member.usedBytes, member.quotaBytes))
                ),
                color = Muted
            )
        }
        val flags = mutableListOf<String>()
        if (member.blocked) flags += stringResource(R.string.blocked)
        if (member.exhausted) flags += stringResource(R.string.quota_exhausted)
        if (!member.usageAccess) flags += stringResource(R.string.usage_access_off)
        if (!member.vpnConsent) flags += stringResource(R.string.vpn_consent_off)
        if (flags.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(flags.joinToString(" • "), color = AmberWarn, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onToggleBlock,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (member.blocked) GreenOk else RedBlock
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(46.dp)
            ) {
                Text(stringResource(if (member.blocked) R.string.unblock else R.string.block))
            }
            OutlinedButton(
                onClick = onEditQuota,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(46.dp)
            ) { Text(stringResource(R.string.edit_quota)) }
        }
    }
}

@Composable
private fun QuotaDialog(member: MemberInfo, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var text by remember {
        mutableStateOf(
            if (member.quotaBytes > 0) {
                String.format(Locale.US, "%.1f", member.quotaBytes.toDouble() / QuotaLogic.GB)
            } else ""
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.quota_for_format, member.name)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text(stringResource(R.string.quota_gb)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text.toDoubleOrNull() ?: 0.0) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun MemberScreen(vm: AppViewModel) {
    val policy by vm.policy.collectAsState()
    var showLeave by remember { mutableStateOf(false) }
    val p = policy ?: return
    val exhausted = p.exhausted

    LazyColumn(
        Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(stringResource(R.string.my_quota), style = MaterialTheme.typography.headlineMedium)
            Text(p.name + " • " + stringResource(R.string.room_code) + " " + p.roomCode, color = Muted)
        }
        item { FirebaseBanner(vm) }
        item {
            val statusColor = when {
                p.blocked || exhausted -> RedBlock
                else -> GreenOk
            }
            val statusBg = when {
                p.blocked || exhausted -> RedTint
                else -> GreenTint
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = statusBg),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        stringResource(
                            when {
                                p.blocked -> R.string.status_blocked
                                exhausted -> R.string.status_exhausted
                                else -> R.string.status_ok
                            }
                        ),
                        color = statusColor, fontWeight = FontWeight.Bold, fontSize = 18.sp
                    )
                    if (p.blocked || exhausted) {
                        Text(
                            stringResource(R.string.sync_window_note),
                            color = Muted, style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
        item {
            AppCard {
                Text(stringResource(R.string.period_usage_note), color = Muted, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { QuotaLogic.fraction(p.usedBytes, p.quotaBytes) },
                    modifier = Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)),
                    color = if (exhausted) RedBlock else SkyAccent,
                    trackColor = LineColor
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.used), color = Muted, style = MaterialTheme.typography.bodyMedium)
                        Text(fmtBytes(p.usedBytes), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                    Column {
                        Text(
                            stringResource(R.string.remaining_format, fmtBytes(QuotaLogic.remaining(p.usedBytes, p.quotaBytes))),
                            fontWeight = FontWeight.Bold, fontSize = 20.sp, color = PrimaryBlue
                        )
                        Text(
                            stringResource(R.string.used_of, fmtBytes(p.usedBytes), fmtBytes(p.quotaBytes)),
                            color = Muted, style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.reset_day_format, p.resetDay), color = Muted)
                Text(stringResource(R.string.counting_note), color = Muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item { PermissionsCard() }
        item { HonestCard() }
        item { LanguageRow() }
        item {
            OutlinedButton(
                onClick = { showLeave = true },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text(stringResource(R.string.leave_room), color = RedBlock) }
        }
    }
    if (showLeave) {
        AlertDialog(
            onDismissRequest = { showLeave = false },
            title = { Text(stringResource(R.string.leave_room)) },
            text = { Text(stringResource(R.string.leave_room_confirm)) },
            confirmButton = {
                TextButton(onClick = { showLeave = false; vm.leaveRoom() }) {
                    Text(stringResource(R.string.leave_room), color = RedBlock)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeave = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

/** Ensures fine-location permission before reading SSID; renders content either way. */
@Composable
private fun LocationPermissionGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted = it }
    if (!granted) {
        OutlinedButton(
            onClick = { launcher.launch(Manifest.permission.ACCESS_FINE_LOCATION) },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(12.dp)
        ) { Text(stringResource(R.string.perm_location) + " — " + stringResource(R.string.grant)) }
        Spacer(Modifier.height(8.dp))
    }
    content()
}

@Composable
private fun PermissionsCard() {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2000)
            tick++
        }
    }
    @Suppress("UNUSED_EXPRESSION") tick // re-read permission states every 2s

    val usageOk = NetUtil.hasUsageAccess(context)
    val vpnOk = NetUtil.hasVpnConsent(context)
    val locationOk = androidx.core.content.ContextCompat.checkSelfPermission(
        context, Manifest.permission.ACCESS_FINE_LOCATION
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val notifOk = if (Build.VERSION.SDK_INT >= 33) {
        androidx.core.content.ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    } else true
    val allOk = usageOk && vpnOk && locationOk && notifOk

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { tick++ }
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { tick++ }
    val vpnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { tick++ }

    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.permissions_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            Box(
                Modifier.clip(RoundedCornerShape(14.dp))
                    .background(if (allOk) GreenTint else AmberTint)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    stringResource(if (allOk) R.string.health_ok else R.string.health_attention),
                    color = if (allOk) GreenOk else AmberWarn,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        PermissionRow(
            title = stringResource(R.string.perm_usage),
            desc = stringResource(R.string.perm_usage_desc),
            granted = usageOk
        ) {
            try {
                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            } catch (_: Exception) {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
        PermissionRow(
            title = stringResource(R.string.perm_vpn),
            desc = stringResource(R.string.perm_vpn_desc),
            granted = vpnOk
        ) {
            val prepare = VpnService.prepare(context)
            if (prepare != null) vpnLauncher.launch(prepare)
        }
        PermissionRow(
            title = stringResource(R.string.perm_location),
            desc = stringResource(R.string.perm_location_desc),
            granted = locationOk
        ) { locationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION) }
        PermissionRow(
            title = stringResource(R.string.perm_notifications),
            desc = stringResource(R.string.perm_notifications_desc),
            granted = notifOk
        ) {
            if (Build.VERSION.SDK_INT >= 33) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        PermissionRow(
            title = stringResource(R.string.perm_coloros),
            desc = stringResource(R.string.perm_coloros_desc),
            granted = null
        ) {
            try {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + context.packageName)
                    )
                )
            } catch (_: Exception) {
            }
        }
    }
}

@Composable
private fun PermissionRow(title: String, desc: String, granted: Boolean?, onGrant: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(desc, color = Muted, style = MaterialTheme.typography.bodyMedium)
            if (granted != null) {
                Text(
                    stringResource(if (granted) R.string.granted else R.string.not_granted),
                    color = if (granted) GreenOk else RedBlock,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (granted != true) {
            OutlinedButton(onClick = onGrant, shape = RoundedCornerShape(10.dp)) {
                Text(stringResource(if (granted == null) R.string.open_settings else R.string.grant))
            }
        }
    }
}
