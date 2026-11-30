import { BatteryLow, CircleDot, Disc3, Ellipsis, Lightbulb, QrCode } from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import type { ReportCategory } from '../../../api/reports'

export const REPORT_CATEGORIES: { value: ReportCategory; label: string; icon: LucideIcon }[] = [
  { value: 'bateria', label: 'Rozładowana bateria', icon: BatteryLow },
  { value: 'hamulec', label: 'Uszkodzony hamulec', icon: Disc3 },
  { value: 'opona', label: 'Przebita opona', icon: CircleDot },
  { value: 'oswietlenie', label: 'Oświetlenie', icon: Lightbulb },
  { value: 'kod_qr', label: 'Nieczytelny kod QR', icon: QrCode },
  { value: 'inne', label: 'Inne', icon: Ellipsis },
]

export const categoryLabel = (value: ReportCategory) =>
  REPORT_CATEGORIES.find((c) => c.value === value)?.label ?? value
