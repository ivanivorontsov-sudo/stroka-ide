package org.ivanivorontsov.stroka.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubBridgeTest {
    @Test fun summaryHasRunsAndDoesNotEchoToken() {
        val token = "ghp_super_secret_token_value"
        val runs = """{"workflow_runs":[{"name":"CI","status":"completed","conclusion":"failure","head_branch":"main","html_url":"https://github.com/acme/app/actions/runs/1"}]}"""
        val pulls = """[{"number":4,"title":"Починить EXE","head":{"ref":"fix"},"base":{"ref":"main"}}]"""
        val commits = """[{"sha":"abc1234ffff","commit":{"message":"Строка 1.14\nподробности"}}]"""
        val text = GitHubBridge.summarize("acme/app", "ivan", runs, pulls, commits)
        assertTrue(text, text.contains("CI"))
        assertTrue(text, text.contains("failure"))
        assertTrue(text, text.contains("#4"))
        assertTrue(text, text.contains("Починить EXE"))
        assertTrue(text, text.contains("abc1234"))
        assertFalse(text, text.contains(token))
    }
}
