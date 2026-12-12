"""Private task lists. The caller supplies the authenticated owner on each call."""

import hashlib
import json
import sqlite3
from contextlib import contextmanager
from datetime import date as calendar_date
from pathlib import Path
from uuid import uuid4


class TaskError(ValueError):
    """A validation or state conflict that can be shown to the user."""


# Bind the file before either the task store or OAuth creates any tables. Older
# nonempty files with no application_id belong to the standalone task service.
# The planner snapshot has broader consent than the earlier priority-only pilot.
# Never reuse that pilot's credentials for the expanded read permissions.
PHONE_ID = 0x33545032
TASK_ID = 0x33545453


def claim_database(db: sqlite3.Connection, *, phone: bool = False) -> None:
    db.execute("BEGIN IMMEDIATE")
    current = db.execute("PRAGMA application_id").fetchone()[0]
    wanted = PHONE_ID if phone else TASK_ID
    if current == 0:
        if phone and db.execute("SELECT 1 FROM sqlite_master LIMIT 1").fetchone():
            raise ValueError("Phone mode requires a separate, empty database.")
        db.execute(f"PRAGMA application_id = {wanted}")
    elif current != wanted:
        raise ValueError("Wrong database for this mode. Use a separate database for phone access.")


_SCHEMA = """
CREATE TABLE IF NOT EXISTS tasks (
    owner TEXT NOT NULL,
    id TEXT NOT NULL,
    title TEXT NOT NULL,
    notes TEXT,
    date TEXT,
    slot INTEGER CHECK (slot BETWEEN 1 AND 3),
    completed INTEGER NOT NULL DEFAULT 0 CHECK (completed IN (0, 1)),
    revision INTEGER NOT NULL DEFAULT 1,
    PRIMARY KEY (owner, id),
    CHECK ((date IS NULL) = (slot IS NULL)),
    UNIQUE (owner, date, slot)
);
CREATE TABLE IF NOT EXISTS task_requests (
    owner TEXT NOT NULL,
    request_id TEXT NOT NULL,
    payload_hash BLOB NOT NULL,
    task_id TEXT NOT NULL,
    PRIMARY KEY (owner, request_id),
    FOREIGN KEY (owner, task_id) REFERENCES tasks (owner, id) ON DELETE CASCADE
);
"""

_FIELDS = "id, title, notes, date, slot, completed, revision"


def _task(row: sqlite3.Row) -> dict:
    return {**row, "completed": bool(row["completed"])}


def _text(value: str, label: str, limit: int) -> str:
    if not isinstance(value, str) or not value.strip() or len(value) > limit or "\0" in value:
        raise TaskError(f"{label} must contain 1 to {limit} characters.")
    return value


def _notes(value: str | None) -> str | None:
    if value is None or value == "":
        return None
    return _text(value, "Notes", 10_000).strip()


def _validate_date(value: str) -> None:
    try:
        if calendar_date.fromisoformat(value).isoformat() == value:
            return
    except (ValueError, TypeError):
        pass
    raise TaskError("Choose a valid calendar date in YYYY-MM-DD format.")


class Store:
    def __init__(self, path: str | Path):
        self.path = path
        with self._connection() as db:
            claim_database(db)
            db.executescript(_SCHEMA)

    @contextmanager
    def _connection(self, *, write: bool = False):
        db = sqlite3.connect(self.path, isolation_level=None)
        try:
            db.row_factory = sqlite3.Row
            db.execute("PRAGMA foreign_keys = ON")
            with db:
                if write:
                    # Serialize the request lookup and write, even across processes.
                    db.execute("BEGIN IMMEDIATE")
                yield db
        finally:
            db.close()

    def list_tasks(
        self, owner: str, *, date: str | None = None, include_completed: bool = False
    ) -> list[dict]:
        _text(owner, "Owner", 512)
        if date is not None:
            _validate_date(date)
        if not isinstance(include_completed, bool):
            raise TaskError("Include completed must be true or false.")
        with self._connection() as db:
            rows = db.execute(
                f"""SELECT {_FIELDS} FROM tasks
                    WHERE owner = ? AND (? IS NULL OR date = ?) AND (? OR completed = 0)
                    ORDER BY date, slot, rowid DESC""",
                (owner, date, date, include_completed),
            )
            return [_task(row) for row in rows]

    def add_task(
        self, owner: str, title: str, *, request_id: str, notes: str | None = None
    ) -> dict:
        _text(owner, "Owner", 512)
        _text(request_id, "Request ID", 128)
        title = _text(title, "Title", 500).strip()
        notes = _notes(notes)
        payload_hash = hashlib.sha256(json.dumps([title, notes]).encode()).digest()
        with self._connection(write=True) as db:
            prior = db.execute(
                "SELECT payload_hash, task_id FROM task_requests WHERE owner = ? AND request_id = ?",
                (owner, request_id),
            ).fetchone()
            if prior:
                if prior["payload_hash"] != payload_hash:
                    raise TaskError("This request ID was already used for a different task.")
                row = db.execute(
                    f"SELECT {_FIELDS} FROM tasks WHERE owner = ? AND id = ?",
                    (owner, prior["task_id"]),
                ).fetchone()
                return _task(row)

            task_id = str(uuid4())
            row = db.execute(
                f"INSERT INTO tasks (owner, id, title, notes) VALUES (?, ?, ?, ?) RETURNING {_FIELDS}",
                (owner, task_id, title, notes),
            ).fetchone()
            db.execute(
                "INSERT INTO task_requests (owner, request_id, payload_hash, task_id) VALUES (?, ?, ?, ?)",
                (owner, request_id, payload_hash, task_id),
            )
            return _task(row)

    def _update(self, owner: str, task_id: str, revision: int, **changes) -> dict:
        _text(owner, "Owner", 512)
        _text(task_id, "Task ID", 36)
        if type(revision) is not int or not 1 <= revision < 2**63 - 1:
            raise TaskError("Use the positive integer revision from the task list.")
        # Column names only come from the fixed keywords in the methods below.
        assignments = ", ".join(f"{key} = ?" for key in changes)
        with self._connection(write=True) as db:
            row = db.execute(
                f"""UPDATE tasks SET {assignments}, revision = revision + 1
                    WHERE owner = ? AND id = ? AND revision = ? RETURNING {_FIELDS}""",
                (*changes.values(), owner, task_id, revision),
            ).fetchone()
            if row:
                return _task(row)
            if db.execute("SELECT 1 FROM tasks WHERE owner = ? AND id = ?", (owner, task_id)).fetchone():
                raise TaskError("Task has changed. Refresh the list before editing.")
            raise TaskError("Task not found.")

    def edit_task(
        self, owner: str, task_id: str, revision: int, *, title: str | None = None, notes: str | None = None
    ) -> dict:
        changes = {}
        if title is not None:
            changes["title"] = _text(title, "Title", 500).strip()
        if notes is not None:
            changes["notes"] = _notes(notes)
        if not changes:
            raise TaskError("Supply a title or notes to edit.")
        return self._update(owner, task_id, revision, **changes)

    def move_task(
        self, owner: str, task_id: str, revision: int, *, date: str | None = None, slot: int | None = None
    ) -> dict:
        if date is not None or slot is not None:
            if date is None or type(slot) is not int or slot not in (1, 2, 3):
                raise TaskError("Choose both a date and a slot from 1 to 3, or omit both for Inbox.")
            _validate_date(date)
        try:
            return self._update(owner, task_id, revision, date=date, slot=slot)
        except sqlite3.IntegrityError as exc:
            if exc.sqlite_errorcode != sqlite3.SQLITE_CONSTRAINT_UNIQUE:
                raise
            raise TaskError("This priority slot is occupied. Choose another slot or date.") from exc

    def complete_task(self, owner: str, task_id: str, revision: int, *, completed: bool = True) -> dict:
        if not isinstance(completed, bool):
            raise TaskError("Completed must be true or false.")
        return self._update(owner, task_id, revision, completed=completed)
