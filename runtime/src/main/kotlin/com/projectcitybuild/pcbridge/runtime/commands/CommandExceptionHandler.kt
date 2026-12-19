package com.projectcitybuild.pcbridge.runtime.commands

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.l10n.LocalizedComponentException
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.runtime.cooldowns.CooldownException
import kotlinx.coroutines.CancellationException
import org.bukkit.command.CommandSender

class CommandExceptionHandler private constructor() {
    companion object {
        fun catch(
            sender: CommandSender,
            e: Throwable,
        ) = when (e) {
            is LocalizedComponentException -> {
                sender.sendMessage(l10n.errors.commandErrorWithPrefix(e.component))
            }
            is IllegalStateException -> {
                sender.sendMessage(l10n.errors.commandErrorWithPrefix(e.message ?: "null"))
            }
            is ResponseParserError -> {
                when (e) {
                    is ResponseParserError.Validation -> {
                        sender.sendMessage(e.message?.let(l10n.errors::commandErrorWithPrefix) ?: l10n.errors.commandErrorValidationFailed)
                    }
                    is ResponseParserError.NotFound -> {
                        sender.sendMessage(e.message?.let(l10n.errors::commandErrorWithPrefix) ?: l10n.errors.commandErrorNotFound)
                    }
                    is ResponseParserError.Forbidden -> {
                        sender.sendMessage(
                            e.message?.takeIf { it.isNotBlank() }?.let(l10n.errors::commandErrorWithPrefix)
                                ?: l10n.errors.commandErrorNotPermitted,
                        )
                    }
                    is ResponseParserError.Conflict -> {
                        sender.sendMessage(e.message?.let(l10n.errors::commandErrorWithPrefix) ?: l10n.errors.commandErrorConflict)
                    }
                }
            }
            is CooldownException -> {
                sender.sendMessage(
                    l10n.errors.commandErrorCooldown(e.remainingTime.inWholeSeconds),
                )
            }
            else -> {
                sender.sendMessage(l10n.errors.commandUnexpectedError)
                logSync.error(e) { "Failed to execute command" }
            }
        }
    }
}

suspend fun runCommandSafely(
    sender: CommandSender,
    block: suspend () -> Unit,
) {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        CommandExceptionHandler.catch(sender, e)
    }
}

fun runCommandSafelySync(
    sender: CommandSender,
    block: () -> Unit,
) {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        CommandExceptionHandler.catch(sender, e)
    }
}
