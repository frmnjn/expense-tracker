import { useMemo } from 'react'
import { ActionIcon, Button, Group, Menu, Paper, Progress, SimpleGrid, Skeleton, Stack, Text } from '@mantine/core'
import {
  IconBuildingBank,
  IconClipboardList,
  IconDots,
  IconMinus,
  IconPencil,
  IconPlus,
  IconTrash,
} from '@tabler/icons-react'
import { useSavingsTransactions } from '../../hooks/useSavings'
import { formatCurrency } from '../../utils/currency'
import { isDateInPeriod } from '../../utils/period'
import type { PeriodRange, Savings } from '../../types/expense'
import { ErrorState } from '../ErrorState'
import { DashboardSection } from './DashboardSection'

function SavingsCard({
  item,
  period,
  calendar,
  onDeposit,
  onWithdraw,
  onHistory,
  onEdit,
  onDelete,
}: {
  item: Savings
  period: string | null
  calendar: PeriodRange[]
  onDeposit: (item: Savings) => void
  onWithdraw: (item: Savings) => void
  onHistory: (item: Savings) => void
  onEdit: (item: Savings) => void
  onDelete: (item: Savings) => void
}) {
  const { data } = useSavingsTransactions(item.id)

  const { deposit, withdraw } = useMemo(() => {
    let deposit = 0
    let withdraw = 0
    if (!period) return { deposit, withdraw }
    for (const t of data?.transactions ?? []) {
      if (t.deletedAt) continue
      if (!isDateInPeriod(t.dateTime, period, calendar)) continue
      if (t.type === 'DEPOSIT') deposit += t.amount
      else withdraw += t.amount
    }
    return { deposit, withdraw }
  }, [data, period, calendar])

  return (
    <Paper withBorder radius="md" p="sm" h="100%" style={{ display: 'flex', flexDirection: 'column' }}>
      <Group gap={6} wrap="nowrap" align="flex-start">
        <IconBuildingBank size={15} aria-hidden style={{ flexShrink: 0, marginTop: 2 }} />
        <Text size="sm" fw={600} title={item.name} style={{ minWidth: 0, overflowWrap: 'break-word' }}>
          {item.name}
        </Text>
      </Group>
      <Text size="sm" fw={600} mt={4}>
        {formatCurrency(item.balance)}
      </Text>
      {item.target != null && item.target > 0 && (() => {
        const percent = Math.min(100, Math.round((item.balance / item.target) * 100))
        const reached = item.balance >= item.target
        return (
          <Stack gap={2} mt={4}>
            <Progress
              value={percent}
              color={reached ? 'green' : 'blue'}
              size="sm"
              radius="xl"
              aria-label={`Progress target ${item.name}`}
            />
            <Text size="xs" c="dimmed">
              {reached
                ? `Tercapai · ${formatCurrency(item.balance)} / ${formatCurrency(item.target)}`
                : `${percent}% · ${formatCurrency(item.balance)} / ${formatCurrency(item.target)}`}
            </Text>
          </Stack>
        )
      })()}
      {(deposit > 0 || withdraw > 0) && (
        <Group gap={6} mt={2} wrap="wrap">
          {deposit > 0 && (
            <Text size="xs" fw={600} c="green">
              +{formatCurrency(deposit)}
            </Text>
          )}
          {withdraw > 0 && (
            <Text size="xs" fw={600} c="orange">
              -{formatCurrency(withdraw)}
            </Text>
          )}
        </Group>
      )}
      <Group justify="flex-end" align="center" wrap="nowrap" gap="xs" style={{ marginTop: 'auto', paddingTop: 4 }}>
        <Menu shadow="md" width={200} position="bottom-end">
          <Menu.Target>
            <ActionIcon size="sm" variant="subtle" color="gray" aria-label={`Menu ${item.name}`}>
              <IconDots size={16} />
            </ActionIcon>
          </Menu.Target>
          <Menu.Dropdown>
            <Menu.Item leftSection={<IconPlus size={16} />} onClick={() => onDeposit(item)}>
              Setor
            </Menu.Item>
            <Menu.Item leftSection={<IconMinus size={16} />} onClick={() => onWithdraw(item)}>
              Tarik
            </Menu.Item>
            <Menu.Item leftSection={<IconClipboardList size={16} />} onClick={() => onHistory(item)}>
              Riwayat mutasi
            </Menu.Item>
            <Menu.Item leftSection={<IconPencil size={16} />} onClick={() => onEdit(item)}>
              Edit Tabungan
            </Menu.Item>
            <Menu.Divider />
            <Menu.Item color="red" leftSection={<IconTrash size={16} />} onClick={() => onDelete(item)}>
              Hapus
            </Menu.Item>
          </Menu.Dropdown>
        </Menu>
      </Group>
    </Paper>
  )
}

export function SavingsSection({
  savings,
  period,
  calendar,
  isLoading,
  isError,
  onAdd,
  onDeposit,
  onWithdraw,
  onHistory,
  onEdit,
  onDelete,
}: {
  savings: Savings[]
  period: string | null
  calendar: PeriodRange[]
  isLoading: boolean
  isError: boolean
  onAdd: () => void
  onDeposit: (item: Savings) => void
  onWithdraw: (item: Savings) => void
  onHistory: (item: Savings) => void
  onEdit: (item: Savings) => void
  onDelete: (item: Savings) => void
}) {
  const total = savings.reduce((sum, item) => sum + item.balance, 0)

  return (
    <DashboardSection
      title="Tabungan"
      subtitle={savings.length > 0 ? `Total ${formatCurrency(total)} · ${savings.length} tabungan` : 'Tabungan terpisah dari budget'}
      action={
        <Button size="sm" radius="md" onClick={onAdd}>
          + Tabungan
        </Button>
      }
    >
      {isLoading ? (
        <SimpleGrid cols={{ base: 1, sm: 2 }} spacing="sm">
          <Skeleton h={72} radius="md" />
          <Skeleton h={72} radius="md" />
        </SimpleGrid>
      ) : isError ? (
        <ErrorState message="Gagal memuat tabungan." />
      ) : savings.length === 0 ? (
        <Text c="dimmed" py="md">
          Belum ada tabungan. Tambahkan tabungan pertama kamu.
        </Text>
      ) : (
        <SimpleGrid cols={{ base: 1, sm: 2 }} spacing="sm">
          {savings.map((item) => (
            <SavingsCard
              key={item.id}
              item={item}
              period={period}
              calendar={calendar}
              onDeposit={onDeposit}
              onWithdraw={onWithdraw}
              onHistory={onHistory}
              onEdit={onEdit}
              onDelete={onDelete}
            />
          ))}
        </SimpleGrid>
      )}
    </DashboardSection>
  )
}
