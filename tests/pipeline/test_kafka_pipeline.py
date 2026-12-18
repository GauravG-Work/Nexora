import os
import secrets
import socket
import subprocess
import sys
import tempfile
import time
import unittest
import urllib.request
import uuid
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tests/backend"))
import test_incident_api as api

available_port = api.available_port
run_docker = api.run_docker


class PipelineTests(unittest.TestCase):
    request = api.IncidentApiTests.request

    @classmethod
    def setUpClass(cls):
        suffix = uuid.uuid4().hex[:10]
        db, broker = "nexora-pipe-db-" + suffix, "nexora-pipe-kafka-" + suffix
        env = os.environ.copy()
        password, cls.secret = secrets.token_urlsafe(32), secrets.token_urlsafe(48)
        env.update(POSTGRES_PASSWORD=password, FLYWAY_PASSWORD=password, FLYWAY_USER="nexora",
                   FLYWAY_URL="jdbc:postgresql://127.0.0.1:5432/nexora")
        cls.addClassCleanup(lambda: run_docker("rm", "-f", broker, db, check=False))
        run_docker("run", "-d", "--name", db, "--label", "com.nexora.project=true",
                   "--memory=512m", "--memory-swap=512m", "-p", "127.0.0.1::5432",
                   "-e", "POSTGRES_PASSWORD", "-e", "POSTGRES_USER=nexora",
                   "-e", "POSTGRES_DB=nexora", "pgvector/pgvector:0.8.1-pg16", env=env)
        for _ in range(90):
            if run_docker("exec", db, "pg_isready", "-U", "nexora", check=False).returncode == 0:
                break
            time.sleep(1)
        else:
            raise RuntimeError("Database startup timed out")
        run_docker("run", "--rm", "--label", "com.nexora.project=true",
                   "--memory=384m", "--memory-swap=384m", "--network", "container:" + db,
                   "-e", "FLYWAY_URL", "-e", "FLYWAY_USER", "-e", "FLYWAY_PASSWORD",
                   "--mount", f"type=bind,source={ROOT / 'backend/database/migrations'},target=/flyway/sql,readonly",
                   "flyway/flyway:11.3.4", "migrate", env=env)
        kafka_port = available_port()
        kafka_env = {
            "KAFKA_NODE_ID": "1", "KAFKA_PROCESS_ROLES": "broker,controller",
            "KAFKA_LISTENERS": "EXTERNAL://:9092,INTERNAL://:29092,CONTROLLER://:9093",
            "KAFKA_ADVERTISED_LISTENERS": f"EXTERNAL://127.0.0.1:{kafka_port},INTERNAL://localhost:29092",
            "KAFKA_LISTENER_SECURITY_PROTOCOL_MAP": "EXTERNAL:PLAINTEXT,INTERNAL:PLAINTEXT,CONTROLLER:PLAINTEXT",
            "KAFKA_CONTROLLER_LISTENER_NAMES": "CONTROLLER", "KAFKA_INTER_BROKER_LISTENER_NAME": "INTERNAL",
            "KAFKA_CONTROLLER_QUORUM_VOTERS": "1@localhost:9093",
            "KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR": "1",
            "KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR": "1",
            "KAFKA_TRANSACTION_STATE_LOG_MIN_ISR": "1",
            "KAFKA_HEAP_OPTS": "-Xms128m -Xmx256m",
        }
        args = ["run", "-d", "--name", broker, "--label", "com.nexora.project=true",
                "--memory=768m", "--memory-swap=768m", "-p", f"127.0.0.1:{kafka_port}:9092"]
        for key, value in kafka_env.items():
            args.extend(["-e", key + "=" + value])
        run_docker(*args, "apache/kafka:3.9.1")
        for _ in range(90):
            try:
                with socket.create_connection(("127.0.0.1", kafka_port), timeout=1):
                    break
            except OSError:
                time.sleep(1)
        else:
            raise RuntimeError("Kafka startup timed out")
        cls.broker = broker
        db_port = run_docker("port", db, "5432/tcp").stdout.strip().rsplit(":", 1)[1]
        env.update(NEXORA_DB_URL=f"jdbc:postgresql://127.0.0.1:{db_port}/nexora",
                   NEXORA_DB_USER="nexora", NEXORA_DB_PASSWORD=password,
                   NEXORA_JWT_SECRET=cls.secret, NEXORA_KAFKA_ENABLED="true",
                   NEXORA_KAFKA_BOOTSTRAP=f"127.0.0.1:{kafka_port}")
        cls.urls = {}
        for module in ("incident-service", "monitoring-service"):
            port = available_port()
            env["PORT"] = str(port)
            log = tempfile.TemporaryFile(mode="w+")
            cls.addClassCleanup(log.close)
            jar = ROOT / f"backend/{module}/target/{module}-0.1.0.jar"
            process = subprocess.Popen(["java", "-Xmx128m", "-XX:MaxMetaspaceSize=128m",
                                        "-jar", str(jar)], env=env, stdout=log, stderr=subprocess.STDOUT)
            def stop(p=process):
                p.terminate()
                try:
                    p.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    p.kill()
                    p.wait()
            cls.addClassCleanup(stop)
            url = f"http://127.0.0.1:{port}"
            for _ in range(120):
                try:
                    urllib.request.urlopen(url + "/actuator/health", timeout=1).close()
                    break
                except OSError:
                    if process.poll() is not None:
                        log.seek(0)
                        raise RuntimeError(module + " failed: " + log.read()[-3000:])
                    time.sleep(1)
            else:
                raise RuntimeError(module + " startup timed out")
            cls.urls[module] = url

    def test_detection_and_duplicate_delivery(self):
        self.url = self.urls["incident-service"]
        status, service = self.request("POST", "/api/v1/services", "OPERATOR",
                                       {"name": "pipeline", "environment": "local"})
        self.assertEqual(status, 200)
        self.url = self.urls["monitoring-service"]
        self.assertEqual(self.request("POST", "/api/v1/detection-rules", "OPERATOR", {
            "name": "error-rate", "enabled": True,
            "configuration": {"serviceId": service["id"], "errorRateThreshold": 0.2}})[0], 200)
        event = {"version": 1, "eventId": str(uuid.uuid4()), "correlationId": str(uuid.uuid4()),
                 "serviceId": service["id"], "observedAt": datetime.now(timezone.utc).isoformat(),
                 "errorRate": 0.8}
        for _ in range(2):
            self.assertEqual(self.request("POST", "/api/v1/telemetry", "OPERATOR", event)[0], 202)
        self.url = self.urls["incident-service"]
        for _ in range(60):
            status, incidents = self.request("GET", "/api/v1/incidents", "VIEWER")
            if status == 200 and incidents:
                break
            time.sleep(1)
        else:
            self.fail("No incident was detected")
        time.sleep(3)
        self.assertEqual(len(self.request("GET", "/api/v1/incidents", "VIEWER")[1]), 1)

    def test_malformed_event_goes_to_dead_letter(self):
        result = subprocess.run(
            ["docker", "exec", "-i", "-e", "KAFKA_HEAP_OPTS=-Xmx96m", self.broker,
             "/opt/kafka/bin/kafka-console-producer.sh", "--bootstrap-server", "localhost:29092",
             "--topic", "nexora.telemetry.v1"], input="invalid-json\n", text=True,
            capture_output=True, timeout=60, check=True)
        result = run_docker("exec", "-e", "KAFKA_HEAP_OPTS=-Xmx96m", self.broker,
                            "/opt/kafka/bin/kafka-console-consumer.sh", "--bootstrap-server", "localhost:29092",
                            "--topic", "nexora.telemetry.v1.DLT", "--from-beginning",
                            "--max-messages", "1", "--timeout-ms", "30000")
        self.assertIn("invalid-json", result.stdout)


if __name__ == "__main__":
    unittest.main()
