import { pickFields, resetForm, getErrorMessage, requiredText, optionalText, idValue, nonnegativeNumber, coordinates } from '../../shared/forms/fields.js'
import { toDateOnly, toShanghaiDateTime } from '../../shared/forms/datetime.js'
import { selectedVehicleId } from '../fleet/forms.js'

function eventFacts(form, vehicles, timeField) {
  const facts = {
    vehicleId: selectedVehicleId(form, vehicles), type: requiredText(form.type, '事件类型'),
    location: requiredText(form.location, '位置'), description: requiredText(form.description, '事件描述')
  }
  const time = toShanghaiDateTime(form[timeField])
  if (time) facts[timeField] = time
  return facts
}

export function violationPayload(form, vehicles) {
  return eventFacts(form, vehicles, 'violationTime')
}

export function accidentPayload(form, vehicles, admin = false) {
  const facts = eventFacts(form, vehicles, 'accidentTime')
  if (!admin) return facts
  return {
    ...facts, status: requiredText(form.status, '事故状态'),
    causeAnalysis: optionalText(form.causeAnalysis), responsibility: optionalText(form.responsibility),
    estimatedCost: nonnegativeNumber(form.estimatedCost, '预估费用'), handlingResult: optionalText(form.handlingResult)
  }
}
