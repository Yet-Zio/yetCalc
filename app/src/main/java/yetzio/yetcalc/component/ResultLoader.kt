package yetzio.yetcalc.component

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

private const val MAX_WAIT_MS = 500L

/**
 * Calculates off the main thread and delivers only the result of the latest expression. Results
 * arrive on [mainScope]. An older calculation can never overwrite a newer result.
 */
class ResultLoader(
    private val mainScope: CoroutineScope,
    private val evaluate: (String) -> CalcResult
) {
    // Because calculations are CPU-intensive, the default dispatcher is recommended.
    private val calcScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var running: Pair<String, Deferred<CalcResult>>? = null
    private var delivery: Job? = null

    /** Calculates [expression] for the live result, always again because settings may have changed. */
    fun load(expression: String, onResult: (CalcResult) -> Unit) {
        deliver(start(expression), onResult)
    }

    /**
     * Calculates [expression] for =. Waits shortly for the result, so that it is in place before
     * the next key is handled. Slow calculations continue in the background.
     */
    fun loadNow(expression: String, onResult: (CalcResult) -> Unit) {
        val calculation = running?.takeIf { it.first == expression }?.second ?: start(expression)
        val result = runBlocking { withTimeoutOrNull(MAX_WAIT_MS) { calculation.await() } }

        if (result == null) {
            deliver(calculation, onResult)
        } else {
            delivery?.cancel()
            onResult(result)
        }
    }

    fun cancel() {
        delivery?.cancel()
        delivery = null
        running?.second?.cancel()
        running = null
    }

    fun dispose() {
        cancel()
        calcScope.cancel()
    }

    private fun start(expression: String): Deferred<CalcResult> {
        running?.second?.takeIf { it.isActive }?.cancel()
        val calculation = calcScope.async {
            try {
                evaluate(expression)
            } catch (e: Exception) {
                CalcResult.Error.INVALID
            } catch (e: StackOverflowError) {
                CalcResult.Error.INVALID
            }
        }
        running = Pair(expression, calculation)
        return calculation
    }

    private fun deliver(calculation: Deferred<CalcResult>, onResult: (CalcResult) -> Unit) {
        delivery?.cancel()
        delivery = mainScope.launch { onResult(calculation.await()) }
    }
}
