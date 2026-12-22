package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DisplayCurrency
import com.example.data.ExchangeRates
import com.example.data.formatDisplayAmount
import com.example.model.CoinInfo
import com.example.model.SupportedCoins
import com.example.model.calculateGreyToBust
import java.util.Locale
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.StakeAmberWarn
import com.example.ui.theme.StakeBgApp
import com.example.ui.theme.StakeBgDeep
import com.example.ui.theme.StakeBluePrimary
import com.example.ui.theme.StakeBorder
import com.example.ui.theme.StakeCardElevated
import com.example.ui.theme.StakeGreenWin
import com.example.ui.theme.StakeRedLoss
import com.example.ui.theme.StakeTextMuted
import com.example.ui.theme.StakeTextPrimary
import com.example.ui.theme.StakeTextSecondary

@Composable
fun StakeTopHeader(
    activeCoin: CoinInfo,
    balance: Double,
    balances: Map<String, Double>,
    balanceHidden: Boolean,
    showCoinDropdown: Boolean,
    isLiveConnected: Boolean,
    consecutiveLosses: Int = 0,
    maxConsecutiveLosses: Int = 0,
    streakTarget: Int = 5,
    betAmount: Double = 0.0,
    betStepFactor: Double = 2.0,
    betStepEnabled: Boolean = true,
    showFlatBustIn: Boolean = true,
    winChance: Double = 49.5,
    displayCurrency: DisplayCurrency = DisplayCurrency.INR,
    exchangeRates: ExchangeRates = ExchangeRates(),
    onLogoClick: () -> Unit,
    onOpenCoinDropdown: () -> Unit,
    onDismissCoinDropdown: () -> Unit,
    onSelectCoin: (CoinInfo) -> Unit,
    onToggleBalanceHidden: () -> Unit,
    onWalletClick: () -> Unit,
    onProfileClick: () -> Unit,
    onStreakClick: () -> Unit = onLogoClick,
    modifier: Modifier = Modifier
) {
    val isStreakHit = streakTarget > 0 && consecutiveLosses >= streakTarget
    val isStreakNear = !isStreakHit && consecutiveLosses > 0 && consecutiveLosses >= streakTarget - 1
    val streakColor = when {
        isStreakHit -> StakeRedLoss
        isStreakNear -> StakeAmberWarn
        consecutiveLosses > 0 -> StakeTextPrimary
        else -> StakeTextSecondary
    }
    val bust = remember(balance, betAmount, betStepFactor, betStepEnabled, showFlatBustIn, activeCoin, winChance) {
        calculateGreyToBust(
            balance = balance,
            currentBet = betAmount,
            stepFactor = betStepFactor,
            coin = activeCoin,
            winChancePercent = winChance,
            useMultiple = if (showFlatBustIn) true else betStepEnabled
        )
    }
    val flatBust = remember(balance, betAmount, activeCoin, winChance) {
        calculateGreyToBust(
            balance = balance,
            currentBet = betAmount,
            stepFactor = 1.01,
            coin = activeCoin,
            winChancePercent = winChance,
            useMultiple = false
        )
    }
    val bustColor = when {
        bust.greyCount <= 3 -> StakeRedLoss
        bust.greyCount <= 7 -> StakeAmberWarn
        else -> StakeGreenWin
    }
    val flatBustColor = when {
        flatBust.greyCount <= 3 -> StakeRedLoss
        flatBust.greyCount <= 7 -> StakeAmberWarn
        else -> StakeGreenWin
    }
    val bustLabel = if (bust.capped) "500+" else bust.greyCount.toString()
    val flatBustLabel = if (flatBust.capped) "500+" else flatBust.greyCount.toString()
    val activeBustCount = if (betStepEnabled) bust.greyCount else flatBust.greyCount

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .background(StakeBgApp)
            .padding(start = 4.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Left: Embedded Current / Max Grey Streak badge (shifted right beside balance)
        Box(
            modifier = Modifier.padding(start = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(StakeBgDeep)
                    .border(
                        width = 1.5.dp,
                        color = if (isStreakHit) StakeRedLoss else if (isStreakNear) StakeAmberWarn.copy(alpha = 0.75f) else StakeBorder,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable(onClick = onStreakClick)
                    .padding(horizontal = 6.dp)
                    .testTag("header_cur_streak_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "CUR",
                        color = StakeTextMuted,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 8.sp,
                        letterSpacing = 0.4.sp,
                        maxLines = 1,
                        lineHeight = 9.sp
                    )
                    Text(
                        text = consecutiveLosses.toString(),
                        color = streakColor,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false,
                        lineHeight = 13.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(20.dp)
                        .background(StakeBorder)
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "MAX",
                        color = StakeTextMuted,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 8.sp,
                        letterSpacing = 0.4.sp,
                        maxLines = 1,
                        lineHeight = 9.sp
                    )
                    Text(
                        text = maxConsecutiveLosses.toString(),
                        color = if (maxConsecutiveLosses > 0) StakeAmberWarn else StakeTextSecondary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false,
                        lineHeight = 13.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
        }

        // Middle: Balance + Coin Selector + Wallet Circle
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(50))
                    .background(StakeBgDeep)
                    .border(1.5.dp, StakeBorder, RoundedCornerShape(50))
                    .padding(start = 3.dp, end = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onOpenCoinDropdown)
                        .padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                        .testTag("balance_coin_selector"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF21313C)),
                        contentAlignment = Alignment.Center
                    ) {
                        CoinBadge(coin = activeCoin, size = 15.dp, preferRectFlag = true)
                    }
                    Spacer(modifier = Modifier.width(5.dp))
                    val pillConverted = if (
                        !balanceHidden &&
                        displayCurrency != DisplayCurrency.OFF &&
                        !activeCoin.code.equals(displayCurrency.code, ignoreCase = true)
                    ) {
                        exchangeRates.convert(balance, activeCoin, displayCurrency)
                    } else null
                    val pillText = when {
                        balanceHidden -> "••••••"
                        pillConverted != null -> formatDisplayAmount(pillConverted, displayCurrency)
                        else -> SupportedCoins.formatAmount(balance, activeCoin)
                    }
                    Text(
                        text = pillText,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        color = StakeTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = "Select Coin",
                        tint = StakeTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(StakeBluePrimary)
                        .clickable(onClick = onWalletClick)
                        .testTag("wallet_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountBalanceWallet,
                        contentDescription = "Wallet & Coins",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Drop-down coin selector directly beneath the balance pill
            DropdownMenu(
                expanded = showCoinDropdown,
                onDismissRequest = onDismissCoinDropdown,
                modifier = Modifier
                    .width(265.dp)
                    .heightIn(max = 340.dp)
                    .background(StakeCardElevated)
                    .border(1.dp, StakeBorder, RoundedCornerShape(8.dp))
            ) {
                SupportedCoins.all.forEachIndexed { idx, coin ->
                    val coinBal = balances[coin.code] ?: 0.0
                    val selected = coin.code == activeCoin.code
                    val showConversion = displayCurrency != DisplayCurrency.OFF &&
                        !coin.code.equals(displayCurrency.code, ignoreCase = true)
                    val unitRate = if (showConversion) exchangeRates.ratePerCoin(coin, displayCurrency) else null
                    val convertedBal = if (showConversion && unitRate != null) coinBal * unitRate else null
                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f, fill = false)
                                ) {
                                    CoinBadge(coin = coin, size = 22.dp, preferRectFlag = false)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = coin.code,
                                            color = StakeTextPrimary,
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = if (unitRate != null) {
                                                "${coin.name} • ${formatUnitRateCompact(unitRate, displayCurrency)}"
                                            } else {
                                                coin.name
                                            },
                                            color = StakeTextMuted,
                                            fontFamily = InterFontFamily,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = if (balanceHidden) "••••" else SupportedCoins.formatAmount(coinBal, coin),
                                            color = if (selected) StakeGreenWin else StakeTextSecondary,
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(fontFeatureSettings = "tnum")
                                        )
                                        if (!balanceHidden && convertedBal != null) {
                                            Text(
                                                text = "≈ ${formatDisplayAmount(convertedBal, displayCurrency, includeSymbol = displayCurrency != DisplayCurrency.USDT, includeCode = displayCurrency == DisplayCurrency.USDT)}",
                                                color = StakeTextMuted,
                                                fontFamily = InterFontFamily,
                                                fontSize = 9.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = TextStyle(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }
                                    if (selected) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Selected",
                                            tint = StakeGreenWin,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        },
                        onClick = { onSelectCoin(coin) }
                    )
                    if (idx < SupportedCoins.all.lastIndex) {
                        HorizontalDivider(color = StakeBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
                    }
                }
            }
        }

        // Right: Embedded BUST | FLAT badge + API Login / Profile Icon
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            Row(
                modifier = Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(StakeBgDeep)
                    .border(
                        width = 1.5.dp,
                        color = if (activeBustCount <= 3) StakeRedLoss.copy(alpha = 0.75f) else StakeBorder,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable(onClick = onLogoClick)
                    .padding(horizontal = 6.dp)
                    .testTag("header_busted_in_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (showFlatBustIn || betStepEnabled) "BUST" else "FLAT",
                        color = StakeTextMuted,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 8.sp,
                        letterSpacing = 0.4.sp,
                        maxLines = 1,
                        lineHeight = 9.sp
                    )
                    Text(
                        text = bustLabel,
                        color = bustColor,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false,
                        lineHeight = 13.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                if (showFlatBustIn) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(20.dp)
                            .background(StakeBorder)
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "FLAT",
                            color = StakeTextMuted,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 8.sp,
                            letterSpacing = 0.4.sp,
                            maxLines = 1,
                            lineHeight = 9.sp
                        )
                        Text(
                            text = flatBustLabel,
                            color = flatBustColor,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            lineHeight = 13.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            modifier = Modifier.testTag("header_flat_bust_value")
                        )
                    }
                }
            }

            Box(contentAlignment = Alignment.Center) {
                IconButton(
                    onClick = onProfileClick,
                    modifier = Modifier
                        .fillMaxHeight()
                        .testTag("api_login_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = "API Login",
                        tint = StakeTextPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                if (isLiveConnected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 11.dp, end = 10.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(StakeGreenWin)
                            .border(1.dp, StakeBgApp, CircleShape)
                    )
                }
            }
        }
    }
}

internal fun formatUnitRateCompact(rate: Double, currency: DisplayCurrency): String {
    val decimals = when {
        rate <= 0.0 -> 2
        rate < 0.001 -> 6
        rate < 1.0 -> 4
        rate >= 1000.0 -> 0
        else -> 2
    }
    val num = String.format(Locale.US, "%.${decimals}f", rate)
    return when (currency) {
        DisplayCurrency.INR -> "₹$num"
        DisplayCurrency.USD -> "$$num"
        DisplayCurrency.USDT -> "$num USDT"
        DisplayCurrency.OFF -> num
    }
}
