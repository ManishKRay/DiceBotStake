package com.example.data

import com.example.model.CoinInfo
import com.example.model.SupportedCoins
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Display currency preference for showing live converted values of every coin
 * and betting in INR / USD / USDT equivalent (matching Stake's fiat view).
 */
enum class DisplayCurrency(
    val code: String,
    val label: String,
    val symbol: String
) {
    OFF("OFF", "Off", ""),
    INR("INR", "INR (₹)", "₹"),
    USDT("USDT", "USDT", "₮"),
    USD("USD", "USD ($)", "$");

    fun badgeCoin(): CoinInfo = when (this) {
        INR -> SupportedCoins.INR
        USDT -> SupportedCoins.USDT
        USD -> SupportedCoins.USD
        OFF -> SupportedCoins.INR
    }

    companion object {
        fun fromCode(raw: String?): DisplayCurrency =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INR
    }
}

/**
 * Live exchange-rate snapshot indexed by uppercase coin code -> price of 1 coin in USD.
 * Cached in SharedPreferences so converted values appear immediately on startup.
 */
data class ExchangeRates(
    val usdPrices: Map<String, Double> = emptyMap(),
    val usdToInr: Double = 0.0,
    val usdtToUsd: Double = 1.0,
    val updatedAtMs: Long = 0L
) {
    val hasRates: Boolean
        get() = usdToInr > 0.0 && usdPrices.isNotEmpty()

    /** Price of 1 unit of [coin] expressed in [target]. Returns null if rate unavailable. */
    fun ratePerCoin(coin: CoinInfo, target: DisplayCurrency): Double? {
        if (target == DisplayCurrency.OFF) return null
        if (coin.code.equals(target.code, ignoreCase = true)) return 1.0
        if (!hasRates) return null

        val usdPerCoin = when (coin.code.uppercase(Locale.US)) {
            "USD" -> 1.0
            "INR" -> if (usdToInr > 0.0) 1.0 / usdToInr else return null
            else -> usdPrices[coin.code.uppercase(Locale.US)]?.takeIf { it > 0.0 } ?: return null
        }

        return when (target) {
            DisplayCurrency.OFF -> null
            DisplayCurrency.USD -> usdPerCoin
            DisplayCurrency.INR -> usdPerCoin * usdToInr
            DisplayCurrency.USDT -> if (usdtToUsd > 0.0) usdPerCoin / usdtToUsd else usdPerCoin
        }
    }

    /** Convert [amount] in [fromCoin] to [target]. Returns null if rate unavailable. */
    fun convert(amount: Double, fromCoin: CoinInfo, target: DisplayCurrency): Double? {
        val rate = ratePerCoin(fromCoin, target) ?: return null
        val result = amount * rate
        return if (result.isFinite()) result else null
    }

    /** Convert a [targetAmount] entered in [target] back to [toCoin] units. */
    fun convertToCoin(targetAmount: Double, target: DisplayCurrency, toCoin: CoinInfo): Double? {
        val rate = ratePerCoin(toCoin, target) ?: return null
        if (rate <= 0.0) return null
        val result = targetAmount / rate
        return if (result.isFinite()) result else null
    }

    fun toJson(): String {
        val root = JSONObject()
        root.put("usdToInr", usdToInr)
        root.put("usdtToUsd", usdtToUsd)
        root.put("updatedAtMs", updatedAtMs)
        val pricesObj = JSONObject()
        usdPrices.forEach { (k, v) ->
            if (v.isFinite() && v > 0.0) pricesObj.put(k, v)
        }
        root.put("usdPrices", pricesObj)
        return root.toString()
    }

    companion object {
        fun fromJson(raw: String?): ExchangeRates {
            if (raw.isNullOrBlank()) return ExchangeRates()
            return runCatching {
                val root = JSONObject(raw)
                val usdToInr = root.optDouble("usdToInr", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                val usdtToUsd = root.optDouble("usdtToUsd", 1.0).takeIf { it.isFinite() && it > 0.0 } ?: 1.0
                val updatedAtMs = root.optLong("updatedAtMs", 0L)
                val pricesObj = root.optJSONObject("usdPrices")
                val map = mutableMapOf<String, Double>()
                if (pricesObj != null) {
                    val keys = pricesObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = pricesObj.optDouble(k, 0.0)
                        if (v.isFinite() && v > 0.0) map[k.uppercase(Locale.US)] = v
                    }
                }
                ExchangeRates(
                    usdPrices = map,
                    usdToInr = usdToInr,
                    usdtToUsd = usdtToUsd,
                    updatedAtMs = updatedAtMs
                )
            }.getOrDefault(ExchangeRates())
        }
    }
}

fun isPureFiat(coin: CoinInfo): Boolean =
    coin.code == "INR" || coin.code == "USD" || coin.code == "EUR"

/** Display decimals for underlying coin amounts shown beside fiat input (matches Stake screenshot). */
fun effectiveBetDecimals(coin: CoinInfo): Int =
    if (isPureFiat(coin)) 2 else 8

/** Formats exact coin amount with trailing coin code (e.g. "0.00008192 USDC"). */
fun formatCoinExactWithCode(amount: Double, coin: CoinInfo): String {
    val dec = effectiveBetDecimals(coin)
    val bd = BigDecimal.valueOf(amount.coerceAtLeast(0.0)).setScale(dec, RoundingMode.HALF_UP)
    return "${bd.toPlainString()} ${coin.code}"
}

/** Formats converted fiat / USDT amount concisely for pills, dropdowns, and inputs. */
fun formatDisplayAmount(
    amount: Double,
    currency: DisplayCurrency,
    includeSymbol: Boolean = true,
    includeCode: Boolean = false
): String {
    val safe = amount.coerceAtLeast(0.0)
    val absVal = abs(safe)
    val decimals = when (currency) {
        DisplayCurrency.INR -> 2
        DisplayCurrency.USD -> if (absVal > 0.0 && absVal < 0.01) 4 else 2
        DisplayCurrency.USDT -> when {
            absVal == 0.0 -> 2
            absVal < 0.0001 -> 8
            absVal < 0.01 -> 6
            else -> 2
        }
        DisplayCurrency.OFF -> 2
    }
    val num = String.format(Locale.US, "%.${decimals}f", safe)
    return buildString {
        if (includeSymbol && currency.symbol.isNotEmpty() && currency != DisplayCurrency.USDT) {
            append(currency.symbol)
        } else if (includeSymbol && currency == DisplayCurrency.USDT && !includeCode) {
            append(currency.symbol)
        }
        append(num)
        if (includeCode && currency != DisplayCurrency.OFF) {
            append(" ")
            append(currency.code)
        }
    }
}

/**
 * Formats signed fiat / USDT values (such as session profit) without clamping negatives to zero.
 * Example: formatSignedDisplayAmount(-4.9, DisplayCurrency.INR, includePlus = true) -> "-₹4.90".
 */
fun formatSignedDisplayAmount(
    amount: Double,
    currency: DisplayCurrency,
    includePlus: Boolean = false,
    includeSymbol: Boolean = true,
    includeCode: Boolean = false
): String {
    val safeAmount = if (amount.isFinite()) amount else 0.0
    val absFormatted = formatDisplayAmount(
        amount = abs(safeAmount),
        currency = currency,
        includeSymbol = includeSymbol,
        includeCode = includeCode
    )
    val digitsPart = absFormatted.filter { it.isDigit() || it == '.' }
    val isDisplayedZero = digitsPart.isEmpty() || digitsPart.all { it == '0' || it == '.' }
    val sign = when {
        isDisplayedZero -> if (includePlus) "+" else ""
        safeAmount < 0.0 -> "-"
        includePlus -> "+"
        else -> ""
    }
    return "$sign$absFormatted"
}

/**
 * Fetches real live coin & FX prices from free zero-key public endpoints:
 * - CoinGecko Simple Price API (crypto + stablecoins in USD & INR)
 * - Open Exchange Rates API (USD -> INR & EUR FX rates)
 */
class ExchangeRateClient {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetchLiveRates(): Result<ExchangeRates> = withContext(Dispatchers.IO) {
        runCatching {
            val prices = mutableMapOf<String, Double>(
                "USD" to 1.0,
                "USDC" to 1.0,
                "USDT" to 1.0,
                "DAI" to 1.0,
                "BUSD" to 1.0
            )
            var usdToInr = 0.0
            var usdtToUsd = 1.0

            // 1. CoinGecko crypto prices in USD & INR
            val idsParam = COINGECKO_IDS.values.distinct().joinToString(",")
            val cgUrl = "https://api.coingecko.com/api/v3/simple/price?ids=$idsParam&vs_currencies=usd,inr"
            val cgReq = Request.Builder()
                .url(cgUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "StakeAndroidApp/1.5")
                .build()

            runCatching {
                client.newCall(cgReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val json = JSONObject(body)
                        COINGECKO_IDS.forEach { (code, cgId) ->
                            val item = json.optJSONObject(cgId) ?: return@forEach
                            val usd = item.optDouble("usd", 0.0)
                            if (usd.isFinite() && usd > 0.0) {
                                prices[code] = usd
                            }
                            if (code == "USDT") {
                                if (usd.isFinite() && usd > 0.0) usdtToUsd = usd
                                val inr = item.optDouble("inr", 0.0)
                                if (inr.isFinite() && inr > 0.0 && usd > 0.0) {
                                    usdToInr = inr / usd
                                }
                            } else if (usdToInr <= 0.0 && code == "USDC") {
                                val inr = item.optDouble("inr", 0.0)
                                if (inr.isFinite() && inr > 0.0 && usd > 0.0) {
                                    usdToInr = inr / usd
                                }
                            }
                        }
                    }
                }
            }

            // 2. Open ER API for accurate fiat FX (USD -> INR & EUR)
            val fxReq = Request.Builder()
                .url("https://open.er-api.com/v6/latest/USD")
                .header("Accept", "application/json")
                .build()

            runCatching {
                client.newCall(fxReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val ratesObj = JSONObject(body).optJSONObject("rates")
                        if (ratesObj != null) {
                            val fxInr = ratesObj.optDouble("INR", 0.0)
                            if (fxInr.isFinite() && fxInr > 0.0) {
                                usdToInr = fxInr
                            }
                            val fxEur = ratesObj.optDouble("EUR", 0.0)
                            if (fxEur.isFinite() && fxEur > 0.0) {
                                prices["EUR"] = 1.0 / fxEur
                            }
                        }
                    }
                }
            }

            if (usdToInr > 0.0) {
                prices["INR"] = 1.0 / usdToInr
            }

            check(usdToInr > 0.0 && prices.size > 5) {
                "Could not fetch live exchange rates. Check your internet connection."
            }

            ExchangeRates(
                usdPrices = prices,
                usdToInr = usdToInr,
                usdtToUsd = usdtToUsd,
                updatedAtMs = System.currentTimeMillis()
            )
        }
    }

    companion object {
        val COINGECKO_IDS: Map<String, String> = mapOf(
            "USDT" to "tether",
            "USDC" to "usd-coin",
            "BTC" to "bitcoin",
            "ETH" to "ethereum",
            "LTC" to "litecoin",
            "DOGE" to "dogecoin",
            "BCH" to "bitcoin-cash",
            "XRP" to "ripple",
            "TRX" to "tron",
            "EOS" to "eos",
            "BNB" to "binancecoin",
            "SOL" to "solana",
            "SHIB" to "shiba-inu",
            "LINK" to "chainlink",
            "UNI" to "uniswap",
            "POL" to "polygon-ecosystem-token",
            "DAI" to "dai",
            "APE" to "apecoin",
            "CRO" to "crypto-com-chain",
            "SAND" to "the-sandbox",
            "BUSD" to "binance-usd",
            "TRUMP" to "official-trump"
        )
    }
}
