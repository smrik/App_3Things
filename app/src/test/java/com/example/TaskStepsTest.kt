package com.example

import com.example.data.Task
import com.example.data.readSteps
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TaskStepsTest {
    private val task = Task(1, "Reply to email")

    @Test fun preserveCheckedStepsAndRepeatedLabelsInOrder() {
        assertEquals(emptyList<String>(), task.readSteps())
        val saved = task.copy(subtasks = """["✓ Read","Reply","Reply"]""")
        assertEquals(listOf("✓ Read", "Reply", "Reply"), saved.readSteps())
    }

    @Test fun invalidStepsCannotBecomeTextInTheEditorOrBeSharedAsRealSteps() {
        for (invalid in listOf("broken", """["Read",null]""", "[42]", "[{}]")) {
            assertNull(task.copy(subtasks = invalid).readSteps())
        }
    }
}
