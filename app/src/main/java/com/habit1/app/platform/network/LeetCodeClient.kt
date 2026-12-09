package com.habit1.app.platform.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class LeetCodePotdInfo(
    val date: String,
    val title: String,
    val titleSlug: String,
    val difficulty: String
)

data class LeetCodeCheckResult(
    val potd: LeetCodePotdInfo,
    val solvedPotdToday: Boolean,
    val totalAcceptedToday: Int
)

interface LeetCodeClient {
    suspend fun checkDailyProgress(
        username: String,
        targetDate: LocalDate,
        zoneId: ZoneId
    ): Result<LeetCodeCheckResult>
}

class HttpLeetCodeClient : LeetCodeClient {

    override suspend fun checkDailyProgress(
        username: String,
        targetDate: LocalDate,
        zoneId: ZoneId
    ): Result<LeetCodeCheckResult> = withContext(Dispatchers.IO) {
        runCatching {
            val potd = fetchDailyPotd()
            val cleanUser = username.trim()
            if (cleanUser.isEmpty()) {
                return@runCatching LeetCodeCheckResult(
                    potd = potd,
                    solvedPotdToday = false,
                    totalAcceptedToday = 0
                )
            }
            val submissions = fetchRecentAcSubmissions(cleanUser)
            var solvedPotd = false
            var countToday = 0
            for ((slug, epochSec) in submissions) {
                val subDate = Instant.ofEpochSecond(epochSec).atZone(zoneId).toLocalDate()
                if (subDate == targetDate) {
                    countToday++
                    if (slug == potd.titleSlug) {
                        solvedPotd = true
                    }
                }
            }
            LeetCodeCheckResult(
                potd = potd,
                solvedPotdToday = solvedPotd,
                totalAcceptedToday = countToday
            )
        }
    }

    private fun fetchDailyPotd(): LeetCodePotdInfo {
        val query = """
            query questionOfToday {
              activeDailyCodingChallengeQuestion {
                date
                question {
                  title
                  titleSlug
                  difficulty
                }
              }
            }
        """.trimIndent()
        val root = postGraphQl(JSONObject().apply { put("query", query) })
        val challenge = root
            .getJSONObject("data")
            .getJSONObject("activeDailyCodingChallengeQuestion")
        val question = challenge.getJSONObject("question")
        return LeetCodePotdInfo(
            date = challenge.optString("date", ""),
            title = question.getString("title"),
            titleSlug = question.getString("titleSlug"),
            difficulty = question.optString("difficulty", "Medium")
        )
    }

    private fun fetchRecentAcSubmissions(username: String): List<Pair<String, Long>> {
        val query = """
            query recentAcSubmissions(${'$'}username: String!, ${'$'}limit: Int!) {
              recentAcSubmissionList(username: ${'$'}username, limit: ${'$'}limit) {
                titleSlug
                timestamp
              }
            }
        """.trimIndent()
        val variables = JSONObject().apply {
            put("username", username)
            put("limit", 15)
        }
        val payload = JSONObject().apply {
            put("query", query)
            put("variables", variables)
        }
        val root = postGraphQl(payload)
        val arr = root
            .getJSONObject("data")
            .optJSONArray("recentAcSubmissionList") ?: return emptyList()
        val list = mutableListOf<Pair<String, Long>>()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val slug = item.optString("titleSlug", "")
            val ts = item.optString("timestamp", "0").toLongOrNull() ?: 0L
            if (slug.isNotEmpty() && ts > 0L) {
                list.add(slug to ts)
            }
        }
        return list
    }

    private fun postGraphQl(payload: JSONObject): JSONObject {
        val url = URL("https://leetcode.com/graphql")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 8_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Referer", "https://leetcode.com")
            setRequestProperty("User-Agent", "Habit1-Android/3.0")
        }
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (code !in 200..299) {
                error("HTTP $code from LeetCode")
            }
            return JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }
}
