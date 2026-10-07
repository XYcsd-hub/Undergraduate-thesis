"""The only composition point for generic resource policies."""
from modules.fleet.policies import RESOURCE_POLICIES as fleet_policies
from modules.operations.policies import RESOURCE_POLICIES as operations_policies
from modules.energy.policies import RESOURCE_POLICIES as energy_policies
from modules.incidents.policies import RESOURCE_POLICIES as incidents_policies
from modules.maintenance.policies import RESOURCE_POLICIES as maintenance_policies
from modules.geofences.policies import RESOURCE_POLICIES as geofences_policies

RESOURCE_POLICIES = {key: value for group in (fleet_policies, operations_policies, energy_policies, incidents_policies, maintenance_policies, geofences_policies,) for key, value in group.items()}
BY_MODEL = {policy.model: policy for policy in RESOURCE_POLICIES.values()}
