package com.claudemonitor.services

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The Claude CLI's OAuth credentials: ~/.claude/.credentials.json on Windows and Linux;
 * on macOS the CLI keeps the same JSON in the login Keychain (generic password "Claude Code-credentials").
 */
object ClaudeCliCredentials {
    private const val KEYCHAIN_SERVICE = "Claude Code-credentials"

    val file: File get() = File(System.getProperty("user.home"), ".claude/.credentials.json")

    private val isMac: Boolean get() = System.getProperty("os.name").orEmpty().lowercase().contains("mac")

    /** Where the token is looked for, for messages to the user. */
    val locationDescription: String
        get() = if (isMac) "${file.absolutePath} / macOS Keychain \"$KEYCHAIN_SERVICE\"" else file.absolutePath

    /** The raw credentials JSON, or null when the CLI is not signed in here. Blocks: call off the EDT when possible. */
    fun read(): String? {
        val f = file
        if (f.exists()) return runCatching { f.readText() }.getOrNull()
        if (!isMac) return null
        return runCatching {
            val process = ProcessBuilder("/usr/bin/security", "find-generic-password", "-s", KEYCHAIN_SERVICE, "-w")
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            val out = process.inputStream.bufferedReader().readText().trim()
            if (!process.waitFor(5, TimeUnit.SECONDS)) { process.destroy(); null }
            else out.takeIf { process.exitValue() == 0 && it.isNotEmpty() }
        }.getOrNull()
    }

    fun accessToken(): String? =
        read()?.let { Regex(""""accessToken"\s*:\s*"([^"]+)"""").find(it)?.groupValues?.get(1) }
}
