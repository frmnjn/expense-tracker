import { Box, Divider, Group, Paper, Skeleton, Stack, Text } from '@mantine/core'
import { IconBuildingBank } from '@tabler/icons-react'
import { formatCurrency } from '../../utils/currency'
import { ErrorState } from '../ErrorState'

export function SpendingSummary({
  total,
  prevTotal,
  comparisonNote = 'dibanding periode sebelumnya',
  isLoading,
  isError,
  hasPeriod,
  savingsTotal,
  savingsCount,
  savingsLoading = false,
}: {
  total: number
  prevTotal: number | null
  comparisonNote?: string
  isLoading: boolean
  isError: boolean
  hasPeriod: boolean
  savingsTotal?: number
  savingsCount?: number
  savingsLoading?: boolean
}) {
  if (!hasPeriod || isLoading || isError) {
    return (
      <Paper withBorder p={{ base: 'md', sm: 'lg' }} radius="lg">
        <Text size="sm" c="dimmed" fw={600}>
          Pengeluaran
        </Text>
        {isLoading ? (
          <>
            <Skeleton h={40} mt="sm" w="55%" />
            <Skeleton h={14} mt="sm" w="35%" />
          </>
        ) : isError ? (
          <Box mt="sm">
            <ErrorState message="Gagal memuat ringkasan pengeluaran." />
          </Box>
        ) : (
          <Text size="sm" c="dimmed" mt="sm">
            Pilih periode untuk melihat ringkasan.
          </Text>
        )}
      </Paper>
    )
  }

  const prev = prevTotal
  const canCompare = prev !== null && prev > 0
  const deltaPct = canCompare && total !== prev ? ((total - prev) / prev) * 100 : null
  const goingDown = total < (prev ?? 0)

  return (
    <Paper withBorder p={{ base: 'md', sm: 'lg' }} radius="lg">
      <Group align="stretch" gap="lg" wrap="nowrap" visibleFrom="sm">
        <Stack gap={0} style={{ flex: 1, minWidth: 0 }}>
          <SpendingAmount
            total={total}
            deltaPct={deltaPct}
            canCompare={canCompare}
            goingDown={goingDown}
            comparisonNote={comparisonNote}
          />
        </Stack>
        <Divider orientation="vertical" />
        <SavingsHighlight
          savingsTotal={savingsTotal}
          savingsCount={savingsCount}
          isLoading={savingsLoading}
        />
      </Group>
      <Box hiddenFrom="sm">
        <SpendingAmount
          total={total}
          deltaPct={deltaPct}
          canCompare={canCompare}
          goingDown={goingDown}
          comparisonNote={comparisonNote}
        />
        <Divider my="md" />
        <SavingsHighlight
          savingsTotal={savingsTotal}
          savingsCount={savingsCount}
          isLoading={savingsLoading}
        />
      </Box>
    </Paper>
  )
}


function SpendingAmount({
  total,
  deltaPct,
  canCompare,
  goingDown,
  comparisonNote,
}: {
  total: number
  deltaPct: number | null
  canCompare: boolean
  goingDown: boolean
  comparisonNote: string
}) {
  return (
    <>
      <Text size="sm" c="dimmed" fw={600}>
        Pengeluaran
      </Text>
      <Text fw={800} ff="monospace" fz="clamp(1.9rem, 6vw, 2.6rem)" lh={1.1} mt={2}>
        {formatCurrency(total)}
      </Text>
      <Group gap={6} mt={4}>
        {deltaPct !== null ? (
          <>
            <Text fw={700} c={goingDown ? 'teal' : 'red'}>
              {goingDown ? '↓' : '↑'} {Math.abs(deltaPct).toFixed(1)}%
            </Text>
            <Text size="sm" c="dimmed">
              {goingDown ? 'Lebih hemat' : 'Lebih banyak'} {comparisonNote}
            </Text>
          </>
        ) : canCompare ? (
          <Text size="sm" c="dimmed">
            Sama dengan periode sebelumnya.
          </Text>
        ) : (
          <Text size="sm" c="dimmed">
            Belum ada data periode sebelumnya.
          </Text>
        )}
      </Group>
    </>
  )
}

function SavingsHighlight({
  savingsTotal,
  savingsCount,
  isLoading,
}: {
  savingsTotal?: number
  savingsCount?: number
  isLoading: boolean
}) {
  return (
    <Box style={{ flexShrink: 0, minWidth: 190 }}>
      <Group gap={6} wrap="nowrap">
        <IconBuildingBank size={16} aria-hidden />
        <Text size="sm" c="dimmed" fw={600}>
          Saldo Tabungan
        </Text>
      </Group>
      {isLoading ? (
        <>
          <Skeleton h={32} mt="sm" w={150} />
          <Skeleton h={14} mt="sm" w={90} />
        </>
      ) : (
        <>
          <Text fw={800} ff="monospace" fz="clamp(1.5rem, 4vw, 2rem)" lh={1.15} mt={2}>
            {formatCurrency(savingsTotal ?? 0)}
          </Text>
          <Text size="sm" c="dimmed" mt={4}>
            {savingsCount && savingsCount > 0
              ? `${savingsCount} tabungan aktif`
              : 'Belum ada tabungan'}
          </Text>
        </>
      )}
    </Box>
  )
}
