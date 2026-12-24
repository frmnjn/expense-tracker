import { useMemo } from 'react'
import {
  ActionIcon,
  Button,
  Group,
  Menu,
  Paper,
  SimpleGrid,
  Skeleton,
  Text,
} from '@mantine/core'
import {
  IconAlertTriangle,
  IconArrowsExchange,
  IconClipboardList,
  IconDots,
  IconPencil,
  IconPlus,
  IconTag,
  IconTrash,
} from '@tabler/icons-react'
import { formatCurrency } from '../../utils/currency'
import type { BudgetSummary } from '../../types/expense'
import { ErrorState } from '../ErrorState'
import { DashboardSection } from './DashboardSection'

export interface BudgetCardData {
  name: string
  balance: number
  alertThreshold: number
  description?: string
}

export function BudgetHealth({
  budgets,
  byBudget,
  topUpTotals,
  isLoading,
  isError,
  onAddBudget,
  onTopUp,
  onHistory,
  onTransfer,
  onTransferHistory,
  onManageCategories,
  onEdit,
  onDelete,
}: {
  budgets: BudgetCardData[]
  byBudget: BudgetSummary[]
  topUpTotals: Record<string, number>
  isLoading: boolean
  isError: boolean
  onAddBudget: () => void
  onTopUp: (name: string) => void
  onHistory: (name: string) => void
  onTransfer: (name: string) => void
  onTransferHistory: (name: string) => void
  onManageCategories: (name: string) => void
  onEdit: (budget: { name: string; balance: number | undefined; alertThreshold: number | undefined; description: string | undefined }) => void
  onDelete: (name: string) => void
}) {
  const sorted = useMemo(() => {
    const level = (b: BudgetCardData): number => {
      if (b.balance < 0) return 0
      if (b.alertThreshold > 0 && b.balance < b.alertThreshold) return 1
      return 2
    }
    return [...budgets].sort((a, b) => level(a) - level(b) || a.balance - b.balance)
  }, [budgets])

  const infoOf = (name: string): BudgetSummary | undefined => byBudget.find((b) => b.budget === name)

  return (
    <DashboardSection
      title="Kesehatan Budget"
      subtitle={`${budgets.length} budget aktif`}
      action={
        <Button size="sm" radius="md" onClick={onAddBudget}>
          + Budget
        </Button>
      }
    >
      {isLoading ? (
        <SimpleGrid cols={2} spacing="sm">
          <Skeleton h={72} radius="md" />
          <Skeleton h={72} radius="md" />
          <Skeleton h={72} radius="md" />
          <Skeleton h={72} radius="md" />
        </SimpleGrid>
      ) : isError ? (
        <ErrorState message="Gagal memuat budget." />
      ) : budgets.length === 0 ? (
        <Text c="dimmed" py="md">
          Belum ada budget. Tambahkan budget pertama kamu.
        </Text>
      ) : (
        <SimpleGrid cols={2} spacing="sm">
          {sorted.map((b) => {
            const info = infoOf(b.name)
            const topUp = topUpTotals[b.name] ?? 0
            const negative = b.balance < 0
            const belowThreshold = b.alertThreshold > 0 && b.balance < b.alertThreshold
            const warning = negative || belowThreshold
            return (
              <Paper key={b.name} withBorder radius="md" p="sm" h="100%" style={{ display: 'flex', flexDirection: 'column' }}>
                <Group gap={6} wrap="nowrap" align="flex-start">
                  {warning && (
                    <IconAlertTriangle
                      size={15}
                      color={negative ? 'var(--mantine-color-red-6)' : 'var(--mantine-color-orange-6)'}
                      aria-hidden
                      style={{ flexShrink: 0, marginTop: 2 }}
                    />
                  )}
                  <Text size="sm" fw={600} title={b.name} style={{ minWidth: 0, overflowWrap: 'break-word' }}>
                    {b.name}
                  </Text>
                </Group>
                <Text size="sm" fw={600} c={negative ? 'red' : undefined} mt={4}>
                  {negative
                    ? `-${formatCurrency(Math.abs(b.balance))}`
                    : formatCurrency(b.balance)}
                </Text>
                {topUp > 0 && (
                  <Text size="xs" fw={600} c="green" mt={2}>
                    +{formatCurrency(topUp)}
                  </Text>
                )}
                {belowThreshold && (
                  <Text size="xs" c="orange" fw={600} mt={2}>
                    di bawah ambang {formatCurrency(b.alertThreshold)}
                  </Text>
                )}
                <Group justify="space-between" align="center" wrap="nowrap" gap="xs" style={{ marginTop: 'auto', paddingTop: 4 }}>
                  <Text size="xs" c="dimmed">
                    {info ? `${formatCurrency(info.amount)} · ${info.count} transaksi` : ''}
                  </Text>
                  <Menu shadow="md" width={220} position="bottom-end">
                    <Menu.Target>
                      <ActionIcon size="sm" variant="subtle" color="gray" aria-label={`Menu ${b.name}`} style={{ flexShrink: 0 }}>
                        <IconDots size={16} />
                      </ActionIcon>
                    </Menu.Target>
                    <Menu.Dropdown>
                      {b.description && (
                        <>
                          <Menu.Label style={{ whiteSpace: 'normal' }}>{b.description}</Menu.Label>
                          <Menu.Divider />
                        </>
                      )}
                      <Menu.Item leftSection={<IconPlus size={16} />} onClick={() => onTopUp(b.name)}>
                        Top-up
                      </Menu.Item>
                      <Menu.Item leftSection={<IconClipboardList size={16} />} onClick={() => onHistory(b.name)}>
                        Riwayat top-up
                      </Menu.Item>
                      <Menu.Item leftSection={<IconArrowsExchange size={16} />} onClick={() => onTransfer(b.name)}>
                        Transfer Saldo
                      </Menu.Item>
                      <Menu.Item leftSection={<IconClipboardList size={16} />} onClick={() => onTransferHistory(b.name)}>
                        Riwayat transfer
                      </Menu.Item>
                      <Menu.Item leftSection={<IconTag size={16} />} onClick={() => onManageCategories(b.name)}>
                        Kelola Kategori
                      </Menu.Item>
                      <Menu.Item leftSection={<IconPencil size={16} />} onClick={() => onEdit({ name: b.name, balance: b.balance, alertThreshold: b.alertThreshold, description: b.description })}>
                        Edit Budget
                      </Menu.Item>
                      <Menu.Divider />
                      <Menu.Item color="red" leftSection={<IconTrash size={16} />} onClick={() => onDelete(b.name)}>
                        Hapus
                      </Menu.Item>
                    </Menu.Dropdown>
                  </Menu>
                </Group>
              </Paper>
            )
          })}
        </SimpleGrid>
      )}
    </DashboardSection>
  )
}
