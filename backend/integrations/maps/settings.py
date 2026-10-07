from dataclasses import dataclass
import os
import re

_credential_pattern = re.compile(r"[A-Za-z0-9_-]{8,128}\Z")

@dataclass(frozen=True, repr=False, slots=True)
class MapSettings:
    key: str = ""
    security_code: str = ""

def _registry_value(name):
    if os.name != "nt":
        return ""
    try:
        import winreg
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, "Environment", 0, winreg.KEY_READ) as registry:
            value, kind = winreg.QueryValueEx(registry, name)
        return value if kind in (winreg.REG_SZ, winreg.REG_EXPAND_SZ) and isinstance(value, str) else ""
    except (OSError, ImportError):
        return ""

def _setting(canonical, alias):
    # Process overrides remain useful for tests and an explicitly configured
    # launcher; a fresh HKCU read supplies user settings absent from its snapshot.
    for name in (canonical, alias):
        value = os.environ.get(name, "").strip()
        if value:
            return value if _credential_pattern.fullmatch(value) else ""
    for name in (canonical, alias):
        value = _registry_value(name).strip()
        if value:
            return value if _credential_pattern.fullmatch(value) else ""
    return ""

def read_map_settings():
    key = _setting("UNDERGRADUATE_AMAP_JSAPI_KEY", "AMAP_JSAPI_KEY")
    security_code = _setting("UNDERGRADUATE_AMAP_SECURITY_CODE", "AMAP_SECURITY_CODE")
    # A mistaken paste of the private code into both settings must never publish
    # a known private value through the anonymous public-key endpoint.
    if key and security_code and security_code.casefold() in key.casefold():
        key = ""
    return MapSettings(key=key, security_code=security_code)
