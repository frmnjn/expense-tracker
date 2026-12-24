import { Fragment, useMemo } from 'react'
import { Badge, Divider, Group, Skeleton, Stack, Text } from '@mantine/core'
import dayjs from 'dayjs'
import { useTransfers } from '../../hooks/useTransfers'
import { formatCurrency } from '../../utils/currency'
import { isDateInPeriod } from '../../utils/period'
import type { PeriodRange } from '../../types/expense'
import { ErrorState } from '../ErrorState'
import { DashboardSection } from './DashboardSection'

export function TransferHistory({
  period,
  calendar,
}: {
  period: string | null
  calendar: PeriodRange[]
}) {
  const { data, isPending, isError } = useTransfers()

  const transfers = useMemo(() => {
    if (!period) return []
    return (data?.transfers ?? []).filter((transfer) =>
      isDateInPeriod(transfer.dateTime, period, calendar),
    )
  }, [data, period, calendar])

  return (
    <DashboardSection
      title="Transfer Budget"
      subtitle={period ? `Transfer budget periode ${period}` : 'Transfer budget periode'}
    >
      {isPending ? (
        <Stack gap="sm">
          <Skeleton h={28} />
          <Skeleton h={28} />
          <Skeleton h={28} />
        </Stack>
      ) : isError ? (
        <ErrorState message="Gagal memuat riwayat transfer." />
      ) : transfers.length === 0 ? (
        <Text size="sm" c="dimmed" py="sm">
          Belum ada transfer budget pada periode ini.
        </Text>
      ) : (
        <Stack gap={0}>
          {transfers.map((transfer, index) => (
            <Fragment key={transfer.id}>
              {index > 0 && <Divider my="sm" />}
              <Group justify="space-between" align="center" wrap="nowrap" py="xs" gap="sm">
                <div style={{ minWidth: 0, flex: 1 }}>
                  <Group gap={6} wrap="nowrap">
                    <Text
                      size="sm"
                      fw={600}
                      truncate
                      {...(transfer.deletedAt ? { c: 'dimmed', td: 'line-through' } : {})}
                    >
                      {transfer.fromBudget} → {transfer.toBudget}
                    </Text>
                    {transfer.deletedAt && (
                      <Badge size="xs" color="gray" variant="light">
                        Dihapus
                      </Badge>
                    )}
                  </Group>
                  {transfer.description && (
                    <Text size="xs" c="dimmed" truncate>
                      {transfer.description}
                    </Text>
                  )}
                  <Text size="xs" c="dimmed">
                    {dayjs(transfer.dateTime).format('DD MMM YYYY, HH:mm')}
                  </Text>
                </div>
                <Text
                  size="sm"
                  fw={700}
                  ff="monospace"
                  c={transfer.deletedAt ? 'dimmed' : undefined}
                  td={transfer.deletedAt ? 'line-through' : undefined}
                  style={{ whiteSpace: 'nowrap' }}
                >
                  {formatCurrency(transfer.amount)}
                </Text>
              </Group>
            </Fragment>
          ))}
        </Stack>
      )}
    </DashboardSection>
  )
}
