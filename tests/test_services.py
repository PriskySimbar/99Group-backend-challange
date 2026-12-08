"""Build the three boot jars before running this integration test."""
import json
import os
from pathlib import Path
import shutil
import socket
import subprocess
import tempfile
import time
import unittest
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parents[1]


def request(url, payload=None, form=False):
    data = None
    headers = {}
    if payload is not None:
        data = (urlencode(payload) if form else json.dumps(payload)).encode()
        headers["Content-Type"] = "application/x-www-form-urlencoded" if form else "application/json"
    try:
        with urlopen(Request(url, data=data, headers=headers), timeout=8) as response:
            return response.status, json.load(response)
    except HTTPError as error:
        return error.code, json.load(error)


class ServicesTest(unittest.TestCase):
    def start(self, module, probe, *settings):
        jar, = [p for p in (ROOT / module / "build/libs").glob("*.jar") if not p.name.endswith("-plain.jar")]
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", 0))
            port = sock.getsockname()[1]
        url = f"http://127.0.0.1:{port}"
        java = Path(os.environ["JAVA_HOME"]) / "bin/java" if "JAVA_HOME" in os.environ else shutil.which("java")
        process = subprocess.Popen([str(java), "-jar", str(jar), f"--server.port={port}", *settings],
                                   cwd=self.directory.name, stdout=subprocess.DEVNULL)
        self.addCleanup(self.stop, process)
        for _ in range(160):
            if process.poll() is not None:
                self.fail(f"{module} exited with {process.returncode}")
            try:
                if request(url + probe)[0] == 200:
                    return url, process
            except (URLError, TimeoutError):
                pass
            time.sleep(0.25)
        self.fail(f"{module} failed to start")

    @staticmethod
    def stop(process):
        if process.poll() is None:
            process.terminate()
            process.wait(timeout=20)

    def test_property_workflow(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        users, user_process = self.start("user-service", "/users")
        listings, listings_process = self.start("listing-service", "/listings")
        api, _ = self.start("public-api", "/public-api/listings",
                            f"--services.users={users}", f"--services.listings={listings}")
        api += "/public-api"
        self.assertEqual(request(api + "/listings")[1], {"result": True, "listings": []})
        first = request(api + "/users", {"name": "Sari & Putra"})[1]["user"]
        second = request(users + "/users", {"name": "Dewi"}, form=True)[1]["user"]
        self.assertEqual(request(users + "/users?pageSize=1")[1]["users"], [second])
        self.assertEqual(request(users + "/users?pageSize=1&pageNum=2")[1]["users"], [first])
        self.assertEqual(request(users + f"/users/{first['id']}")[1]["user"], first)
        self.assertEqual(first["name"], "Sari & Putra")
        self.assertEqual(first["createdAt"], first["updatedAt"])
        self.assertLess(abs(time.time() - first["createdAt"] / 1_000_000), 60)

        body = {"userId": first["id"], "listingType": "rent", "price": 6000}
        one = request(api + "/listings", body)[1]["listing"]
        two = request(api + "/listings", dict(body, userId=second["id"], listingType="sale"))[1]["listing"]
        found = request(api + "/listings")[1]["listings"]
        self.assertEqual([item["id"] for item in found], [two["id"], one["id"]])
        self.assertEqual(found[1]["user"], first)
        self.assertNotIn("userId", found[1])
        self.assertEqual(request(api + "/listings?pageSize=1&pageNum=2")[1]["listings"], found[1:])
        self.assertEqual(request(api + f"/listings?userId={first['id']}")[1]["listings"], found[1:])
        self.assertEqual(request(api + "/users", {"name": "  "})[0], 400)
        self.assertEqual(request(api + "/listings?pageNum=0")[0], 400)
        self.assertEqual(request(api + "/listings", dict(body, price=0))[0], 400)
        self.assertEqual(request(api + "/listings", dict(body, listingType="lease"))[0], 400)
        self.assertEqual(request(api + "/listings", dict(body, userId=99999))[0], 404)
        self.assertEqual(request(users + "/users/99999")[0], 404)

        self.stop(user_process)
        self.assertEqual(request(api + "/listings")[0], 502)
        users, _ = self.start("user-service", "/users")
        self.assertEqual(request(users + f"/users/{first['id']}")[1]["user"], first)
        self.stop(listings_process)
        listings, _ = self.start("listing-service", "/listings")
        self.assertEqual(request(listings + "/listings")[1]["listings"], [two, one])


if __name__ == "__main__":
    unittest.main()
