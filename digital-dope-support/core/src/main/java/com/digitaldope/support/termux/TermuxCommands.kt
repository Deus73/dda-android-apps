package com.digitaldope.support.termux

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

const val TERMUX_PACKAGE = "com.termux"
const val TERMUX_PERMISSION = "com.termux.permission.RUN_COMMAND"

private const val TERMUX_BIN = "/data/data/com.termux/files/usr/bin"
private const val TERMUX_RUN_SERVICE = "com.termux.app.RunCommandService"
private const val TERMUX_ACTION = "com.termux.RUN_COMMAND"

/** The only commands support can ask for. They only read information and run inside Termux. */
enum class TermuxCommand(val id: String, val label: String, val description: String, val path: String, val args: List<String>) {
    SYSTEM("system", "Systeeminfo", "Toont het systeem en de kernel.", "$TERMUX_BIN/uname", listOf("-a")),
    STORAGE("storage", "Opslag", "Toont de vrije ruimte op het toestel.", "$TERMUX_BIN/df", listOf("-h")),
    UPTIME("uptime", "Bedrijfstijd", "Toont hoelang het toestel aan staat.", "$TERMUX_BIN/uptime", emptyList()),
    DATE("date", "Datum en tijd", "Toont de datum en tijd op het toestel.", "$TERMUX_BIN/date", emptyList()),
    MEMORY("memory", "Geheugen", "Toont het gebruikte en vrije geheugen.", "$TERMUX_BIN/free", listOf("-h")),
    CPU("cpu", "Processor", "Toont hoeveel processorkernen het toestel heeft.", "$TERMUX_BIN/nproc", emptyList());

    companion object {
        fun byId(id: String): TermuxCommand? = entries.firstOrNull { it.id == id }
    }
}

/** True when the Termux app is installed on this device. */
fun termuxInstalled(context: Context): Boolean =
    runCatching { context.packageManager.getPackageInfo(TERMUX_PACKAGE, 0) }.isSuccess

/** Intent for Termux's RUN_COMMAND service. It runs in the background and sends the output to [result]. */
fun termuxRunIntent(command: TermuxCommand, result: PendingIntent): Intent =
    Intent(TERMUX_ACTION)
        .setClassName(TERMUX_PACKAGE, TERMUX_RUN_SERVICE)
        .putExtra("com.termux.RUN_COMMAND_PATH", command.path)
        .putExtra("com.termux.RUN_COMMAND_ARGUMENTS", command.args.toTypedArray())
        .putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
        .putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", result)

private const val TERMUX_BASH = "/data/data/com.termux/files/usr/bin/bash"

/** Reads the command into the prompt for editing; it runs only after the user presses Enter. */
private const val TYPE_SCRIPT = "read -e -i \"\$1\" -p '\$ ' c; eval \"\$c\"; exec bash"

/**
 * Opens a Termux terminal with [command] already typed at the prompt. It is not run: the user checks it
 * and presses Enter. Termux must allow outside apps (allow-external-apps). Returns false when that fails.
 */
fun typeIntoTermux(context: Context, command: String): Boolean {
    if (!termuxInstalled(context)) return false
    val intent = Intent(TERMUX_ACTION)
        .setClassName(TERMUX_PACKAGE, TERMUX_RUN_SERVICE)
        .putExtra("com.termux.RUN_COMMAND_PATH", TERMUX_BASH)
        .putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", TYPE_SCRIPT, "bash", command))
    return runCatching { ContextCompat.startForegroundService(context, intent) }.isSuccess
}
