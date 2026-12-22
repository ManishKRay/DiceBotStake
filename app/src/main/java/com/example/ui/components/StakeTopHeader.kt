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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CoinInfo
import com.example.model.SupportedCoins
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.StakeBgApp
import com.example.ui.theme.StakeBgDeep
import com.example.ui.theme.StakeBluePrimary
import com.example.ui.theme.StakeBorder
import com.example.ui.theme.StakeCardElevated
import com.example.ui.theme.StakeGreenWin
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
    onLogoClick: () -> Unit,
    onOpenCoinDropdown: () -> Unit,
    onDismissCoinDropdown: () -> Unit,
    onSelectCoin: (CoinInfo) -> Unit,
    onToggleBalanceHidden: () -> Unit,
    onWalletClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(StakeBgApp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Clean open balance spacer matching minimal layout
        Spacer(modifier = Modifier.width(8.dp))

        // Center: Balance + Drop-down Coin Selector + Blue Wallet Circle
        Box {
            Row(
                modifier = Modifier
                    .height(42.dp)
                    .clip(RoundedCornerShape(50))
                    .background(StakeBgDeep)
                    .border(1.5.dp, StakeBorder, RoundedCornerShape(50))
                    .padding(start = 4.dp, end = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onOpenCoinDropdown)
                        .padding(start = 2.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                        .testTag("balance_coin_selector"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF21313C)),
                        contentAlignment = Alignment.Center
                    ) {
                        CoinBadge(coin = activeCoin, size = 17.dp, preferRectFlag = true)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (balanceHidden) "••••••" else SupportedCoins.formatAmount(balance, activeCoin),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp,
                        color = StakeTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                    )
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = "Select Coin",
                        tint = StakeTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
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
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Drop-down coin selector directly beneath the balance pill!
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
                                            text = coin.name,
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
                                    Text(
                                        text = if (balanceHidden) "••••" else SupportedCoins.formatAmount(coinBal, coin),
                                        color = if (selected) StakeGreenWin else StakeTextSecondary,
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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

        // Right: Profile / API Login icon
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
                    modifier = Modifier.size(22.dp)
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
