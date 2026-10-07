"""Compatibility facade for the shared database boundary."""
from core.database import Base, SessionLocal, engine, get_db, check_schema_current as _check_schema_current, SCHEMA_REVISION, TEST_DATABASE_URL

def check_schema_current(bind=None):
    # Legacy CLI callers expect the complete model registry to be checked.
    import models
    return _check_schema_current(bind)
