package yetzio.yetcalc

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import yetzio.yetcalc.component.CalcResult
import yetzio.yetcalc.component.ResultLoader
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

class ResultLoaderTest {
    private val results = CopyOnWriteArrayList<CalcResult>()

    // Like the main thread of the app: calls and results share one thread
    private val main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

    private fun onMain(block: () -> Unit) = runBlocking(main) { block() }

    private fun loader(delay: Long) = ResultLoader(CoroutineScope(main)) {
        Thread.sleep(delay)
        if (it == "crash") throw IllegalStateException()
        CalcResult.Value(it)
    }

    @Test
    fun equalsIsDeliveredBeforeTheNextKey() {
        val loader = loader(100)
        onMain {
            loader.load("7+8") { results.add(CalcResult.Value("live")) }
            loader.loadNow("7+8") { results.add(it) }
            results.add(CalcResult.Value("next key"))
        }
        assertEquals(listOf(CalcResult.Value("7+8"), CalcResult.Value("next key")), results.toList())
    }

    @Test
    fun onlyTheLatestResultIsDelivered() {
        val loader = loader(100)
        onMain { for (expr in listOf("1", "12", "123")) loader.load(expr) { results.add(it) } }
        Thread.sleep(400)
        assertEquals(listOf(CalcResult.Value("123")), results.toList())
    }

    @Test
    fun nothingIsDeliveredAfterCancel() {
        val loader = loader(50)
        onMain {
            loader.load("1") { results.add(it) }
            loader.cancel()
        }
        Thread.sleep(200)
        assertEquals(emptyList<CalcResult>(), results.toList())
    }

    @Test
    fun aCrashDoesNotStopLaterCalculations() {
        val loader = loader(0)
        onMain {
            loader.loadNow("crash") { results.add(it) }
            loader.loadNow("2") { results.add(it) }
        }
        assertEquals(listOf(CalcResult.Error.INVALID, CalcResult.Value("2")), results.toList())
    }
}
