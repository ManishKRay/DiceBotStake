package com.example.ui.sheets

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DisplayCurrency
import com.example.data.ExchangeRates
import com.example.data.formatDisplayAmount
import com.example.model.CoinInfo
import com.example.model.STAKE_MIRRORS
import com.example.model.StakeApiConfig
import com.example.model.SupportedCoins
import com.example.ui.components.CoinBadge
import com.example.ui.components.formatUnitRateCompact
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
    val uriHandler = LocalUriHandler.current
    var mirrorText by remember { mutableStateOf(apiConfig.mirrorDomain) }
    var tokenText by remember { mutableStateOf(apiConfig.apiToken) }
    var tokenVisible by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StakeCardElevated,
        contentColor = StakeTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Compact Header with circular S logo
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.dicebot_logo),
                        contentDescription = "Stake logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                    )
                    Column {
                        Text(
                            text = "API Login",
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp,
                            color = StakeTextPrimary,
                            lineHeight = 17.sp
                        )
                        Text(
                            text = if (apiConfig.isLiveMode && apiConfig.isConnected)
                                "Connected • ${apiConfig.username} (${apiConfig.mirrorDomain})"
                            else
                                "Enter mirror & API token",
                            fontFamily = InterFontFamily,
                            fontSize = 10.5.sp,
                            lineHeight = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (apiConfig.isLiveMode && apiConfig.isConnected) StakeGreenWin else StakeAmberWarn
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Close API Login",
                        tint = StakeTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Compact Mirror Selector Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(StakeBgDeep)
                    .border(1.dp, StakeBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    STAKE_MIRRORS.forEach { domain ->
                        val selected = mirrorText.equals(domain, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (selected) StakeBluePrimary else StakeSurfaceControl)
                                .clickable { mirrorText = domain }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = domain,
                                color = Color.White,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.5.sp
                            )
                        }
                    }
                }
                CompactLoginInput(
                    value = mirrorText,
                    onValueChange = { mirrorText = it },
                    placeholder = "Custom domain (e.g. stake.jp)",
                    keyboardType = KeyboardType.Uri
                )
            }

            // Compact API Token Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(StakeBgDeep)
                    .border(1.dp, StakeBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "API Token (x-access-token)",
                        color = StakeTextSecondary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Protected on device",
                            tint = StakeGreenWin,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "Encrypted",
                            color = StakeGreenWin,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.sp
                        )
                    }
                }
                CompactLoginInput(
                    value = tokenText,
                    onValueChange = { tokenText = it },
                    placeholder = "Enter protected API token",
                    keyboardType = if (tokenVisible) KeyboardType.Text else KeyboardType.Password,
                    visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingContent = {
                        IconButton(
                            onClick = { tokenVisible = !tokenVisible },
                            modifier = Modifier.testTag("api_token_visibility_toggle")
                        ) {
                            Icon(
                                imageVector = if (tokenVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (tokenVisible) "Hide API token" else "Show API token",
                                tint = StakeTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    modifier = Modifier.testTag("api_token_input")
                )
            }

            apiConfig.lastError?.let { errorMsg ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(StakeRedLoss.copy(alpha = 0.16f))
                        .border(1.dp, StakeRedLoss.copy(alpha = 0.5f), RoundedCornerShape(7.dp))
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = errorMsg,
                        color = Color(0xFFFF8CA0),
                        fontFamily = InterFontFamily,
                        fontSize = 11.sp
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
                    .height(42.dp)
                    .testTag("api_connect_button")
            ) {
                if (apiConfig.isConnecting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Connecting...", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                } else {
                    Text(
                        text = "Connect & Sync",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }

            // Compact Creator Credit Footer with clickable website logo buttons
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(StakeBgDeep.copy(alpha = 0.85f))
                    .border(1.dp, StakeBorder.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "App built by ",
                        color = StakeTextMuted,
                        fontFamily = InterFontFamily,
                        fontSize = 10.5.sp
                    )
                    Text(
                        text = "@ManishKRay",
                        color = StakeTextPrimary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp
                    )
                    Text(
                        text = " with ",
                        color = StakeTextMuted,
                        fontFamily = InterFontFamily,
                        fontSize = 10.5.sp
                    )
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = "love",
                        tint = StakeRedLoss,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SocialLogoButton(
                        iconRes = R.drawable.ic_social_github,
                        contentDescription = "GitHub @ManishKRay",
                        bgColor = Color(0xFF24292E),
                        testTag = "social_github_button",
                        onClick = { runCatching { uriHandler.openUri("https://github.com/ManishKRay") } }
                    )
                    SocialLogoButton(
                        iconRes = R.drawable.ic_social_instagram,
                        contentDescription = "Instagram @imanishkray",
                        bgColor = Color(0xFFE1306C),
                        testTag = "social_instagram_button",
                        onClick = { runCatching { uriHandler.openUri("https://instagram.com/imanishkray") } }
                    )
                    SocialLogoButton(
                        iconRes = R.drawable.ic_social_facebook,
                        contentDescription = "Facebook @imanishkray",
                        bgColor = Color(0xFF1877F2),
                        testTag = "social_facebook_button",
                        onClick = { runCatching { uriHandler.openUri("https://facebook.com/imanishkray") } }
                    )
                    SocialLogoButton(
                        iconRes = R.drawable.ic_social_youtube,
                        contentDescription = "YouTube @ManishKRay",
                        bgColor = Color(0xFFFF0000),
                        testTag = "social_youtube_button",
                        onClick = { runCatching { uriHandler.openUri("https://youtube.com/@ManishKRay") } }
                    )
                    SocialLogoButton(
                        iconRes = R.drawable.ic_social_kick,
                        contentDescription = "Kick @manishkray",
                        bgColor = Color(0xFF0B0E0F),
                        iconTint = Color(0xFF53FC18),
                        testTag = "social_kick_button",
                        onClick = { runCatching { uriHandler.openUri("https://kick.com/manishkray") } }
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactLoginInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(if (trailingContent != null) 48.dp else 36.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(StakeCardElevated)
            .border(1.dp, StakeBorder, RoundedCornerShape(6.dp))
            .padding(start = 9.dp, end = if (trailingContent != null) 0.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = StakeTextMuted,
                    fontFamily = InterFontFamily,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = StakeTextPrimary,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp
                ),
                cursorBrush = SolidColor(StakeTextPrimary),
                visualTransformation = visualTransformation,
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    autoCorrectEnabled = false
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (trailingContent != null) {
            trailingContent()
        }
    }
}

@Composable
private fun SocialLogoButton(
    iconRes: Int,
    contentDescription: String,
    bgColor: Color,
    testTag: String,
    iconTint: Color = Color.White,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(28.dp)
            .clip(CircleShape)
            .background(bgColor)
            .border(0.75.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(15.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletCoinsBottomSheet(
    activeCoin: CoinInfo,
    balances: Map<String, Double>,
    balanceHidden: Boolean,
    isLiveMode: Boolean,
    displayCurrency: DisplayCurrency = DisplayCurrency.INR,
    exchangeRates: ExchangeRates = ExchangeRates(),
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
                    val showConversion = displayCurrency != DisplayCurrency.OFF &&
                        !coin.code.equals(displayCurrency.code, ignoreCase = true)
                    val unitRate = if (showConversion) exchangeRates.ratePerCoin(coin, displayCurrency) else null
                    val convertedBal = if (showConversion && unitRate != null) balance * unitRate else null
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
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
                                    text = if (unitRate != null) {
                                        "${coin.name} • ${formatUnitRateCompact(unitRate, displayCurrency)}"
                                    } else {
                                        coin.name
                                    },
                                    color = StakeTextMuted,
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (balanceHidden) "••••••" else SupportedCoins.formatAmount(balance, coin),
                                    color = StakeTextPrimary,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                if (!balanceHidden && convertedBal != null) {
                                    Text(
                                        text = "≈ ${formatDisplayAmount(convertedBal, displayCurrency, includeSymbol = displayCurrency != DisplayCurrency.USDT, includeCode = displayCurrency == DisplayCurrency.USDT)}",
                                        color = StakeTextMuted,
                                        fontFamily = InterFontFamily,
                                        fontSize = 11.sp,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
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
