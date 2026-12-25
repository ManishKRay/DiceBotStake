package com.example.model

import androidx.compose.ui.graphics.Color
import java.util.Locale

data class CoinInfo(
    val code: String,          // e.g. "INR", "BTC"
    val apiCode: String,       // lowercase Stake API currency code
    val name: String,
    val symbol: String,        // "₹", "$", "€" for pure fiat; empty "" for crypto coins
    val decimals: Int,         // 2 for fiat (INR/USD/EUR), 8 for crypto (incl. USDT/USDC/DAI/BUSD)
    val defaultBet: Double,
    val defaultSimBalance: Double,
    val badgeColor: Color,
    val isFlag: Boolean = false
)

object SupportedCoins {
    val INR = CoinInfo("INR", "inr", "Indian Rupee", "₹", 2, 0.00, 0.0, Color(0xFF138808), isFlag = true)
    val USD = CoinInfo("USD", "usd", "US Dollar", "$", 2, 0.00, 0.0, Color(0xFF26A17B))
    val EUR = CoinInfo("EUR", "eur", "Euro", "€", 2, 0.00, 0.0, Color(0xFF0052B4))
    val USDT = CoinInfo("USDT", "usdt", "Tether", "", 8, 0.00, 0.0, Color(0xFF26A17B))
    val USDC = CoinInfo("USDC", "usdc", "USD Coin", "", 8, 0.00, 0.0, Color(0xFF2775CA))
    val BTC = CoinInfo("BTC", "btc", "Bitcoin", "", 8, 0.0, 0.0, Color(0xFFF7931A))
    val ETH = CoinInfo("ETH", "eth", "Ethereum", "", 8, 0.0, 0.0, Color(0xFF627EEA))
    val LTC = CoinInfo("LTC", "ltc", "Litecoin", "", 8, 0.0, 0.0, Color(0xFF345D9D))
    val DOGE = CoinInfo("DOGE", "doge", "Dogecoin", "", 8, 0.0, 0.0, Color(0xFFC2A633))
    val BCH = CoinInfo("BCH", "bch", "Bitcoin Cash", "", 8, 0.0, 0.0, Color(0xFF0AC18E))
    val XRP = CoinInfo("XRP", "xrp", "Ripple", "", 8, 0.0, 0.0, Color(0xFF23292F))
    val TRX = CoinInfo("TRX", "trx", "TRON", "", 8, 0.0, 0.0, Color(0xFFEF0027))
    val EOS = CoinInfo("EOS", "eos", "EOS", "", 8, 0.0, 0.0, Color(0xFF1D1D1B))
    val BNB = CoinInfo("BNB", "bnb", "BNB", "", 8, 0.0, 0.0, Color(0xFFF3BA2F))
    val SOL = CoinInfo("SOL", "sol", "Solana", "", 8, 0.0, 0.0, Color(0xFF9945FF))
    val SHIB = CoinInfo("SHIB", "shib", "Shiba Inu", "", 8, 0.0, 0.0, Color(0xFFFFA409))
    val LINK = CoinInfo("LINK", "link", "Chainlink", "", 8, 0.0, 0.0, Color(0xFF2A5ADA))
    val UNI = CoinInfo("UNI", "uni", "Uniswap", "", 8, 0.0, 0.0, Color(0xFFFF007A))
    val POL = CoinInfo("POL", "pol", "Polygon", "", 8, 0.0, 0.0, Color(0xFF8247E5))
    val DAI = CoinInfo("DAI", "dai", "Dai", "", 8, 0.00, 0.0, Color(0xFFF5AC37))
    val APE = CoinInfo("APE", "ape", "ApeCoin", "", 8, 0.0, 0.0, Color(0xFF0054F9))
    val CRO = CoinInfo("CRO", "cro", "Cronos", "", 8, 0.0, 0.0, Color(0xFF002D74))
    val SAND = CoinInfo("SAND", "sand", "Sandbox", "", 8, 0.0, 0.0, Color(0xFF00ADEF))
    val BUSD = CoinInfo("BUSD", "busd", "Binance USD", "", 8, 0.00, 0.0, Color(0xFFF0B90B))
    val TRUMP = CoinInfo("TRUMP", "trump", "Official Trump", "", 8, 0.0, 0.0, Color(0xFF1F4E79))

    val all: List<CoinInfo> = listOf(
        INR, USD, EUR, USDT, USDC, BTC, ETH, LTC, DOGE, BCH,
        XRP, TRX, EOS, BNB, SOL, SHIB, LINK, UNI, POL, DAI,
        APE, CRO, SAND, BUSD, TRUMP
    )

    fun byCode(code: String): CoinInfo =
        all.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: INR

    /** Smallest step unit: 0.01 for pure fiat (INR/USD/EUR), 0.00000001 for crypto (incl. USDT/USDC/DAI/BUSD). */
    fun minUnit(coin: CoinInfo): Double =
        if (coin.decimals <= 2) 0.01 else 0.00000001

    fun formatAmount(amount: Double, coin: CoinInfo, includeSymbol: Boolean = true): String {
        val pattern = "%.${coin.decimals}f"
        val formatted = String.format(Locale.US, pattern, amount)
        return if (includeSymbol) "${coin.symbol}$formatted" else formatted
    }

    fun formatProfit(amount: Double, coin: CoinInfo, includePlus: Boolean = false): String {
        val pattern = "%.${coin.decimals}f"
        val absVal = kotlin.math.abs(amount)
        val formatted = String.format(Locale.US, pattern, absVal)
        val isDisplayedZero = formatted.all { it == '0' || it == '.' }
        val sign = when {
            isDisplayedZero -> if (includePlus) "+" else ""
            amount < 0.0 -> "-"
            includePlus -> "+"
            else -> ""
        }
        return "$sign${coin.symbol}$formatted"
    }
}
