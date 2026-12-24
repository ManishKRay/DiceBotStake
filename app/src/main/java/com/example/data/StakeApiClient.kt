package com.example.data

import com.example.model.RollCondition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.Proxy
import java.util.UUID
import java.util.concurrent.TimeUnit

data class StakeAccountSnapshot(
    val username: String,
    val balances: Map<String, Double>,
    val effectiveMirror: String = "",
    val balancesExact: Map<String, BigDecimal> = emptyMap()
)

data class StakeRemoteDiceRoll(
    val id: String,
    val roll: Double,
    val payout: Double,
    val payoutMultiplier: Double,
    val amount: Double,
    val currency: String,
    val effectiveMirror: String = "",
    val payoutExact: BigDecimal = BigDecimal.valueOf(payout),
    val amountExact: BigDecimal = BigDecimal.valueOf(amount),
    val payoutMultiplierExact: BigDecimal = BigDecimal.valueOf(payoutMultiplier)
)

private data class GraphQlOutcome(
    val data: JSONObject,
    val effectiveMirror: String
)

class StakeApiClient {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    // Direct HTTP/1.1 client sharing pool/dispatcher that bypasses proxies returning HTTP 407
    private val directClient: OkHttpClient by lazy {
        client.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .protocols(listOf(Protocol.HTTP_1_1))
            .build()
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    companion object {
        private const val MOBILE_CHROME_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private val FALLBACK_MIRRORS = listOf(
            "stake.bet",
            "stake.com",
            "stake.games",
            "stake.ac",
            "stake.mba"
        )

        fun normalizeHost(mirrorDomain: String): String {
            return mirrorDomain
                .trim()
                .lowercase()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore("/")
                .substringBefore("?")
                .substringBefore("#")
                .trim()
                .trimEnd('.')
                .ifEmpty { "stake.com" }
        }

        internal fun candidateEndpoints(mirrorDomain: String): List<String> {
            val host = normalizeHost(mirrorDomain)
            val bare = host.removePrefix("www.")
            val list = linkedSetOf(
                "https://$host/_api/graphql",
                "https://$bare/_api/graphql",
                "https://$bare/api/graphql",
                "https://api.$bare/graphql"
            )
            return list.toList()
        }

        internal fun fallbackMirrorsFor(mirrorDomain: String): List<String> {
            val bare = normalizeHost(mirrorDomain).removePrefix("www.")
            return buildList {
                add(bare)
                FALLBACK_MIRRORS.forEach { if (!it.equals(bare, ignoreCase = true)) add(it) }
            }
        }

        internal fun formatPlainDecimal(value: Double, scale: Int): String {
            if (!value.isFinite() || value <= 0.0) return "0"
            return runCatching {
                BigDecimal.valueOf(value)
                    .setScale(scale.coerceIn(0, 12), RoundingMode.HALF_UP)
                    .stripTrailingZeros()
                    .let { if (it.compareTo(BigDecimal.ZERO) == 0) BigDecimal.ZERO else it }
                    .toPlainString()
            }.getOrElse { "0" }
        }

        internal fun buildDiceRollPayloadJson(
            operationName: String,
            query: String,
            amount: Double,
            amountDecimals: Int,
            target: Double,
            condition: RollCondition,
            currencyApiCode: String,
            identifier: String
        ): String {
            val amountLiteral = formatPlainDecimal(amount, amountDecimals)
            val targetLiteral = formatPlainDecimal(target.coerceIn(0.01, 99.99), 2)
            val escapedQuery = JSONObject.quote(query)
            val escapedOp = JSONObject.quote(operationName)
            val escapedCond = JSONObject.quote(condition.apiValue)
            val escapedCurrency = JSONObject.quote(currencyApiCode.lowercase().trim())
            val escapedId = JSONObject.quote(identifier)
            return """{"operationName":$escapedOp,"query":$escapedQuery,"variables":{"amount":$amountLiteral,"target":$targetLiteral,"condition":$escapedCond,"currency":$escapedCurrency,"identifier":$escapedId}}"""
        }

        private fun parseFlexibleDouble(obj: JSONObject, key: String, fallback: Double = 0.0): Double {
            if (!obj.has(key) || obj.isNull(key)) return fallback
            val raw = obj.opt(key)
            val parsed = when (raw) {
                is Number -> raw.toDouble()
                is String -> raw.trim().toDoubleOrNull() ?: fallback
                else -> fallback
            }
            return if (parsed.isFinite()) parsed else fallback
        }

        internal fun parseFlexibleBigDecimal(
            obj: JSONObject,
            key: String,
            fallback: BigDecimal = BigDecimal.ZERO
        ): BigDecimal {
            if (!obj.has(key) || obj.isNull(key)) return fallback
            val raw = obj.opt(key) ?: return fallback
            val text = raw.toString().trim()
            if (text.isEmpty()) return fallback
            return runCatching { BigDecimal(text) }.getOrElse { fallback }
        }

        internal fun resolvePayoutExact(
            amountExact: BigDecimal,
            payoutFromJson: BigDecimal,
            payoutMultiplierExact: BigDecimal,
            payoutFieldPresent: Boolean
        ): BigDecimal {
            val safeAmount = if (amountExact.compareTo(BigDecimal.ZERO) < 0) BigDecimal.ZERO else amountExact
            return if (payoutFieldPresent) {
                if (payoutFromJson.compareTo(BigDecimal.ZERO) < 0) BigDecimal.ZERO else payoutFromJson
            } else if (payoutMultiplierExact.compareTo(BigDecimal.ZERO) > 0) {
                safeAmount.multiply(payoutMultiplierExact)
            } else {
                BigDecimal.ZERO
            }
        }
    }

    private fun buildRequest(
        endpoint: String,
        originHost: String,
        cleanToken: String,
        rawPayloadJson: String,
        minimalHeaders: Boolean
    ): Request {
        val builder = Request.Builder()
            .url(endpoint)
            .header("x-access-token", cleanToken)
            .header("x-language", "en")
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("Origin", originHost)
            .header("Referer", "$originHost/")
            .header("User-Agent", MOBILE_CHROME_UA)
        if (minimalHeaders) {
            builder.header("Connection", "close")
        } else {
            builder
                .header("Accept-Language", "en-US,en;q=0.9,ja;q=0.7")
                .header("Cache-Control", "no-cache")
                .header("Sec-Fetch-Site", if (endpoint.startsWith(originHost)) "same-origin" else "same-site")
                .header("Sec-Fetch-Mode", "cors")
                .header("Sec-Fetch-Dest", "empty")
        }
        return builder.post(rawPayloadJson.toRequestBody(jsonMediaType)).build()
    }

    private suspend fun executeGraphQl(
        mirrorDomain: String,
        apiToken: String,
        operationName: String,
        rawPayloadJson: String
    ): Result<GraphQlOutcome> = withContext(Dispatchers.IO) {
        val requestedBare = normalizeHost(mirrorDomain).removePrefix("www.")
        val cleanToken = apiToken.trim()
        val mirrorsToTry = fallbackMirrorsFor(mirrorDomain)
        var lastError: String? = null
        var saw407OnRequested = false

        for ((mirrorIdx, host) in mirrorsToTry.withIndex()) {
            // Only fall back to alternate mirrors if the requested host hit 407 or proxy failure
            if (mirrorIdx > 0 && !saw407OnRequested) break

            val bare = host.removePrefix("www.")
            val originHost = "https://$bare"
            val endpoints = candidateEndpoints(host)

            for (endpoint in endpoints) {
                // Attempt 1: normal client; Attempt 2 (on 407): direct NO_PROXY HTTP/1.1 with clean headers
                val attempts = listOf(
                    client to false,
                    directClient to true
                )
                for ((httpClient, minimal) in attempts) {
                    if (minimal && !saw407OnRequested && mirrorIdx == 0) continue
                    try {
                        val request = buildRequest(endpoint, originHost, cleanToken, rawPayloadJson, minimal)
                        httpClient.newCall(request).execute().use { response ->
                            val rawBody = response.body?.string().orEmpty()
                            val isHtml = rawBody.trimStart().startsWith("<")

                            if (!response.isSuccessful) {
                                val hint = when (response.code) {
                                    401 -> "Invalid or expired API token (401) on $bare."
                                    403 -> "Blocked by $bare protection (403). Try another mirror domain (e.g. stake.bet or stake.com)."
                                    404 -> "Endpoint not found on $bare (404)."
                                    407 -> "Proxy authentication required (407) on $bare. Disable proxy/VPN auth or switch mirror domain."
                                    429 -> "Rate limited (429). Slow down bet delay."
                                    in 500..599 -> "Server error (${response.code}) on $bare. Retry or switch mirror."
                                    else -> "HTTP ${response.code}: ${rawBody.take(120)}"
                                }
                                lastError = hint
                                if (response.code == 401 || response.code == 429) {
                                    return@withContext Result.failure(IllegalStateException(hint))
                                }
                                if (response.code == 407) {
                                    saw407OnRequested = true
                                    if (!minimal) {
                                        // Retry immediately with directClient (NO_PROXY) + clean HTTP/1.1 headers
                                        continue
                                    }
                                }
                                break
                            }

                            if (isHtml || rawBody.isBlank()) {
                                lastError = "Mirror $bare returned a browser challenge page. Try stake.bet, stake.com, or stake.ac."
                                break
                            }

                            val json = try {
                                JSONObject(rawBody)
                            } catch (_: Exception) {
                                lastError = "Invalid JSON response from $bare. Try another mirror domain."
                                break
                            }

                            if (json.has("errors") && !json.isNull("errors")) {
                                val errors = json.optJSONArray("errors")
                                val firstMsg = errors?.optJSONObject(0)?.optString("message")
                                    ?.takeIf { it.isNotBlank() }
                                    ?: "API returned an error"
                                return@withContext Result.failure(IllegalStateException(firstMsg))
                            }

                            val data = json.optJSONObject("data")
                            if (data == null) {
                                lastError = "Empty data response from $bare."
                                break
                            }
                            return@withContext Result.success(GraphQlOutcome(data = data, effectiveMirror = bare))
                        }
                    } catch (e: Exception) {
                        val msg = e.message.orEmpty()
                        if (msg.contains("407") || msg.contains("Proxy", ignoreCase = true)) {
                            saw407OnRequested = true
                            lastError = "Proxy authentication required (407) on $bare. Disable proxy/VPN auth or switch mirror domain."
                            if (!minimal) continue
                        } else {
                            lastError = when {
                                msg.contains("Unable to resolve host", ignoreCase = true) ->
                                    "Cannot reach $bare. Check internet or try another mirror."
                                msg.contains("timeout", ignoreCase = true) ->
                                    "Connection to $bare timed out. Try another mirror."
                                else -> msg.ifBlank { "Unable to connect to $bare." }
                            }
                            break
                        }
                    }
                }
            }
        }

        Result.failure(
            IllegalStateException(lastError ?: "Unable to connect to $requestedBare. Check network or mirror domain.")
        )
    }

    suspend fun fetchAccountAndBalances(
        mirrorDomain: String,
        apiToken: String
    ): Result<StakeAccountSnapshot> {
        val query = """
            query UserBalances {
              user {
                name
                balances {
                  available {
                    amount
                    currency
                  }
                }
              }
            }
        """.trimIndent()

        val payload = JSONObject().apply {
            put("operationName", "UserBalances")
            put("query", query)
            put("variables", JSONObject())
        }.toString()

        return executeGraphQl(mirrorDomain, apiToken, "UserBalances", payload).mapCatching { outcome ->
            val data = outcome.data
            val userObj = data.optJSONObject("user")
                ?: throw IllegalStateException("No user returned. Verify your API token.")
            val username = userObj.optString("name", "Player").ifBlank { "Player" }
            val balancesMap = mutableMapOf<String, Double>()
            val balancesExactMap = mutableMapOf<String, BigDecimal>()
            val balancesArray = userObj.optJSONArray("balances")
            if (balancesArray != null) {
                for (i in 0 until balancesArray.length()) {
                    val available = balancesArray.optJSONObject(i)?.optJSONObject("available") ?: continue
                    val rawCurrency = available.optString("currency").uppercase().trim()
                    val currency = if (rawCurrency == "MATIC") "POL" else rawCurrency
                    val exactAmount = parseFlexibleBigDecimal(available, "amount", BigDecimal.ZERO)
                        .let { if (it.compareTo(BigDecimal.ZERO) < 0) BigDecimal.ZERO else it }
                    val safeAmount = exactAmount.toDouble().let { if (it.isFinite()) it else 0.0 }
                    if (currency.isNotEmpty()) {
                        balancesMap[currency] = safeAmount
                        balancesExactMap[currency] = exactAmount
                    }
                }
            }
            StakeAccountSnapshot(
                username = username,
                balances = balancesMap,
                effectiveMirror = outcome.effectiveMirror,
                balancesExact = balancesExactMap
            )
        }
    }

    suspend fun placeDiceRoll(
        mirrorDomain: String,
        apiToken: String,
        amount: Double,
        amountDecimals: Int,
        target: Double,
        condition: RollCondition,
        currencyApiCode: String
    ): Result<StakeRemoteDiceRoll> {
        val query = """
            mutation DiceRoll(${'$'}amount: Float!, ${'$'}target: Float!, ${'$'}condition: CasinoGameDiceConditionEnum!, ${'$'}currency: CurrencyEnum!, ${'$'}identifier: String!) {
              diceRoll(amount: ${'$'}amount, target: ${'$'}target, condition: ${'$'}condition, currency: ${'$'}currency, identifier: ${'$'}identifier) {
                id
                amount
                payout
                payoutMultiplier
                currency
                state {
                  ... on CasinoGameDice {
                    result
                    target
                    condition
                  }
                }
              }
            }
        """.trimIndent()

        val payload = buildDiceRollPayloadJson(
            operationName = "DiceRoll",
            query = query,
            amount = amount,
            amountDecimals = amountDecimals,
            target = target,
            condition = condition,
            currencyApiCode = currencyApiCode,
            identifier = UUID.randomUUID().toString().replace("-", "").take(21)
        )

        return executeGraphQl(mirrorDomain, apiToken, "DiceRoll", payload).mapCatching { outcome ->
            val data = outcome.data
            val rollObj = data.optJSONObject("diceRoll")
                ?: throw IllegalStateException("Dice roll failed: missing diceRoll field")
            val stateObj = rollObj.optJSONObject("state")
                ?: throw IllegalStateException("Dice roll failed: missing result state")
            val rollVal = parseFlexibleDouble(stateObj, "result", 0.0)
            val amountExact = parseFlexibleBigDecimal(rollObj, "amount", BigDecimal.valueOf(amount))
                .let { if (it.compareTo(BigDecimal.ZERO) < 0) BigDecimal.ZERO else it }
            val multExact = parseFlexibleBigDecimal(rollObj, "payoutMultiplier", BigDecimal.ZERO)
                .let { if (it.compareTo(BigDecimal.ZERO) < 0) BigDecimal.ZERO else it }
            val payoutFieldPresent = rollObj.has("payout") && !rollObj.isNull("payout")
            val rawPayoutExact = parseFlexibleBigDecimal(rollObj, "payout", BigDecimal.ZERO)
            val payoutExact = resolvePayoutExact(
                amountExact = amountExact,
                payoutFromJson = rawPayoutExact,
                payoutMultiplierExact = multExact,
                payoutFieldPresent = payoutFieldPresent
            )
            val rawCurrency = rollObj.optString("currency", currencyApiCode).uppercase().trim()
            val normalizedCurrency = if (rawCurrency == "MATIC") "POL" else rawCurrency
            StakeRemoteDiceRoll(
                id = rollObj.optString("id"),
                roll = rollVal,
                payout = payoutExact.toDouble(),
                payoutMultiplier = multExact.toDouble(),
                amount = amountExact.toDouble(),
                currency = normalizedCurrency,
                effectiveMirror = outcome.effectiveMirror,
                payoutExact = payoutExact,
                amountExact = amountExact,
                payoutMultiplierExact = multExact
            )
        }
    }
}
