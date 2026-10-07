"""Small immutable contract between business policies and application orchestration."""
from dataclasses import dataclass
from typing import Callable

@dataclass(frozen=True)
class ResourcePolicy:
    model: type
    readable: bool = False
    reportable: bool = False
    vehicle_link: bool = False
    prepare: Callable | None = None
    initialize: Callable | None = None
    after_update: Callable | None = None
    scope: Callable | None = None
    present: Callable | None = None
