"""Composition of module-owned request contracts; no business behavior here."""
from pydantic import ValidationError
from core.errors import fail
from modules.fleet import schemas as fleet_schemas
from modules.operations import schemas as operations_schemas
from modules.energy import schemas as energy_schemas
from modules.incidents import schemas as incidents_schemas
from modules.maintenance import schemas as maintenance_schemas
from modules.geofences import schemas as geofences_schemas

_MODULES = (fleet_schemas, operations_schemas, energy_schemas, incidents_schemas, maintenance_schemas, geofences_schemas,)
ENUMS = {key: value for module in _MODULES for key, value in module.ENUMS.items()}
CREATE_FIELDS = {key: value for module in _MODULES for key, value in module.CREATE_FIELDS.items()}
UPDATE_FIELDS = {key: value for module in _MODULES for key, value in module.UPDATE_FIELDS.items()}
CREATE_SCHEMAS = {key: value for module in _MODULES for key, value in module.CREATE_SCHEMAS.items()}
UPDATE_SCHEMAS = {key: value for module in _MODULES for key, value in module.UPDATE_SCHEMAS.items()}

def validate_enum(model, field, value):
    if value is not None and (model, field) in ENUMS and value not in ENUMS[model, field]:
        fail(400, "请求参数错误")

def payload(model, data, update=False):
    try:
        schema = (UPDATE_SCHEMAS if update else CREATE_SCHEMAS)[model]
        return schema.model_validate(data).model_dump(exclude_unset=update)
    except ValidationError:
        fail(400, "请求参数错误，请检查必填项、字段类型和取值范围")
