import { ActionIcon, Button, Group, Menu, Paper, SimpleGrid, Skeleton, Text } from '@mantine/core'
import {
  IconBuildingBank,
  IconClipboardList,
  IconDots,
  IconMinus,
  IconPencil,
  IconPlus,
  IconTrash,
} from '@tabler/icons-react'
import { formatCurrency } from '../../utils/currency'
import type { Savings } from '../../types/expense'
import { ErrorState } from '../ErrorState'
import { DashboardSection } from './DashboardSection'

export function SavingsSection({
  savings,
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
            <Paper key={item.id} withBorder radius="md" p="sm" h="100%" style={{ display: 'flex', flexDirection: 'column' }}>
              <Group gap={6} wrap="nowrap" align="flex-start">
                <IconBuildingBank size={15} aria-hidden style={{ flexShrink: 0, marginTop: 2 }} />
                <Text size="sm" fw={600} title={item.name} style={{ minWidth: 0, overflowWrap: 'break-word' }}>
                  {item.name}
                </Text>
              </Group>
              <Text size="sm" fw={600} mt={4}>
                {formatCurrency(item.balance)}
              </Text>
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
          ))}
        </SimpleGrid>
      )}
    </DashboardSection>
  )
}
