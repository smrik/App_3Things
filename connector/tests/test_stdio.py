"""Exercise the connector through a real MCP subprocess using a disposable database."""

import sys
import tempfile
import unittest
from datetime import timedelta
from pathlib import Path

from mcp import ClientSession, StdioServerParameters
from mcp.client.stdio import stdio_client
from mcp.server.fastmcp import FastMCP
from mcp.server.fastmcp.exceptions import ToolError

from three_things.store import Store
from three_things.tools import register_tools


class StdioTest(unittest.IsolatedAsyncioTestCase):
    async def test_owner_comes_from_the_transport_on_every_call(self):
        with tempfile.TemporaryDirectory() as directory:
            server = FastMCP("3 Things")
            owner = "alice"
            register_tools(server, Store(Path(directory) / "test.sqlite"), lambda: owner)
            await server.call_tool("add_task", {"title": "Collect keys", "request_id": "one"})
            owner = "bob"
            _, result = await server.call_tool("list_tasks", {"owner": "alice"})
            self.assertEqual(result, {"tasks": []})
            owner = " "
            with self.assertRaises(ToolError):
                await server.call_tool("list_tasks", {})

    async def test_task_workflow(self):
        with tempfile.TemporaryDirectory() as directory:
            params = StdioServerParameters(
                command=sys.executable,
                args=["-m", "three_things", "--db", str(Path(directory) / "test.sqlite"), "stdio"],
                cwd=Path(__file__).resolve().parents[1],
            )
            async with (
                stdio_client(params) as streams,
                ClientSession(*streams, read_timeout_seconds=timedelta(seconds=15)) as client,
            ):
                await client.initialize()
                await self.check_workflow(client)

    async def check_workflow(self, client: ClientSession):
        tools = (await client.list_tools()).tools
        self.assertEqual(
            {tool.name: set(tool.inputSchema["properties"]) for tool in tools},
            {
                "list_tasks": {"date", "include_completed"},
                "add_task": {"title", "request_id", "notes"},
                "edit_task": {"task_id", "revision", "title", "notes"},
                "move_task": {"task_id", "revision", "date", "slot"},
                "complete_task": {"task_id", "revision", "completed"},
            },
        )

        async def call(name, **args):
            result = await client.call_tool(name, args)
            self.assertFalse(result.isError, result.content)
            self.assertIsNotNone(result.structuredContent)
            return result.structuredContent

        self.assertEqual((await call("list_tasks"))["tasks"], [])
        create = {"title": "Collect keys", "request_id": "test-key-request"}
        task = await call("add_task", **create)
        self.assertIsNone(task["date"])
        self.assertIsNone(task["slot"])
        self.assertEqual(await call("add_task", **create), task)
        self.assertEqual((await call("list_tasks"))["tasks"], [task])

        key = {"task_id": task["id"], "revision": task["revision"]}
        edited = await call("edit_task", **key, title="Collect spare keys", notes="At reception")
        self.assertEqual(edited["title"], "Collect spare keys")
        self.assertEqual(edited["notes"], "At reception")
        stale = await client.call_tool("complete_task", key)
        self.assertTrue(stale.isError)

        day = "2030-01-21"
        scheduled = await call("move_task", task_id=task["id"], revision=edited["revision"], date=day, slot=3)
        self.assertEqual((scheduled["date"], scheduled["slot"]), (day, 3))
        self.assertEqual((await call("list_tasks", date=day))["tasks"], [scheduled])
        done = await call("complete_task", task_id=task["id"], revision=scheduled["revision"])
        self.assertTrue(done["completed"])
        self.assertEqual((await call("list_tasks"))["tasks"], [])
        self.assertEqual((await call("list_tasks", date=day, include_completed=True))["tasks"], [done])
