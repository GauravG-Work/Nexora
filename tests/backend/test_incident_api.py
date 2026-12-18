import base64
import hashlib
import hmac
import json
import os
import secrets
import socket
import subprocess
import tempfile
import time
import unittest
import urllib.error
import urllib.request
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MIGRATIONS = ROOT / "backend/database/migrations"
JAR = ROOT / "backend/incident-service/target/incident-service-0.1.0.jar"


def run_docker(*args, env=None, check=True):
    return subprocess.run(["docker", *args], env=env, capture_output=True,
                          text=True, check=check, timeout=600)


def available_port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


def encode(value):
    return base64.urlsafe_b64encode(value).rstrip(b"=").decode()


class IncidentApiTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        if not JAR.is_file():
            raise RuntimeError("Build the backend with mvn -f backend/pom.xml package first")
        name = "nexora-api-test-" + uuid.uuid4().hex[:12]
        password = secrets.token_urlsafe(32)
        cls.secret = secrets.token_urlsafe(48)
        env = os.environ.copy()
        env.update(POSTGRES_PASSWORD=password, FLYWAY_PASSWORD=password,
                   FLYWAY_USER="nexora", FLYWAY_URL="jdbc:postgresql://127.0.0.1:5432/nexora")
        cls.addClassCleanup(lambda: run_docker("rm", "-f", name, check=False))
        run_docker("run", "-d", "--name", name, "--label", "com.nexora.project=true",
                   "--memory=512m", "--memory-swap=512m", "-p", "127.0.0.1::5432",
                   "-e", "POSTGRES_PASSWORD", "-e", "POSTGRES_USER=nexora",
                   "-e", "POSTGRES_DB=nexora", "pgvector/pgvector:0.8.1-pg16", env=env)
        for _ in range(90):
            if run_docker("exec", name, "pg_isready", "-U", "nexora", check=False).returncode == 0:
                break
            time.sleep(1)
        else:
            raise RuntimeError("PostgreSQL startup timed out")
        run_docker("run", "--rm", "--label", "com.nexora.project=true",
                   "--memory=384m", "--memory-swap=384m", "--network", "container:" + name,
                   "-e", "FLYWAY_URL", "-e", "FLYWAY_USER", "-e", "FLYWAY_PASSWORD",
                   "--mount", f"type=bind,source={MIGRATIONS},target=/flyway/sql,readonly",
                   "flyway/flyway:11.3.4", "migrate", env=env)
        db_port = run_docker("port", name, "5432/tcp").stdout.strip().rsplit(":", 1)[1]
        port = available_port()
        cls.url = f"http://127.0.0.1:{port}"
        env.update(NEXORA_DB_URL=f"jdbc:postgresql://127.0.0.1:{db_port}/nexora",
                   NEXORA_DB_USER="nexora", NEXORA_DB_PASSWORD=password,
                   NEXORA_JWT_SECRET=cls.secret, PORT=str(port))
        log = tempfile.TemporaryFile(mode="w+")
        cls.addClassCleanup(log.close)
        cls.process = subprocess.Popen(
            ["java", "-Xmx160m", "-XX:MaxMetaspaceSize=128m", "-jar", str(JAR)],
            env=env, stdout=log, stderr=subprocess.STDOUT)
        def stop():
            cls.process.terminate()
            try:
                cls.process.wait(timeout=10)
            except subprocess.TimeoutExpired:
                cls.process.kill()
                cls.process.wait()
        cls.addClassCleanup(stop)
        for _ in range(90):
            try:
                urllib.request.urlopen(cls.url + "/actuator/health", timeout=1).close()
                return
            except (OSError, urllib.error.URLError):
                if cls.process.poll() is not None:
                    break
                time.sleep(1)
        log.seek(0)
        raise RuntimeError("Incident service startup failed: " + log.read()[-3000:])

    def request(self, method, path, role=None, data=None, key=None):
        headers = {}
        if role:
            header = encode(b'{"alg":"HS256","typ":"JWT"}')
            payload = encode(json.dumps({"sub": "test", "iss": "nexora-local", "role": role,
                                         "exp": int(time.time()) + 300}).encode())
            signing = header + "." + payload
            sig = encode(hmac.new(self.secret.encode(), signing.encode(), hashlib.sha256).digest())
            headers["Authorization"] = "Bearer " + signing + "." + sig
        if key:
            headers["Idempotency-Key"] = key
        body = None
        if data is not None:
            body = json.dumps(data).encode()
            headers["Content-Type"] = "application/json"
        req = urllib.request.Request(self.url + path, data=body, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=10) as response:
                payload = response.read()
                return response.status, json.loads(payload) if payload else None
        except urllib.error.HTTPError as error:
            return error.code, None

    def test_incident_lifecycle_and_idempotency(self):
        status, service = self.request("POST", "/api/v1/services", "OPERATOR",
                                       {"name": uuid.uuid4().hex, "environment": "local"})
        self.assertEqual(status, 200)
        data = {"title": "Database timeout", "severity": "SEV2", "serviceId": service["id"]}
        key = str(uuid.uuid4())
        status, incident = self.request("POST", "/api/v1/incidents", "OPERATOR", data, key)
        self.assertEqual(status, 201)
        status, replay = self.request("POST", "/api/v1/incidents", "OPERATOR", data, key)
        self.assertEqual(status, 201)
        self.assertEqual(incident["id"], replay["id"])
        data["title"] = "Different incident"
        self.assertEqual(self.request("POST", "/api/v1/incidents", "OPERATOR", data, key)[0], 409)
        path = "/api/v1/incidents/" + incident["id"]
        self.assertEqual(self.request("PATCH", path + "/status", "OPERATOR", {"status": "RESOLVED"})[1]["status"], "RESOLVED")
        self.assertEqual(self.request("POST", path + "/investigate", "OPERATOR")[0], 200)
        self.assertEqual(self.request("GET", path + "/evidence", "VIEWER")[1], [])

    def test_access_and_validation(self):
        self.assertEqual(self.request("GET", "/api/v1/incidents")[0], 401)
        self.assertEqual(self.request("POST", "/api/v1/services", "VIEWER", {"name": "x", "environment": "local"})[0], 403)
        self.assertEqual(self.request("GET", "/api/v1/incidents?size=999", "VIEWER")[0], 400)
        self.assertEqual(self.request("GET", "/api/v1/incidents/" + str(uuid.uuid4()), "VIEWER")[0], 404)

    def test_prometheus_metrics_are_exposed(self):
        with urllib.request.urlopen(self.url + "/actuator/prometheus", timeout=10) as response:
            metrics = response.read().decode()
        self.assertIn("jvm_memory_used_bytes", metrics)


if __name__ == "__main__":
    unittest.main()
