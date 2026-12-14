package eu.kanade.presentation.util

import android.content.Context
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.util.system.isOnline
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.data.source.NoResultsException
import tachiyomi.domain.source.model.SourceNotInstalledException
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import java.net.UnknownHostException
import java.security.cert.CertPathValidatorException

context(context: Context)
val Throwable.formattedMessage: String
    get() {
        // SY -->
        if (untrustedCertificate()) {
            return context.stringResource(SYMR.strings.exception_untrusted_network)
        }
        // SY <--
        when (this) {
            is HttpException -> return context.stringResource(MR.strings.exception_http, code)
            is UnknownHostException -> {
                return if (!context.isOnline()) {
                    context.stringResource(MR.strings.exception_offline)
                } else {
                    context.stringResource(MR.strings.exception_unknown_host, message ?: "")
                }
            }

            is NoResultsException -> return context.stringResource(MR.strings.no_results_found)
            is SourceNotInstalledException -> return context.stringResource(MR.strings.loader_not_implemented_error)
        }
        return when (val className = this::class.simpleName) {
            "Exception", "IOException" -> message ?: className
            else -> "$className: $message"
        }
    }

// SY -->
private fun Throwable.untrustedCertificate(): Boolean {
    val seen = HashSet<Throwable>()
    var current: Throwable? = this
    while (current != null && seen.add(current)) {
        if (current is CertPathValidatorException) return true
        if (current.message?.contains("Trust anchor for certification path not found") == true) {
            return true
        }
        current = current.cause
    }
    return false
}
// SY <--
