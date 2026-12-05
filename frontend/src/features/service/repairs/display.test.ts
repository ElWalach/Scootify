import { describe, expect, it } from 'vitest'
import type { StaffReport } from '../../../api/service/repairs'
import {
  defaultStep,
  groupReports,
  repairPlan,
  reportNumber,
  stepsDone,
  testLabel,
} from './display'

describe('repair stepper', () => {
  it('counts the finished steps of a report', () => {
    expect(stepsDone('nowe')).toBe(0)
    expect(stepsDone('przypisane')).toBe(1)
    expect(stepsDone('w_naprawie')).toBe(2)
    expect(stepsDone('rozwiazane')).toBe(3)
  })

  it('selects the next step by default, the last one for a finished repair', () => {
    expect(defaultStep('nowe')).toBe(0)
    expect(defaultStep('przypisane')).toBe(1)
    expect(defaultStep('w_naprawie')).toBe(2)
    expect(defaultStep('rozwiazane')).toBe(2)
  })

  it('plans the status calls in order from the stored status to the chosen step', () => {
    expect(repairPlan('nowe', 2)).toEqual(['przyjete', 'w_naprawie', 'naprawione'])
    expect(repairPlan('nowe', 0)).toEqual(['przyjete'])
    expect(repairPlan('przypisane', 2)).toEqual(['w_naprawie', 'naprawione'])
    expect(repairPlan('w_naprawie', 2)).toEqual(['naprawione'])
  })

  it('plans nothing when the chosen step is already done', () => {
    expect(repairPlan('w_naprawie', 1)).toEqual([])
    expect(repairPlan('rozwiazane', 2)).toEqual([])
  })
})

describe('labels and groups', () => {
  it('names the remote tests as on the design', () => {
    expect(testLabel('sygnal')).toBe('Sygnał dźwiękowy')
    expect(testLabel('hamulec')).toBe('Czujnik hamulca')
  })

  it('formats the report number like the design, Z-1182', () => {
    expect(reportNumber(1182)).toBe('Z-1182')
  })

  it('keeps the order of the API inside a group', () => {
    const report = (id: number, status: StaffReport['status']) => ({ id, status }) as StaffReport
    const reports = [report(3, 'nowe'), report(2, 'przypisane'), report(1, 'nowe')]
    expect(groupReports(reports, 'nowe').map((r) => r.id)).toEqual([3, 1])
    expect(groupReports(reports, 'rozwiazane')).toEqual([])
  })
})
