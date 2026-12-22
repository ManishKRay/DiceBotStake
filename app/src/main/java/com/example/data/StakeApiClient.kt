package com.example.data

import com.example.model.RollCondition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class StakeAccountSnapshot(
    val username: String,
    val balances: Map<String, Double>
)

data class StakeRemoteDiceRoll(
    val id: String,
    val roll: Double,
    val payout: Double,
    val payoutMultiplier: Double,
    val amount: Double,
    val currency: String
)

class StakeApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun normalizeHost(mirrorDomain: String): String {
        return mirrorDomain
            .trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
            .trim()
            .ifEmpty { "stake.com" }
    }

    private fun buildEndpoint(mirrorDomain: String): String {
        return "https://${normalizeHost(mirrorDomain)}/_api/graphql"
    }

    private suspend fun executeGraphQl(
        mirrorDomain: String,
        apiToken: String,
        operationName: String,
        query: String,
        variables: JSONObject = JSONObject()
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val host = normalizeHost(mirrorDomain)
            val payload = JSONObject().apply {
                put("operationName", operationName)
                put("query", query)
                put("variables", variables)
            }
            val request = Request.Builder()
                .url(buildEndpoint(host))
                .header("x-access-token", apiToken.trim())
                .header("x-language", "en")
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Origin", "https://$host")
                .header("Referer", "https://$host/")
                .header("User-Agent", "DiceBot-Android/1.0")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val hint = when (response.code) {
                        401 -> "Invalid or expired API token (401)"
                        403 -> "Access blocked (403). Try another mirror domain."
                        429 -> "Rate limited (429). Increase bet delay in Bot Settings."
                        else -> "HTTP ${response.code}: ${rawBody.take(120)}"
                    }
                    return@withContext Result.failure(IllegalStateException(hint))
                }
                val json = try {
                    JSONObject(rawBody)
                } catch (_: Exception) {
                    return@withContext Result.failure(
                        IllegalStateException("Non-JSON response from $host. Try another mirror domain.")
                    )
                }
                if (json.has("errors") && !json.isNull("errors")) {
                    val errors = json.optJSONArray("errors")
                    val firstMsg = errors?.optJSONObject(0)?.optString("message")
                        ?.takeIf { it.isNotBlank() }
                        ?: "API returned an error"
                    return@withContext Result.failure(IllegalStateException(firstMsg))
                }
                val data = json.optJSONObject("data")
                    ?: return@withContext Result.failure(IllegalStateException("Empty response from API"))
                Result.success(data)
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    e.message ?: "Unable to connect to API. Check network or mirror domain."
                )
            )
        }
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

        return executeGraphQl(mirrorDomain, apiToken, "UserBalances", query).mapCatching { data ->
            val userObj = data.optJSONObject("user")
                ?: throw IllegalStateException("No user returned. Verify your API token.")
            val username = userObj.optString("name", "Player").ifBlank { "Player" }
            val balancesMap = mutableMapOf<String, Double>()
            val balancesArray = userObj.optJSONArray("balances")
            if (balancesArray != null) {
                for (i in 0 until balancesArray.length()) {
                    val available = balancesArray.optJSONObject(i)?.optJSONObject("available") ?: continue
                    val rawCurrency = available.optString("currency").uppercase().trim()
                    val currency = if (rawCurrency == "MATIC") "POL" else rawCurrency
                    val parsedAmount = available.optDouble("amount", 0.0)
                    val safeAmount = if (parsedAmount.isFinite()) parsedAmount else 0.0
                    if (currency.isNotEmpty()) {
                        balancesMap[currency] = safeAmount
                    }
                }
            }
            StakeAccountSnapshot(username = username, balances = balancesMap)
        }
    }

    suspend fun placeDiceRoll(
        mirrorDomain: String,
        apiToken: String,
        amount: Double,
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

        val variables = JSONObject().apply {
            put("amount", amount)
            put("target", target)
            put("condition", condition.apiValue)
            put("currency", currencyApiCode.lowercase())
            put("identifier", UUID.randomUUID().toString().replace("-", "").take(21))
        }

        return executeGraphQl(mirrorDomain, apiToken, "DiceRoll", query, variables).mapCatching { data ->
            val rollObj = data.optJSONObject("diceRoll")
                ?: throw IllegalStateException("Dice roll failed: missing diceRoll field")
            val stateObj = rollObj.optJSONObject("state")
                ?: throw IllegalStateException("Dice roll failed: missing result state")
            val rollVal = stateObj.optDouble("result", 0.0)
            val payoutVal = rollObj.optDouble("payout", 0.0)
            val multVal = rollObj.optDouble("payoutMultiplier", 0.0)
            val amountVal = rollObj.optDouble("amount", amount)
            StakeRemoteDiceRoll(
                id = rollObj.optString("id"),
                roll = if (rollVal.isFinite()) rollVal else 0.0,
                payout = if (payoutVal.isFinite()) payoutVal else 0.0,
                payoutMultiplier = if (multVal.isFinite()) multVal else 0.0,
                amount = if (amountVal.isFinite()) amountVal else amount,
                currency = rollObj.optString("currency", currencyApiCode).uppercase()
            )
        }
    }
}
