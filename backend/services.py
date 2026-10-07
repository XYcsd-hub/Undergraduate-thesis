"""Compatibility facade; new code imports the module that owns each operation."""
from core.transactions import get_row, lock_business
from application.records import create_record, update_record, delete_record, prepare_values, scoped_query
from modules.fleet.service import vehicle_reference, check_lot
from modules.operations.service import ACTIVE, TERMINAL, assign_order, transition_order, require_state, release_person
from modules.energy.service import station_inventory, refresh_inventory, move_battery, record_charge, update_health
