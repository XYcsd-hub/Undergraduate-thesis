const STORAGE_KEY = 'ev_management_data'

const defaultState = {
  vehicles: [],
  workOrders: [],
  batteries: [],
  stations: [],
  personnel: [],
  geofences: [],
  violations: [],
  accidents: [],
  maintenanceRecords: [],
  parkingLots: []
}

export const storage = {
  load() {
    try {
      const saved = localStorage.getItem(STORAGE_KEY)
      if (saved) {
        const parsed = JSON.parse(saved)
        return { ...defaultState, ...parsed, lastSync: new Date().toISOString() }
      }
    } catch (e) {
      console.error('Failed to load from localStorage:', e)
    }
    return { ...defaultState, lastSync: null }
  },

  save(state) {
    try {
      const existingData = this.load()
      const data = {
        vehicles: state.vehicles !== undefined ? state.vehicles : existingData.vehicles,
        workOrders: state.workOrders !== undefined ? state.workOrders : existingData.workOrders,
        batteries: state.batteries !== undefined ? state.batteries : existingData.batteries,
        stations: state.stations !== undefined ? state.stations : existingData.stations,
        personnel: state.personnel !== undefined ? state.personnel : existingData.personnel,
        geofences: state.geofences !== undefined ? state.geofences : existingData.geofences,
        violations: state.violations !== undefined ? state.violations : existingData.violations,
        accidents: state.accidents !== undefined ? state.accidents : existingData.accidents,
        maintenanceRecords: state.maintenanceRecords !== undefined ? state.maintenanceRecords : existingData.maintenanceRecords,
        parkingLots: state.parkingLots !== undefined ? state.parkingLots : existingData.parkingLots,
        lastSync: new Date().toISOString()
      }
      localStorage.setItem(STORAGE_KEY, JSON.stringify(data))
      console.log('保存到 localStorage:', data)
      return true
    } catch (e) {
      console.error('Failed to save to localStorage:', e)
      return false
    }
  },

  clear() {
    localStorage.removeItem(STORAGE_KEY)
  }
}

export function useStorage() {
  const loadState = () => storage.load()
  const saveState = (state) => storage.save(state)
  const clearState = () => storage.clear()

  return { loadState, saveState, clearState }
}

export default { storage, useStorage }