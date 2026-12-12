"""Exercise Android's JSON contract against the server with an SDK client, entirely in memory."""

import asyncio
import json
import sys

from tests.test_phone import ORIGIN, PhoneTest


async def run():
    case = PhoneTest()
    case.setUp()
    try:
        async with case.server():
            code, invitation = case.invite("local-test")
            tokens = await case.pair(invitation)
            print(f"{ORIGIN}#{code}", flush=True)
            async with case.session(tokens["access_token"]) as client:
                for line in sys.stdin:
                    request = json.loads(line)
                    if request == "suggest":
                        result = await case.call(client, "list_phone_tasks")
                        task, inbox, finished = result["tasks"]
                        assert not {"steps", "notes"}.intersection(task)
                        assert inbox["deadline"] == "2032-01-03" and finished["completed"]
                        details = await case.call(client, "get_phone_task", ref=task["ref"])
                        assert details["notes"] == (
                            "https://example.org/thread?id=42&view=recent\nShared text from Mail\nCheck the project update."
                        )
                        assert details["steps"] == ["✓ Open mail"]
                        assert task["title"] == "Finally deal with those emails" and task["slot"] == 2
                        draft = await case.propose(client, task, ["Open one unread email.", "Read its first line."])
                        print(draft["id"], flush=True)
                    else:
                        response = await case.browser.post(
                            request["path"], headers=request["headers"], content=request["body"].encode()
                        )
                        print(json.dumps({"status": response.status_code, "body": response.text}), flush=True)
    finally:
        case.doCleanups()


if __name__ == "__main__":
    asyncio.run(run())
