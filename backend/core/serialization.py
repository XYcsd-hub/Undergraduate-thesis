from core.clock import serial_value

def serialize(row):
    if row is None:
        return None
    return {c.name: serial_value(getattr(row, c.name), c.name)
            for c in row.__table__.columns if c.name not in {"passwordHash", "tokenHash"}}
