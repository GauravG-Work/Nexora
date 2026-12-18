import os
import secrets
import subprocess
import time
import unittest
import uuid
from pathlib import Path


MIGRATIONS = Path(__file__).resolve().parents[2] / "backend/database/migrations"
POSTGRES = "pgvector/pgvector:0.8.1-pg16"
FLYWAY = "flyway/flyway:11.3.4"


def docker(*args, env=None, check=True):
    return subprocess.run(
        ["docker", *args], env=env, text=True, capture_output=True,
        timeout=600, check=check,
    )


class MigrationTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.container = "nexora-db-test-" + uuid.uuid4().hex[:12]
        cls.env = os.environ.copy()
        cls.env["POSTGRES_PASSWORD"] = secrets.token_urlsafe(32)
        cls.env["FLYWAY_PASSWORD"] = cls.env["POSTGRES_PASSWORD"]
        cls.env["FLYWAY_USER"] = "nexora"
        cls.env["FLYWAY_URL"] = "jdbc:postgresql://127.0.0.1:5432/nexora"
        cls.addClassCleanup(lambda: docker("rm", "-f", cls.container, check=False))
        docker("run", "-d", "--name", cls.container,
               "--label", "com.nexora.project=true", "--memory=512m", "--memory-swap=512m",
               "-e", "POSTGRES_PASSWORD",
               "-e", "POSTGRES_USER=nexora", "-e", "POSTGRES_DB=nexora",
               POSTGRES, env=cls.env)
        for _ in range(90):
            ready = docker("exec", cls.container, "pg_isready", "-U", "nexora",
                           "-d", "nexora", check=False)
            if ready.returncode == 0:
                break
            time.sleep(1)
        else:
            raise RuntimeError("PostgreSQL did not become ready")
        cls.migration_runs = []
        for _ in range(2):
            result = docker(
                "run", "--rm", "--label", "com.nexora.project=true",
                "--memory=384m", "--memory-swap=384m",
                "--network", "container:" + cls.container,
                "-e", "FLYWAY_URL", "-e", "FLYWAY_USER", "-e", "FLYWAY_PASSWORD",
                "--mount", f"type=bind,source={MIGRATIONS},target=/flyway/sql,readonly",
                FLYWAY, "migrate", env=cls.env,
            )
            cls.migration_runs.append(result.stdout + result.stderr)

    @classmethod
    def sql(cls, query, check=True):
        return docker("exec", cls.container, "psql", "-U", "nexora", "-d", "nexora",
                      "-v", "ON_ERROR_STOP=1", "-At", "-c", query, check=check)

    def test_migrations_are_idempotent(self):
        result = self.sql("SELECT count(*) FROM public.flyway_schema_history WHERE success")
        self.assertEqual(result.stdout.strip(), str(len(list(MIGRATIONS.glob("V*__*.sql")))))
        self.assertIn("up to date", self.migration_runs[1].lower())

    def test_vector_and_schemas(self):
        self.assertEqual(self.sql("SELECT vector_dims('[1,2,3]'::vector)").stdout.strip(), "3")
        result = self.sql("SELECT count(*) FROM pg_namespace WHERE nspname IN "
                          "('nexora_identity','nexora_incident','nexora_monitoring','nexora_remediation')")
        self.assertEqual(result.stdout.strip(), "4")

    def test_invalid_incident_is_rejected(self):
        result = self.sql("INSERT INTO nexora_incident.incidents "
                          "(title,severity,primary_service_id) VALUES "
                          "('invalid','SEV9',gen_random_uuid())", check=False)
        self.assertNotEqual(result.returncode, 0)

    def test_foreign_key_and_status_constraints(self):
        result = self.sql("INSERT INTO nexora_incident.incident_events "
                          "(incident_id,event_type) VALUES (gen_random_uuid(),'test')", check=False)
        self.assertNotEqual(result.returncode, 0)
        result = self.sql("INSERT INTO nexora_incident.services(name,environment) "
                          "VALUES ('test','local'); INSERT INTO nexora_incident.incidents "
                          "(title,severity,status,primary_service_id) SELECT 'test','SEV2','RESOLVED',id "
                          "FROM nexora_incident.services WHERE name='test'", check=False)
        self.assertNotEqual(result.returncode, 0)

    def test_action_idempotency_key_is_unique(self):
        result = self.sql("BEGIN; INSERT INTO nexora_remediation.actions "
                          "(incident_id,action_type,target_service,namespace,parameters,risk_level,idempotency_key) "
                          "SELECT gen_random_uuid(),'restart','svc','local','{}','LOW',k "
                          "FROM (SELECT gen_random_uuid() k) s CROSS JOIN generate_series(1,2); ROLLBACK;",
                          check=False)
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("duplicate key", result.stderr)


if __name__ == "__main__":
    unittest.main()
