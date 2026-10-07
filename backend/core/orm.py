"""ORM declaration primitives; importing models never creates a DB connection."""
from sqlalchemy import BigInteger, Boolean, Date, DateTime, Double, Index, Integer, String, Text, UniqueConstraint
from sqlalchemy.orm import DeclarativeBase, mapped_column

class Base(DeclarativeBase):
    pass

def model(name, table, fields, unique=(), *, required=(), indexes=(), constraint_names=None, module=None):
    constraint_names = constraint_names or {}
    constraints = [UniqueConstraint(*cols, name=constraint_names.get(cols)) for cols in unique]
    constraints += [Index(f"ix_{table}_{field}", field) for field in indexes]
    attrs = {"__tablename__": table, "__table_args__": tuple(constraints) + ({"mysql_charset": "utf8mb4", "mysql_collate": "utf8mb4_0900_as_cs"},)}
    if module:
        attrs["__module__"] = module
    types = {"str": String(255), "text": Text(), "int": Integer(), "long": BigInteger().with_variant(Integer(), "sqlite"), "float": Double(), "bool": Boolean(), "datetime": DateTime(), "date": Date()}
    for field, kind in fields.items():
        attrs[field] = mapped_column(types[kind], primary_key=True, autoincrement=True) if field == "id" else mapped_column(types[kind], nullable=field not in required)
    return type(name, (Base,), attrs)
