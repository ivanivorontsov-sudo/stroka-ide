package org.ivanivorontsov.stroka.ai

import org.ivanivorontsov.stroka.git.GitHubApi
import org.json.JSONObject

/**
 * Снимок репозитория для чата. Токен остаётся в вызывающем коде и в эту строку не попадает:
 * модель видит только имена веток, статусы сборок и заголовки.
 */
object GitHubBridge {
    fun load(api: GitHubApi, repo: String): String {
        val login = api.login()
        val runs = api.request("GET", "/repos/$repo/actions/runs?per_page=8")
        val pulls = api.request("GET", "/repos/$repo/pulls?state=open&per_page=5")
        val commits = api.request("GET", "/repos/$repo/commits?per_page=5")
        return summarize(repo, login, runs, pulls, commits)
    }

    fun summarize(repo: String, login: String, runsBody: String, pullsBody: String, commitsBody: String): String {
        val b = StringBuilder()
        b.append("Репозиторий ").append(repo)
        if (login.isNotBlank()) b.append(", вошли как ").append(login)
        b.append(".\n")
        val runs = JSONObject(runsBody).optJSONArray("workflow_runs")
        b.append("Последние сборки GitHub Actions:\n")
        if (runs == null || runs.length() == 0) b.append("  нет запусков\n")
        else for (i in 0 until runs.length()) {
            val r = runs.optJSONObject(i) ?: continue
            b.append("  • ").append(r.optString("name")).append(" — ")
                .append(r.optString("status")).append("/")
                .append(r.optString("conclusion").ifBlank { "ещё идёт" })
                .append(", ветка ").append(r.optString("head_branch"))
                .append(", ").append(r.optString("html_url")).append('\n')
        }
        val pulls = org.json.JSONArray(pullsBody)
        b.append("Открытые pull request:\n")
        if (pulls.length() == 0) b.append("  нет\n")
        else for (i in 0 until pulls.length()) {
            val p = pulls.optJSONObject(i) ?: continue
            b.append("  • #").append(p.optInt("number")).append(" ").append(p.optString("title"))
                .append(" (").append(p.optJSONObject("head")?.optString("ref").orEmpty())
                .append(" → ").append(p.optJSONObject("base")?.optString("ref").orEmpty()).append(")\n")
        }
        val commits = org.json.JSONArray(commitsBody)
        b.append("Последние коммиты:\n")
        if (commits.length() == 0) b.append("  нет\n")
        else for (i in 0 until commits.length()) {
            val c = commits.optJSONObject(i) ?: continue
            val msg = c.optJSONObject("commit")?.optString("message").orEmpty().lineSequence().firstOrNull().orEmpty()
            b.append("  • ").append(c.optString("sha").take(7)).append(" ").append(msg.take(120)).append('\n')
        }
        return b.toString()
    }
}
