package xyz.digitalbank.demo.ui.common

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import xyz.digitalbank.demo.data.BankRepository

/**
 * Loads rates (GET api/v1/currencies) and the user's code (GET api/v1/user/currency) into [MoneyFormat].
 * Cached in memory: does nothing when already loaded unless [force]. Returns false if rates couldn't be loaded.
 */
suspend fun MoneyFormat.refresh(repository: BankRepository, force: Boolean = false): Boolean {
    if (isLoaded && !force) return true
    return coroutineScope {
        val rates = async { repository.currencies() }
        val mine = async { repository.userCurrency() }
        val list = rates.await().getOrNull() ?: return@coroutineScope false
        setRates(list)
        mine.await().getOrNull()?.code?.let { select(it) }
        true
    }
}

/** Saves the display currency on the server (shared with the web app) and selects it locally on success. */
suspend fun MoneyFormat.saveSelection(repository: BankRepository, code: String): ApiResult<Unit> =
    repository.setUserCurrency(code).map { select(it.code ?: code); Unit }
