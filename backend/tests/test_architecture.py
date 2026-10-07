"""Enforce dependency directions and the unchanged persistence contract."""
import ast
import json
import os
from pathlib import Path
import subprocess
import sys

from sqlalchemy import UniqueConstraint
from core.orm import Base

ROOT = Path(__file__).resolve().parents[1]


def production_sources():
    for path in ROOT.rglob("*.py"):
        if not {".venv", "tests", "migrations"}.intersection(path.parts):
            yield path, ast.parse(path.read_text(encoding="utf-8"))


def imports(tree):
    for node in ast.walk(tree):
        if isinstance(node, ast.ImportFrom) and node.level == 0 and node.module:
            yield node.module
        elif isinstance(node, ast.Import):
            yield from (alias.name for alias in node.names)


def test_core_and_business_rules_do_not_import_http_or_compatibility_layers():
    for path, tree in production_sources():
        relative = path.relative_to(ROOT)
        if relative.parts[0] == "core":
            assert not any(name.split(".")[0] in {"modules", "application", "web", "integrations", "fastapi", "starlette", "models", "services", "domain", "auth", "app"} for name in imports(tree)), relative
        if relative.parts[0] == "modules" and path.stem in {"models", "schemas", "policies", "service", "geometry"}:
            assert not any(name.split(".")[0] in {"web", "fastapi", "starlette", "app", "api_routes", "models", "services", "domain", "auth", "application"} for name in imports(tree)), relative


def test_production_import_graph_is_acyclic_and_has_no_wildcard_imports():
    graph = {}
    for path, tree in production_sources():
        name = ".".join(path.relative_to(ROOT).with_suffix("").parts)
        graph[name] = set(imports(tree))
        assert not any(isinstance(node, ast.ImportFrom) and any(alias.name == "*" for alias in node.names) for node in ast.walk(tree)), name
    visited = set()
    def visit(name, ancestors):
        assert name not in ancestors, " -> ".join([*ancestors, name])
        if name in visited:
            return
        for dependency in graph[name]:
            if dependency in graph:
                visit(dependency, [*ancestors, name])
        visited.add(name)
    for name in graph:
        visit(name, [])


def test_models_and_input_contracts_can_import_without_database_configuration():
    environment = os.environ.copy()
    for name in ("DB_USERNAME", "DB_PASSWORD", "TEST_DATABASE_URL"):
        environment.pop(name, None)
    result = subprocess.run([sys.executable, "-c", "import models; from modules.fleet.schemas import CREATE_SCHEMAS; assert len(CREATE_SCHEMAS) == 2"],
                            cwd=ROOT, env=environment, capture_output=True, text=True)
    assert result.returncode == 0, result.stderr


def test_all_table_columns_constraints_and_indexes_match_the_frozen_contract():
    actual = {}
    for name, table in Base.metadata.tables.items():
        actual[name] = {
            "columns": [(column.name, str(column.type), column.nullable, column.primary_key) for column in table.columns],
            "indexes": sorted((index.name, tuple(column.name for column in index.columns)) for index in table.indexes),
            "unique": sorted((str(constraint.name), tuple(column.name for column in constraint.columns)) for constraint in table.constraints if isinstance(constraint, UniqueConstraint)),
            "mysql": dict(table.dialect_options["mysql"]),
        }
    expected = json.loads(Path(__file__).with_name("model_schema_contract.json").read_text(encoding="utf-8"))
    assert json.loads(json.dumps(actual)) == expected
