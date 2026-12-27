package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.quizapp.data.repository.QuizRepository
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShowTutorSettingTest {

    @Test
    fun `tutor is shown by default and the choice survives restart and backup`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = QuizRepository(context)
        assertTrue(repo.showTutor.value)

        repo.setShowTutor(false)
        assertFalse(QuizRepository(context).showTutor.value)

        val backup = repo.exportFullDatabaseToJson(includeImages = false)
        repo.setShowTutor(true)
        repo.importFullDatabaseFromJson(backup, replaceExisting = true)
        assertFalse(repo.showTutor.value)
    }
}
