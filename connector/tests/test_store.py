import unittest
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from tempfile import TemporaryDirectory
from uuid import UUID

from three_things.store import Store, TaskError


class StoreTest(unittest.TestCase):
    def setUp(self):
        directory = TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.path = Path(directory.name) / "test.sqlite"
        self.store = Store(self.path)
        self.task = self.store.add_task("one", "Book train", notes="Return", request_id="first")

    def test_inbox_edit_schedule_complete_reopen(self):
        task_id = self.task["id"]
        self.assertEqual(str(UUID(task_id)), task_id)
        self.assertEqual(self.task, {
            "id": task_id, "title": "Book train", "notes": "Return",
            "completed": False, "date": None, "slot": None, "revision": 1,
        })
        changed = self.store.edit_task("one", task_id, 1, title="Book express")
        self.assertEqual(changed, {**self.task, "title": "Book express", "revision": 2})
        scheduled = self.store.move_task("one", task_id, 2, date="2028-02-29", slot=3)
        self.assertEqual(self.store.list_tasks("one", date="2028-02-29"), [scheduled])
        self.assertEqual(self.store.list_tasks("one", date="2028-03-01"), [])
        done = self.store.complete_task("one", task_id, 3)
        self.assertIs(done["completed"], True)
        self.assertEqual(self.store.list_tasks("one"), [])
        self.assertEqual(self.store.list_tasks("one", include_completed=True), [done])
        reopened = self.store.complete_task("one", task_id, 4, completed=False)
        self.assertIs(reopened["completed"], False)
        inbox = self.store.move_task("one", task_id, 5)
        self.assertIsNone(inbox["date"])
        self.assertIsNone(inbox["slot"])
        self.assertIsNone(self.store.edit_task("one", task_id, 6, notes="")["notes"])

    def test_owner_isolation_including_request_ids_and_slots(self):
        other = self.store.add_task("two", "Read", request_id="first")
        for owner, task in (("one", self.task), ("two", other)):
            self.store.move_task(owner, task["id"], 1, date="2026-02-10", slot=1)
            self.assertEqual([row["id"] for row in self.store.list_tasks(owner)], [task["id"]])
        with self.assertRaisesRegex(TaskError, "not found"):
            self.store.edit_task("two", self.task["id"], 2, title="Edited")
        with self.assertRaisesRegex(TaskError, "not found"):
            self.store.complete_task("two", self.task["id"], 1)
        with self.assertRaisesRegex(TaskError, "not found"):
            self.store.move_task("two", self.task["id"], 2)
        self.assertEqual(self.store.list_tasks("one")[0]["revision"], 2)

    def test_create_idempotency_survives_edits_and_reconnect(self):
        updated = self.store.edit_task("one", self.task["id"], 1, title="Book tickets")
        store = Store(self.path)
        self.assertEqual(store.add_task("one", "Book train", notes="Return", request_id="first"), updated)
        with self.assertRaisesRegex(TaskError, "request ID"):
            store.add_task("one", "Book train", request_id="first")
        self.assertEqual(store.list_tasks("one"), [updated])

    def test_concurrent_operations(self):
        def reserve(task_id):
            try:
                return self.store.move_task("one", task_id, 1, date="2026-12-11", slot=2)
            except TaskError as error:
                return str(error)

        with ThreadPoolExecutor(max_workers=4) as pool:
            adds = [pool.submit(self.store.add_task, "one", "Read", request_id="second") for _ in range(4)]
            created = {result.result()["id"] for result in adds}
            self.assertEqual(len(created), 1)
            results = list(pool.map(reserve, [self.task["id"], created.pop()]))
            self.assertEqual(sum(isinstance(item, dict) for item in results), 1)
            self.assertIn("occupied", next(item for item in results if isinstance(item, str)))
            tasks = self.store.list_tasks("one")
            self.assertEqual([task["revision"] for task in tasks], [1, 2])
            task_id = tasks[0]["id"]
            edits = [pool.submit(self.store.edit_task, "one", task_id, 1, title=text) for text in ("A", "B")]
            failures = [edit.exception() for edit in edits if edit.exception()]
            self.assertEqual(len(failures), 1)
            self.assertIsInstance(failures[0], TaskError)
            self.assertIn("changed", str(failures[0]))

    def test_invalid_inputs_leave_original_task_untouched(self):
        task_id = self.task["id"]
        for date, slot in [
            ("2026-02-29", 1), ("20260228", 1), ("2026-03-02", None),
            ("2026-03-02", 4), ("2026-03-02", True), (None, 2),
        ]:
            with self.subTest(date=date, slot=slot), self.assertRaises(TaskError):
                self.store.move_task("one", task_id, 1, date=date, slot=slot)
        with self.assertRaises(TaskError):
            self.store.add_task("", "task", request_id="x")
        with self.assertRaises(TaskError):
            self.store.edit_task("one", task_id, True, title="Edited")
        for fields in [{}, {"title": " "}, {"title": "a" * 501}, {"notes": "a" * 10001}]:
            with self.assertRaises(TaskError):
                self.store.edit_task("one", task_id, 1, **fields)
        self.assertEqual(self.store.list_tasks("one"), [self.task])
