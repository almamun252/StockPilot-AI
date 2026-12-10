"""Controlled development smoke test. Synthetic accounts; isolated ignored SQLite DB.
Run only in an environment approved to load the pinned SQLite JDBC native library.
"""
from pathlib import Path
import http.cookiejar
import json
import secrets
import socket
import subprocess
import time
import urllib.error
import urllib.request
import uuid

ROOT = Path(__file__).resolve().parents[1]
BACKEND = ROOT / "backend-java"


class Client:
    def __init__(self, base):
        self.base = base
        self.http = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
        self.token = None

    def call(self, method, path, expected, body=None):
        headers = {"Accept": "application/json"}
        if self.token:
            headers["X-CSRF-TOKEN"] = self.token
        if method in ("PATCH", "POST"):
            headers["Idempotency-Key"] = str(uuid.uuid4())
        data = None
        if body is not None:
            headers["Content-Type"] = "application/json"
            data = json.dumps(body).encode("utf-8")
        request = urllib.request.Request(self.base + path, data=data, headers=headers, method=method)
        try:
            response = self.http.open(request, timeout=15)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            status = response.code
            result = response.read()
        if status != expected:
            raise RuntimeError(f"{method} {path}: expected {expected}, received {status}; inspect local logs")
        return json.loads(result) if result else None

    def csrf(self):
        self.token = self.call("GET", "/auth/csrf", 200)["token"]

    def login(self, email, password):
        self.csrf()
        result = self.call("POST", "/auth/login", 200, {"email": email, "password": password})
        self.csrf()  # Login rotates both the session ID and CSRF secret.
        return result


def main():
    jar = BACKEND / "target/stockpilot-core-0.3.0-SNAPSHOT-server.jar"
    if not jar.exists():
        raise RuntimeError("Package the backend first; see PHASE04_MANUAL_VERIFICATION.md")
    output = BACKEND / "target/manual-smoke" / str(uuid.uuid4())
    output.mkdir(parents=True)
    database = output / "accounts.sqlite3"
    temp = BACKEND / ".maven/tmp"
    temp.mkdir(parents=True, exist_ok=True)
    with socket.socket() as listener:
        listener.bind(("127.0.0.1", 0))
        port = listener.getsockname()[1]
    arguments = ["java", "-Dorg.sqlite.tmpdir=" + str(temp), "-jar", str(jar),
                 "--spring.profiles.active=dev", "--stockpilot.database.path=" + str(database),
                 "--server.address=127.0.0.1", "--server.port=" + str(port)]
    password = secrets.token_urlsafe(24)
    flags = getattr(subprocess, "CREATE_NO_WINDOW", 0)
    steps = []
    with (output / "bootstrap.log").open("w", encoding="utf-8") as log:
        result = subprocess.run(arguments + ["--stockpilot.command=bootstrap-admin",
                                "--stockpilot.bootstrap.enabled=true", "--stockpilot.bootstrap.stdin=true"],
                                input="smoke-admin@example.invalid\nSynthetic administrator\n" + password + "\n",
                                text=True, encoding="utf-8", stdout=log, stderr=subprocess.STDOUT,
                                cwd=BACKEND, creationflags=flags, timeout=60)
    if result.returncode:
        raise RuntimeError("Bootstrap failed; inspect " + str(output / "bootstrap.log"))
    with (output / "server.log").open("w", encoding="utf-8") as log:
        process = subprocess.Popen(arguments, stdout=log, stderr=subprocess.STDOUT,
                                   cwd=BACKEND, creationflags=flags)
        try:
            base = f"http://127.0.0.1:{port}/api/v1"
            customer = Client(base)
            deadline = time.monotonic() + 45
            while True:
                if process.poll() is not None:
                    raise RuntimeError("Server exited; inspect " + str(output / "server.log"))
                try:
                    customer.call("GET", "/health", 200)
                    break
                except (OSError, RuntimeError):
                    if time.monotonic() >= deadline:
                        raise RuntimeError("Startup timed out; inspect " + str(output / "server.log"))
                    time.sleep(0.3)
            steps.append("Startup and health: 200")
            customer.csrf()
            user = customer.call("POST", "/auth/register", 201, {
                "email": "smoke-farmer@example.invalid", "password": password,
                "displayName": "Synthetic farmer", "role": "FARMER",
                "phone": "Synthetic fixture", "address": "Synthetic fixture"})
            assert user["status"] == "PENDING"
            steps.append("Farmer registration: 201, PENDING")
            admin = Client(base)
            admin.login("smoke-admin@example.invalid", password)
            admin.call("POST", "/users/" + user["id"] + "/status", 200,
                       {"status": "ACTIVE", "reason": "Synthetic smoke activation"})
            steps.append("Administrator login and activation: 200")
            customer.login("smoke-farmer@example.invalid", password)
            profile = customer.call("GET", "/me", 200)
            assert profile["id"] == user["id"] and profile["role"] == "FARMER"
            assert not any("password" in field.lower() or "hash" in field.lower() for field in profile)
            customer.call("GET", "/users/" + user["id"], 403)
            steps.append("Customer login, own profile: 200; administrative access: 403")
            customer.call("POST", "/auth/logout", 204)
            customer.call("GET", "/me", 401)
            steps.append("Logout: 204; subsequent own profile: 401")
        finally:
            process.terminate()
            try:
                process.wait(timeout=15)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait(timeout=10)
    result = {"status": "PASS", "database": str(database), "steps": steps,
              "credentials": "synthetic, generated in memory, never printed"}
    (output / "result.json").write_text(json.dumps(result, indent=2), encoding="utf-8")
    print("\n".join(steps))
    print("PASS. Local diagnostic directory: " + str(output))


if __name__ == "__main__":
    main()
