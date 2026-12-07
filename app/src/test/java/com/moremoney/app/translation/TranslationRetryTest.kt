package com.moremoney.app.translation

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TranslationRetryTest {
    @Test fun transientFailuresAreRetriedWithDelaysAndCanRecover() = runTest {
        val attempts = mutableListOf<Long>()
        val translated = retryTransientInference {
            attempts += testScheduler.currentTime
            "Translated".takeIf { attempts.size == 3 }
        }
        assertEquals("Translated", translated)
        assertEquals(listOf(0L, 250L, 750L), attempts)
    }

    @Test fun exhaustedRetriesAreBoundedAndDoNotPoisonLaterWork() = runTest {
        var attempts = 0
        assertNull(retryTransientInference<String> {
            attempts++
            null
        })
        assertEquals(3, attempts)
        assertEquals("Recovered", retryTransientInference {
            attempts++
            "Recovered"
        })
        assertEquals(4, attempts)
    }

    @Test fun aTemporaryJavaAllocationFailureCanRecover() = runTest {
        var attempts = 0
        val translated = retryTransientInference {
            if (++attempts == 1) throw OutOfMemoryError("Test allocation failure")
            "Recovered"
        }
        assertEquals("Recovered", translated)
        assertEquals(2, attempts)
        assertEquals(250L, testScheduler.currentTime)
    }

    @Test fun successfulEmptyOrEchoOutputsAreNotRetried() = runTest {
        for (response in listOf("", "same source")) {
            var attempts = 0
            assertEquals(response, retryTransientInference {
                attempts++
                response
            })
            assertEquals(1, attempts)
        }
        assertEquals(0L, testScheduler.currentTime)
    }
}
