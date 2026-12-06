import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class ReminderTest {
    private class Done : RuntimeException()

    @Test fun intervalsAndResumeWithoutDuplicates() {
        for (minutes in listOf(15, 30, 60, 120)) {
            val period = reminderPeriod(minutes)
            assertEquals(minutes * 60_000L, period)
            var now = 0L
            val calls = mutableListOf<Long>()
            try {
                runBlocking {
                    runReminders(period, {}, { now }, { step ->
                        now += if (now == period) 7 * period else step
                    }) {
                        calls += now
                        if (calls.size == 3) throw Done()
                    }
                }
            } catch (_: Done) {}
            assertEquals(listOf(period, 8 * period, 9 * period), calls)
        }
    }
}
