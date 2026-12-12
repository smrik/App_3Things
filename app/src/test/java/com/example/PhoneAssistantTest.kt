package com.example

import com.example.assistant.*
import com.example.data.Task
import com.example.data.localDay
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

internal class TestPhoneApi : PhoneApi {
    val invite = "https://phone.example.org#" + "c".repeat(32)
    private val session = PhoneLink("https://phone.example.org", "t".repeat(43))
    var offline = false
    var revoked = false
    val exchanges = mutableListOf<List<PhoneTask>>()
    var proposal: PhoneDraft? = null

    override suspend fun connect(invite: String): PhoneLink {
        assertEquals(this.invite, invite)
        return session
    }

    override suspend fun sync(
        link: PhoneLink, today: String, tasks: List<PhoneTask>, dismissed: List<String>,
    ): List<PhoneDraft> {
        assertEquals(session, link)
        assertEquals(localDay(), today)
        exchanges += tasks
        if (offline) throw IOException()
        if (revoked) throw PhoneRevoked()
        proposal = proposal?.takeIf { it.id !in dismissed && tasks.any { row -> row.ref == it.ref && !row.completed } }
        return listOfNotNull(proposal)
    }

    override suspend fun disconnect(link: PhoneLink) {
        assertEquals(session, link)
        if (offline) throw IOException()
        revoked = true
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhoneAssistantTest {
    @get:Rule val folder = TemporaryFolder()
    private val api = TestPhoneApi()
    private val task = Task(1, "Finally deal with those emails", notes = "Private",
        subtasks = """["✓ Open mail"]""", targetDate = localDay(), isFocus = true, focusSlot = 1)
    private var board = listOf(task)
    private fun phone() = PhoneAssistant(folder.root, api) { board }

    @Test fun sharingIsOptInAndCoversThePlannerWithoutRevealingPrivateFieldsOrMergingDuplicates() = runBlocking {
        val link = phone()
        link.refresh()
        assertTrue(api.exchanges.isEmpty())
        board = listOf(task, task.copy(id = 2, focusSlot = 3),
            task.copy(id = 3, isCompleted = true, isFocus = false, focusSlot = null, completedDay = localDay()),
            Task(4, "Inbox", notes = "https://private.example", deadline = "2030-01-02"),
            task.copy(id = 5, targetDate = "2035-02-01"), task.copy(id = 6, title = "a".repeat(501)))
        link.connect(api.invite)
        val rows = api.exchanges.single()
        assertEquals(listOf(1, 3, 1, null, null), rows.map { it.slot })
        assertEquals("2035-02-01", rows[2].date)
        assertEquals("2030-01-02", rows[3].deadline)
        assertTrue(rows[4].completed)
        assertEquals(localDay(), rows[4].completedDay)
        assertTrue(rows.all { it.notes == null && it.steps.isEmpty() })
        assertNotEquals(rows[0].ref, rows[1].ref)
        assertTrue(rows.all { it.ref.matches(Regex("[a-f0-9]{64}")) })
        api.proposal = PhoneDraft("b".repeat(32), rows[1].ref, listOf("Read one message."))
        val restarted = phone()
        restarted.refresh()
        assertNull(restarted.state.value.draftFor(task))
        assertEquals(api.proposal, restarted.state.value.draftFor(board[1]))
        assertEquals(rows, api.exchanges.last())
    }

    @Test fun optInsPersistIndependentlyAndClearOnDisconnect() = runBlocking {
        for (steps in listOf(true, false)) for (notes in listOf(true, false)) {
            api.revoked = false
            val link = phone()
            link.connect(api.invite, shareSteps = steps, shareNotes = notes)
            val restored = phone()
            restored.refresh()
            val row = api.exchanges.last().single()
            assertEquals(if (steps) listOf("✓ Open mail") else emptyList<String>(), row.steps)
            assertEquals(if (notes) task.notes else null, row.notes)
            assertEquals(steps, restored.state.value.shareSteps)
            assertEquals(notes, restored.state.value.shareNotes)
            restored.disconnect()
            assertEquals(PhoneState(), restored.state.value)
        }
    }

    @Test fun unreadableStepsNeverBecomeSharedText() = runBlocking {
        board = listOf(task.copy(subtasks = """["Read",null]"""), Task(2, "Inbox"))
        val link = phone()
        link.connect(api.invite, shareSteps = true)
        assertEquals("Inbox", api.exchanges.single().single().title)
        assertNotNull(link.state.value.error)
        link.disconnect()
        api.revoked = false
        link.connect(api.invite, shareSteps = false)
        assertEquals(2, api.exchanges.last().size)
        assertTrue(api.exchanges.last().all { it.steps.isEmpty() })
    }

    @Test fun thePilotLimitKeepsTodaysWorkAndReportsOmittedItems() = runBlocking {
        board = (1..1002).map { Task(10 + it, "Inbox $it") } + task
        val link = phone()
        link.connect(api.invite)
        assertEquals(1000, api.exchanges.single().size)
        assertEquals(task.title, api.exchanges.single().first().title)
        assertNotNull(link.state.value.error)
    }

    @Test fun staleDraftCannotFollowChangedStepsOrMovedCompletedOrReplacedTask() = runBlocking {
        val link = phone()
        link.connect(api.invite)
        val row = api.exchanges.single().single()
        api.proposal = PhoneDraft("b".repeat(32), row.ref, listOf("Read one message."))
        link.refresh()
        val snapshot = link.state.value
        assertEquals(api.proposal, snapshot.draftFor(task.copy(notes = "Changed locally")))
        val changed = listOf(task.copy(focusSlot = 3), task.copy(isCompleted = true),
            task.copy(targetDate = "2035-01-02"), task.copy(title = "Other title"), task.copy(deadline = "2035-01-01"),
            task.copy(id = 42), task.copy(dateCreated = task.dateCreated + 1), task.copy(subtasks = "[]"))
        for (next in changed) {
            assertNull(snapshot.draftFor(next))
            board = listOf(next)
            link.refresh()
            assertTrue(api.exchanges.last().none { it.ref == row.ref })
            assertTrue(link.state.value.pending.isEmpty())
        }
    }

    @Test fun dismissalSurvivesAnOfflineRestartAndDisconnectPreventsFurtherSharing() = runBlocking {
        val link = phone()
        link.connect(api.invite)
        val id = "e".repeat(32)
        api.proposal = PhoneDraft(id, api.exchanges.single().single().ref, listOf("Read one message."))
        link.refresh()
        api.offline = true
        link.dismiss(id)
        assertTrue(link.state.value.pending.isEmpty())
        api.offline = false
        val resumed = phone()
        resumed.refresh()
        assertNull(api.proposal)
        api.offline = true
        resumed.disconnect()
        assertTrue(resumed.state.value.disconnectPending)
        val attempts = api.exchanges.size
        val restarted = phone()
        restarted.refresh()
        assertTrue(restarted.state.value.disconnectPending)
        assertEquals(attempts, api.exchanges.size)
        api.offline = false
        restarted.refresh()
        phone().refresh()
        assertTrue(api.revoked)
        assertEquals(attempts, api.exchanges.size)
        assertNull(restarted.state.value.origin)
    }

    @Test fun revokedSessionForgetsTheLinkAndDropsPendingSteps() = runBlocking {
        val link = phone()
        link.connect(api.invite)
        api.proposal = PhoneDraft("f".repeat(32), api.exchanges.single().single().ref, listOf("Read one message."))
        link.refresh()
        assertEquals(1, link.state.value.draftCount)
        api.revoked = true
        link.refresh()
        assertNull(link.state.value.origin)
        assertEquals(0, link.state.value.draftCount)
        phone().refresh()
        assertEquals(3, api.exchanges.size)
    }
}
