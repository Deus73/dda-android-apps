package com.digitaldope.support.termux

import android.content.Context
import com.digitaldope.support.core.R

/**
 * One command from the Termux handbook. [remote] is set only for a read-only command that support
 * may ask the customer to run. [changes] and [privateData] mark commands support should not run lightly.
 */
data class TermuxEntry(
    val category: String,
    val description: String,
    val command: String,
    val packages: String,
    val changes: Boolean,
    val privateData: Boolean,
    val remote: TermuxCommand?,
)

/** The handbook with 317 commands, in res/raw/termux_library.tsv. Support only reads and copies them. */
object TermuxLibrary {
    /** Commands support may ask for, by exact text. Each one is also in [TermuxCommand]. */
    private val remoteByCommand = mapOf(
        "uname -a" to TermuxCommand.SYSTEM,
        "df -h" to TermuxCommand.STORAGE,
        "uptime" to TermuxCommand.UPTIME,
        "date" to TermuxCommand.DATE,
        "free -h" to TermuxCommand.MEMORY,
        "nproc" to TermuxCommand.CPU,
    )

    private val privatePrefixes = listOf(
        "termux-clipboard-get",
        "termux-sms-list",
        "termux-contact-list",
        "termux-call-log",
        "termux-location",
        "termux-wifi-scaninfo",
        "termux-wifi-connectioninfo",
        "termux-telephony-",
        "termux-fingerprint",
        "termux-speech-to-text",
    )

    private val changingWords = setOf(
        "rm", "rmdir", "mv", "cp", "touch", "mkdir", "chmod", "ln", "tee",
        "gzip", "gunzip", "xz", "unxz", "zip", "unzip", "tar", "rsync", "scp", "sftp", "ssh", "sshd",
        "pkg", "apt", "apt-get", "pkill", "kill", "am", "iperf3", "clang", "make", "ffmpeg",
        "termux-setup-storage", "termux-change-repo", "termux-clipboard-set", "termux-notification",
        "termux-toast", "termux-vibrate", "termux-torch", "termux-brightness", "termux-share",
        "termux-open-url", "termux-tts-speak", "termux-wake-lock", "termux-wake-unlock",
    )

    private val changingPatterns = listOf(
        Regex("""(^|[^0-9&<])>>?\s*(?!/dev/null)\S"""),
        Regex("""\bgit (add|commit|push|pull|init|clone|switch|stash|tag|fetch|merge|reset|checkout)\b"""),
        Regex("""\bnpm (install|i|init|run)\b"""),
        Regex("""\bpip (install|uninstall)\b"""),
        Regex("""\bpython -m (venv|http\.server)\b"""),
        Regex("""\bsed -i\b"""),
        Regex("""\bssh-keygen\b(?! -l)"""),
        Regex("""\bgpg --(full-generate-key|gen-key)\b"""),
        Regex("""\bopenssl enc\b"""),
        Regex("""\bproot-distro (install|remove|reset|login|run)\b"""),
        Regex("""\bnc\b.* -l\b"""),
        Regex("""\biperf3 -s\b"""),
    )

    fun load(context: Context): List<TermuxEntry> =
        parse(context.resources.openRawResource(R.raw.termux_library).bufferedReader().use { it.readText() })

    /** One entry per line: category, description, command and packages, separated by tabs. */
    fun parse(text: String): List<TermuxEntry> = text.lineSequence()
        .filter { it.isNotBlank() }
        .map { it.split('\t') }
        .filter { it.size >= 4 }
        .map { cols ->
            val command = cols[2]
            val changes = changes(command)
            val private = privateData(command)
            TermuxEntry(
                category = cols[0],
                description = cols[1],
                command = command,
                packages = cols[3],
                changes = changes,
                privateData = private,
                remote = if (changes || private) null else remoteByCommand[command],
            )
        }
        .toList()

    fun changes(command: String): Boolean {
        val first = command.trim().substringBefore(' ').substringAfterLast('/')
        return first in changingWords || changingPatterns.any { it.containsMatchIn(command) }
    }

    fun privateData(command: String): Boolean = privatePrefixes.any { command.trim().startsWith(it) }
}
