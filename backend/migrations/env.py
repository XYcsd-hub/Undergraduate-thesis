from logging.config import fileConfig
from alembic import context
from sqlalchemy import engine_from_config, pool
import os
from db import Base
import models  # noqa: F401
from config import DATABASE_URL

config=context.config
MIGRATION_URL=os.getenv("TEST_DATABASE_URL") or DATABASE_URL
config.set_main_option("sqlalchemy.url", MIGRATION_URL.replace("%", "%%"))
if config.config_file_name:
    fileConfig(config.config_file_name, disable_existing_loggers=False)
target_metadata=Base.metadata

def run_migrations_offline():
    context.configure(url=MIGRATION_URL,target_metadata=target_metadata,literal_binds=True,dialect_opts={"paramstyle":"named"})
    with context.begin_transaction(): context.run_migrations()

def run_migrations_online():
    provided_connection=config.attributes.get("connection")
    if provided_connection is not None:
        context.configure(connection=provided_connection,target_metadata=target_metadata,compare_type=True)
        with context.begin_transaction(): context.run_migrations()
        return
    connectable=engine_from_config(config.get_section(config.config_ini_section),prefix="sqlalchemy.",poolclass=pool.NullPool,hide_parameters=True)
    with connectable.connect() as connection:
        context.configure(connection=connection,target_metadata=target_metadata,compare_type=True)
        with context.begin_transaction(): context.run_migrations()

if context.is_offline_mode(): run_migrations_offline()
else: run_migrations_online()
