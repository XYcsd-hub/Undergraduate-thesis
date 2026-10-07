from datetime import date, datetime, timedelta, timezone
import re
import secrets
from core.errors import fail

LOCAL_ZONE = timezone(timedelta(hours=8))

def now():
    return datetime.now(LOCAL_ZONE).replace(tzinfo=None)

def parse_datetime(value):
    if isinstance(value, datetime):
        parsed = value
    elif isinstance(value, str):
        try:
            parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
        except ValueError:
            raise ValueError("日期时间格式无效") from None
    else:
        raise ValueError("日期时间格式无效")
    if parsed.tzinfo is not None:
        parsed = parsed.astimezone(LOCAL_ZONE).replace(tzinfo=None)
    return parsed

def parse_date(value):
    if isinstance(value, date) and not isinstance(value, datetime):
        return value
    if not isinstance(value, str) or not re.fullmatch(r"\d{4}-\d{2}-\d{2}", value):
        raise ValueError("日历日期必须使用 YYYY-MM-DD")
    return date.fromisoformat(value)

def date_at_midnight(value):
    if isinstance(value, datetime) and value.time() == datetime.min.time() and value.tzinfo is None:
        return value  # Already validated by the route's request model.
    return datetime.combine(parse_date(value), datetime.min.time())

def parse_range(start, end):
    try:
        a, b = parse_datetime(start), parse_datetime(end)
    except ValueError:
        fail(400, "日期时间格式无效")
    if a > b:
        fail(400, "开始时间不能晚于结束时间")
    return a, b

def serial_value(value, field=None):
    if isinstance(value, datetime):
        if field in {"maintenanceDate", "nextMaintenanceDate"}:
            return value.date().isoformat()
        return value.replace(tzinfo=LOCAL_ZONE).isoformat()
    if isinstance(value, date):
        return value.isoformat()
    return value

def number(prefix):
    return prefix + now().strftime("%Y%m%d%H%M%S") + secrets.token_hex(6).upper()
