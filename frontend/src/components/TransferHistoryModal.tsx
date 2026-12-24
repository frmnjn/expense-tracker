import { useMemo, useState } from 'react'
import { ActionIcon, Badge, Button, Group, Modal, Stack, Text } from '@mantine/core'
import { IconTrash } from '@tabler/icons-react'
import { useDeleteTransfer, useTransfers } from '../hooks/useTransfers'
import { useToast } from './Toast'
import { formatCurrency } from '../utils/currency'
import { getErrorMessage } from '../utils/error'
import { isDemoMode } from '../utils/demo'
import { isDateInPeriod } from '../utils/period'
import type { BudgetTransfer, PeriodRange } from '../types/expense'

function TransferHistoryModal({
  opened,
  budget,
  currentPeriod,
  calendar,
  onClose,
}: {
  opened: boolean
  budget: string
  currentPeriod: string
  calendar: PeriodRange[]
  onClose: () => void
}) {
  const { data: transfersData } = useTransfers()
  const deleteTransfer = useDeleteTransfer()
  const toast = useToast()
  const [pendingDelete, setPendingDelete] = useState<BudgetTransfer | null>(null)

  const history = useMemo(
    () =>
      (transfersData?.transfers ?? [])
        .filter((t) => t.fromBudget === budget || t.toBudget === budget)
        .slice(),
    [transfersData, budget],
  )

  const handleDelete = () => {
    if (!pendingDelete) return
    deleteTransfer.mutate(pendingDelete.id, {
      onSuccess: () => {
        toast.success('Transfer dihapus', { title: 'Berhasil' })
        setPendingDelete(null)
      },
      onError: (error) => toast.error(getErrorMessage(error), { title: 'Gagal' }),
    })
  }

  return (
    <>
      <Modal opened={opened} onClose={onClose} title={`Riwayat Transfer — ${budget}`} centered>
        {history.length === 0 ? (
          <Text c="dimmed" ta="center" py="lg">
            Belum ada transfer untuk budget ini.
          </Text>
        ) : (
          <Stack gap="sm">
            {history.map((t) => {
              const incoming = t.toBudget === budget
              const counterpart = incoming ? t.fromBudget : t.toBudget
              return (
                <Group key={t.id} justify="space-between" wrap="nowrap" gap="sm">
                  <div style={{ minWidth: 0, flex: 1 }}>
                    <Group gap={6} wrap="nowrap">
                      <Text size="sm" {...(t.deletedAt ? { c: 'dimmed', td: 'line-through' } : {})}>
                        {t.dateTime}
                      </Text>
                      {t.deletedAt && (
                        <Badge size="xs" color="gray" variant="light">
                          Dihapus
                        </Badge>
                      )}
                    </Group>
                    <Text size="xs" c="dimmed" truncate>
                      {incoming ? `Dari ${counterpart}` : `Ke ${counterpart}`}
                      {t.description ? ` · ${t.description}` : ''}
                    </Text>
                  </div>
                  <Group gap="xs" wrap="nowrap">
                    <Text
                      ff="monospace"
                      fw={600}
                      c={t.deletedAt ? 'dimmed' : incoming ? 'green' : 'red'}
                      td={t.deletedAt ? 'line-through' : undefined}
                      style={{ whiteSpace: 'nowrap' }}
                    >
                      {incoming ? '+' : '-'}
                      {formatCurrency(t.amount)}
                    </Text>
                    {!isDemoMode &&
                      !t.deletedAt &&
                      currentPeriod &&
                      isDateInPeriod(t.dateTime, currentPeriod, calendar) && (
                        <ActionIcon
                          color="red"
                          variant="subtle"
                          size="sm"
                          aria-label={`Hapus transfer ${t.dateTime}`}
                          onClick={() => setPendingDelete(t)}
                        >
                          <IconTrash size={16} />
                        </ActionIcon>
                      )}
                  </Group>
                </Group>
              )
            })}
          </Stack>
        )}
      </Modal>

      <Modal
        opened={!!pendingDelete}
        onClose={() => setPendingDelete(null)}
        title="Hapus transfer"
        centered
      >
        <Stack gap="xs">
          <Text>
            Yakin ingin menghapus transfer {pendingDelete ? formatCurrency(pendingDelete.amount) : ''}?
          </Text>
          <Text size="sm" c="red">
            Saldo kedua budget akan dikembalikan ke posisi sebelum transfer.
          </Text>
        </Stack>
        <Group justify="flex-end" mt="lg">
          <Button variant="default" onClick={() => setPendingDelete(null)}>
            Batal
          </Button>
          <Button color="red" loading={deleteTransfer.isPending} onClick={handleDelete}>
            Hapus
          </Button>
        </Group>
      </Modal>
    </>
  )
}

export default TransferHistoryModal
