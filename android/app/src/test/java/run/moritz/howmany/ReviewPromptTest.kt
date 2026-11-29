package run.moritz.howmany

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewPromptTest {
    private class Memory(override var counts: Int = 0, override var asked: Boolean = false) :
        ReviewPrompt.Memory

    private val memory = Memory()
    private var asks = 0
    private var storeAsks = true

    private fun follow(phases: Flow<CountPhase>, memory: Memory = this.memory) = runBlocking {
        ReviewPrompt(memory) {
                asks++
                storeAsks
            }
            .follow(phases)
    }

    /** The user counts [times] photos and leaves each count for the next photo. */
    private fun counts(times: Int) = flow {
        repeat(times) {
            emit(CountPhase.Marking)
            emit(CountPhase.Ready)
            emit(CountPhase.Counting)
            emit(CountPhase.Counted)
        }
        emit(CountPhase.Marking)
    }

    @Test
    fun `asks once the user leaves their fiftieth count`() {
        follow(counts(49))
        assertEquals(0, asks)

        follow(counts(1))
        assertEquals(1, asks)
    }

    @Test
    fun `does not ask while the user looks at the count`() {
        memory.counts = 49

        follow(
            flow {
                emit(CountPhase.Counting)
                emit(CountPhase.Counted)
            }
        )

        assertEquals(0, asks)
    }

    @Test
    fun `asks only once`() {
        follow(counts(120))

        assertEquals(1, asks)
    }

    @Test
    fun `asks again after the next count if the store could not ask`() {
        storeAsks = false
        follow(counts(50))
        assertEquals(1, asks)

        storeAsks = true
        follow(counts(2))
        assertEquals(2, asks)
    }

    @Test
    fun `a restored count is no new count`() {
        memory.counts = 49

        follow(
            flow {
                emit(CountPhase.Empty)
                emit(CountPhase.Counted)
                emit(CountPhase.Empty)
            }
        )

        assertEquals(49, memory.counts)
        assertEquals(0, asks)
    }

    @Test
    fun `a failed count is no count`() {
        follow(
            flow {
                emit(CountPhase.Counting)
                emit(CountPhase.Ready)
            }
        )

        assertEquals(0, memory.counts)
    }
}
