package com.example.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CoinInfo
import com.example.model.STAKE_MIRRORS
import com.example.model.StakeApiConfig
import com.example.model.SupportedCoins
import com.example.ui.components.CoinBadge
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.StakeAmberWarn
import com.example.ui.theme.StakeBgDeep
import com.example.ui.theme.StakeBluePrimary
import com.example.ui.theme.StakeBorder
import com.example.ui.theme.StakeCardElevated
import com.example.ui.theme.StakeGreenWin
import com.example.ui.theme.StakeRedLoss
import com.example.ui.theme.StakeSurfaceControl
import com.example.ui.theme.StakeTextMuted
import com.example.ui.theme.StakeTextPrimary
import com.example.ui.theme.StakeTextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ApiLoginBottomSheet(
    apiConfig: StakeApiConfig,
    onConnect: (mirror: String, token: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var mirrorText by remember { mutableStateOf(apiConfig.mirrorDomain) }
    var tokenText by remember { mutableStateOf(apiConfig.apiToken) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StakeCardElevated,
        contentColor = StakeTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "API Login",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = StakeTextPrimary
                    )
                    Text(
                        text = if (apiConfig.isLiveMode && apiConfig.isConnected)
                            "Connected as ${apiConfig.username} (${apiConfig.mirrorDomain})"
                        else
                            "Not Connected • Enter API Token",
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        color = if (apiConfig.isLiveMode && apiConfig.isConnected) StakeGreenWin else StakeAmberWarn
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close API Login", tint = StakeTextSecondary)
                }
            }

            SectionCard(title = "Select Mirror Domain") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    STAKE_MIRRORS.forEach { domain ->
                        val selected = mirrorText.equals(domain, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) StakeBluePrimary else StakeSurfaceControl)
                                .clickable { mirrorText = domain }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = domain,
                                color = Color.White,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                SheetInputField(
                    label = "Custom Domain",
                    value = mirrorText,
                    onValueChange = { mirrorText = it },
                    keyboardType = KeyboardType.Uri,
                    placeholder = "example.com"
                )
            }

            SectionCard(title = "API Token (x-access-token)") {
                SheetInputField(
                    label = "Paste your API Token",
                    value = tokenText,
                    onValueChange = { tokenText = it },
                    keyboardType = KeyboardType.Text,
                    placeholder = "xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx",
                    modifier = Modifier.testTag("api_token_input")
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Sent directly to https://$mirrorText/_api/graphql and saved locally on this device.",
                    color = StakeTextMuted,
                    fontFamily = InterFontFamily,
                    fontSize = 11.sp
                )
            }

            apiConfig.lastError?.let { errorMsg ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(StakeRedLoss.copy(alpha = 0.16f))
                        .border(1.dp, StakeRedLoss.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = errorMsg,
                        color = Color(0xFFFF8CA0),
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp
                    )
                }
            }

            Button(
                onClick = { onConnect(mirrorText, tokenText) },
                enabled = !apiConfig.isConnecting,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StakeBluePrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("api_connect_button")
            ) {
                if (apiConfig.isConnecting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Connecting & Syncing Coins...", fontWeight = FontWeight.Bold)
                } else {
                    Text(
                        text = "Connect API & Sync All Coins",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletCoinsBottomSheet(
    activeCoin: CoinInfo,
    balances: Map<String, Double>,
    balanceHidden: Boolean,
    isLiveMode: Boolean,
    onSelectCoin: (CoinInfo) -> Unit,
    onOpenApiLogin: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var search by remember { mutableStateOf("") }

    val filteredCoins = remember(search) {
        if (search.isBlank()) SupportedCoins.all
        else SupportedCoins.all.filter {
            it.code.contains(search, ignoreCase = true) ||
                it.name.contains(search, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StakeCardElevated,
        contentColor = StakeTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "All Coins Wallet (${SupportedCoins.all.size})",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = StakeTextPrimary
                    )
                    Text(
                        text = if (isLiveMode) "Synced from Live API" else "Connect API to sync balances",
                        fontFamily = InterFontFamily,
                        fontSize = 11.5.sp,
                        color = if (isLiveMode) StakeGreenWin else StakeTextMuted
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close Wallet", tint = StakeTextSecondary)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(StakeBgDeep)
                    .border(1.dp, StakeBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = StakeTextMuted, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                androidx.compose.foundation.text.BasicTextField(
                    value = search,
                    onValueChange = { search = it },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = StakeTextPrimary,
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filteredCoins, key = { it.code }) { coin ->
                    val isSelected = coin.code == activeCoin.code
                    val balance = balances[coin.code] ?: 0.0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) StakeSurfaceControl else StakeBgDeep)
                            .border(
                                1.dp,
                                if (isSelected) StakeBluePrimary else StakeBorder,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onSelectCoin(coin) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CoinBadge(coin = coin, size = 28.dp, preferRectFlag = false)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = coin.code,
                                    color = StakeTextPrimary,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = coin.name,
                                    color = StakeTextMuted,
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (balanceHidden) "••••••" else SupportedCoins.formatAmount(balance, coin),
                                color = StakeTextPrimary,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp
                            )
                            if (isSelected) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = "Active coin",
                                    tint = StakeGreenWin,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    onDismiss()
                    onOpenApiLogin()
                },
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StakeBluePrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                Text(
                    text = if (isLiveMode) "Manage API Connection" else "Connect API for Real Coin Balances",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }
    }
}
