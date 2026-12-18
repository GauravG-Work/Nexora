import re
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


class RepositoryTests(unittest.TestCase):
    def test_required_phase_one_files(self):
        for path in (
            "README.md", "ARCHITECTURE.md", "CONTRIBUTING.md", "SECURITY.md",
            "docs/roadmap.md", "docs/agent-evaluation.md",
            "docs/decisions/001-service-boundaries.md", "scripts/dev-env.ps1",
            "backend/README.md", "ai-service/README.md", "frontend/README.md",
            "infrastructure/README.md", "monitoring/README.md",
        ):
            with self.subTest(path=path):
                self.assertTrue((ROOT / path).is_file())

    def test_local_markdown_links_resolve(self):
        for document in ROOT.rglob("*.md"):
            if any(part in {".tools", ".git", "node_modules", ".venv"}
                   for part in document.relative_to(ROOT).parts):
                continue
            for target in re.findall(r"\[[^\]]+\]\(([^)]+)\)", document.read_text(encoding="utf-8")):
                if "://" in target or target.startswith("#"):
                    continue
                with self.subTest(document=document, target=target):
                    self.assertTrue((document.parent / target.split("#")[0]).exists())


if __name__ == "__main__":
    unittest.main()
