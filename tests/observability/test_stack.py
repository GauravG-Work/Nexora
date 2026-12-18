import base64
import json
import os
import secrets
import subprocess
import tempfile
import time
import unittest
import urllib.parse
import urllib.request
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MON = ROOT / "monitoring"


def docker(*args, check=True, env=None):
    result = subprocess.run(["docker", *args], capture_output=True, text=True, timeout=600, env=env)
    if check and result.returncode:
        raise RuntimeError(result.stderr[-3000:])
    return result


def mount(source, target):
    return ["--mount", f"type=bind,source={source},target={target},readonly"]


def fetch(url, data=None, headers=None):
    request = urllib.request.Request(url, data=data, headers=headers or {})
    with urllib.request.urlopen(request, timeout=5) as response:
        body = response.read()
        return json.loads(body) if body else {}


class ObservabilityTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        logs = tempfile.TemporaryDirectory()
        cls.addClassCleanup(logs.cleanup)
        cls.log_dir = Path(logs.name)
        suffix = uuid.uuid4().hex[:10]
        network = "nexora-obs-" + suffix
        docker("network", "create", network)
        cls.addClassCleanup(lambda: docker("network", "rm", network, check=False))
        cls.urls = {}
        env = os.environ.copy()
        env["GF_SECURITY_ADMIN_PASSWORD"] = secrets.token_urlsafe(32)
        cls.grafana_auth = "Basic " + base64.b64encode(
            ("admin:" + env["GF_SECURITY_ADMIN_PASSWORD"]).encode()).decode()

        def start(alias, image, memory, port, options, command=()):
            name = alias + "-" + suffix
            cls.addClassCleanup(lambda: docker("rm", "-f", name, check=False))
            docker("run", "-d", "--name", name, "--network", network, "--network-alias", alias,
                   "--label", "com.nexora.project=true", f"--memory={memory}m",
                   f"--memory-swap={memory}m", "-p", f"127.0.0.1::{port}",
                   *options, image, *command, env=env)
            mapped = docker("port", name, f"{port}/tcp").stdout.strip().rsplit(":", 1)[1]
            cls.urls[alias] = "http://127.0.0.1:" + mapped
            return name

        start("loki", "grafana/loki:3.4.3", 256, 3100,
              mount(MON / "loki/loki.yml", "/etc/nexora/loki.yml"), ("-config.file=/etc/nexora/loki.yml",))
        start("tempo", "grafana/tempo:2.7.2", 256, 3200,
              mount(MON / "tempo/tempo.yml", "/etc/nexora/tempo.yml"), ("-config.file=/etc/nexora/tempo.yml",))
        collector = start("otel-collector", "otel/opentelemetry-collector-contrib:0.123.0", 160, 4318,
                          mount(MON / "otel/collector.yml", "/etc/nexora/collector.yml") +
                          mount(cls.log_dir, "/var/log/nexora"),
                          ("--config=/etc/nexora/collector.yml",))
        cls.collector = collector
        start("prometheus", "prom/prometheus:v3.3.1", 192, 9090,
              mount(MON / "prometheus/prometheus.yml", "/etc/prometheus/prometheus.yml") +
              mount(MON / "prometheus/rules.yml", "/etc/prometheus/rules.yml"))
        start("grafana", "grafana/grafana:11.6.1", 256, 3000,
              ["-e", "GF_SECURITY_ADMIN_PASSWORD"] +
              mount(MON / "grafana/provisioning", "/etc/grafana/provisioning") +
              mount(MON / "grafana/dashboards", "/var/lib/grafana/dashboards"))
        for alias, path in (("loki", "/ready"), ("tempo", "/ready"), ("otel-collector", "/v1/logs"),
                            ("prometheus", "/-/ready"), ("grafana", "/api/health")):
            for _ in range(90):
                try:
                    if alias == "otel-collector":
                        fetch(cls.urls[alias] + path, b"{}", {"Content-Type": "application/json"})
                    else:
                        urllib.request.urlopen(cls.urls[alias] + path, timeout=2).close()
                    break
                except OSError:
                    time.sleep(1)
            else:
                raise RuntimeError(alias + " failed to become ready")

    def test_otlp_logs_and_traces_are_queryable(self):
        now = time.time_ns()
        trace_id = uuid.uuid4().hex
        resource = {"attributes": [{"key": "service.name", "value": {"stringValue": "nexora-test"}}]}
        headers = {"Content-Type": "application/json"}
        logs = {"resourceLogs": [{"resource": resource, "scopeLogs": [{"logRecords": [
            {"timeUnixNano": str(now), "body": {"stringValue": "nexora-observability-check"}}]}]}]}
        traces = {"resourceSpans": [{"resource": resource, "scopeSpans": [{"spans": [
            {"traceId": trace_id, "spanId": "0123456789abcdef", "name": "nexora-test-span",
             "startTimeUnixNano": str(now), "endTimeUnixNano": str(now + 1000000)}]}]}]}
        fetch(self.urls["otel-collector"] + "/v1/logs", json.dumps(logs).encode(), headers)
        fetch(self.urls["otel-collector"] + "/v1/traces", json.dumps(traces).encode(), headers)
        query = urllib.parse.urlencode({"query": '{service_name="nexora-test"}', "limit": "10"})
        for _ in range(40):
            try:
                log_result = fetch(self.urls["loki"] + "/loki/api/v1/query_range?" + query)
                trace_result = fetch(self.urls["tempo"] + "/api/traces/" + trace_id)
                if "nexora-observability-check" in json.dumps(log_result) and "nexora-test-span" in json.dumps(trace_result):
                    return
            except OSError:
                pass
            time.sleep(1)
        self.fail("OTLP log or trace was not queryable")

    def test_prometheus_and_grafana_provisioning(self):
        query = urllib.parse.urlencode({"query": 'up{job="otel-collector"}'})
        for _ in range(40):
            data = fetch(self.urls["prometheus"] + "/api/v1/query?" + query)
            if any(row["value"][1] == "1" for row in data["data"]["result"]):
                break
            time.sleep(1)
        else:
            targets = fetch(self.urls["prometheus"] + "/api/v1/targets")
            self.fail("Prometheus did not scrape the collector: " + json.dumps(targets["data"]["activeTargets"]))
        sources = fetch(self.urls["grafana"] + "/api/datasources",
                        headers={"Authorization": self.grafana_auth})
        self.assertEqual({source["type"] for source in sources}, {"prometheus", "loki", "tempo"})
        dashboard = fetch(self.urls["grafana"] + "/api/dashboards/uid/nexora-health",
                          headers={"Authorization": self.grafana_auth})
        self.assertEqual(dashboard["dashboard"]["title"], "Nexora service health")

    def test_structured_file_logs_are_collected(self):
        (self.log_dir / "nexora-test-file.json").write_text(
            '{"message":"nexora-file-log-check"}\n', encoding="utf-8")
        query = urllib.parse.urlencode({"query": '{service_name="nexora-test-file.json"}', "limit": "10"})
        for _ in range(40):
            result = fetch(self.urls["loki"] + "/loki/api/v1/query_range?" + query)
            if "nexora-file-log-check" in json.dumps(result):
                return
            time.sleep(1)
        labels = fetch(self.urls["loki"] + "/loki/api/v1/label/service_name/values")
        logs = docker("logs", "--tail", "40", self.collector, check=False)
        self.fail("Structured file log was not collected. Labels: " + json.dumps(labels) + " Collector: " + logs.stderr[-4000:])


if __name__ == "__main__":
    unittest.main()
