import { useState } from 'react'
import { ActionIcon, Badge, Button, Group, Modal, Skeleton, Stack, Text } from '@mantine/core'
import { IconTrash } from '@tabler/icons-react'
import { useDeleteSavingsTransaction, useSavingsTransactions } from '../hooks/useSavings'
import { useToast } from './Toast'
import { formatCurrency } from '../utils/currency'
import { getErrorMessage } from '../utils/error'
import { isDemoMode } from '../utils/demo'
import { isDateInPeriod } from '../utils/period'
import type { PeriodRange, Savings, SavingsTransaction } from '../types/expense'

function SavingsHistoryModal({
  opened,
  savings,
  currentPeriod,
  calendar,
  onClose,
}: {
  opened: boolean
  savings: Savings | null
  currentPeriod: string
  calendar: PeriodRange[]
  onClose: () => void
}) {
  const { data, isPending, isError } = useSavingsTransactions(savings?.id ?? null)
  const deleteTransaction = useDeleteSavingsTransaction()
  const toast = useToast()
  const [pendingDelete, setPendingDelete] = useState<SavingsTransaction | null>(null)
  const history = data?.transactions ?? []

  const handleDelete = () => {
    if (!pendingDelete || !savings) return
    deleteTransaction.mutate(
      { id: savings.id, transactionId: pendingDelete.id },
      {
        onSuccess: () => {
          toast.success('Mutasi tabungan dihapus', { title: 'Berhasil' })
          setPendingDelete(null)
        },
        onError: (error) => toast.error(getErrorMessage(error), { title: 'Gagal' }),
      },
    )
  }

  return (
    <>
      <Modal
        opened={opened && !!savings}
        onClose={onClose}
        title={`Riwayat Mutasi — ${savings?.name ?? ''}`}
        centered
      >
        {isPending ? (
          <Stack gap="sm">
            <Skeleton h={32} />
            <Skeleton h={32} />
            <Skeleton h={32} />
          </Stack>
        ) : isError ? (
          <Text c="dimmed" ta="center" py="lg">
            Gagal memuat riwayat mutasi.
          </Text>
        ) : history.length === 0 ? (
          <Text c="dimmed" ta="center" py="lg">
            Belum ada mutasi untuk tabungan ini.
          </Text>
        ) : (
          <Stack gap="sm">
            {history.map((t) => {
              const deposit = t.type === 'DEPOSIT'
              return (
                <Group key={t.id} justify="space-between" wrap="nowrap" gap="sm">
                  <div style={{ minWidth: 0, flex: 1 }}>
                    <Group gap={6} wrap="nowrap">
                      <Text size="sm" {...(t.deletedAt ? { c: 'dimmed', td: 'line-through' } : {})}>
                        {t.dateTime}
                      </Text>
                      <Badge size="xs" color={deposit ? 'green' : 'orange'} variant="light">
                        {deposit ? 'Setoran' : 'Penarikan'}
                      </Badge>
                      {t.deletedAt && (
                        <Badge size="xs" color="gray" variant="light">
                          Dihapus
                        </Badge>
                      )}
                    </Group>
                    {t.description && (
                      <Text size="xs" c="dimmed" truncate>
                        {t.description}
                      </Text>
                    )}
                  </div>
                  <Group gap="xs" wrap="nowrap">
                    <Text
                      ff="monospace"
                      fw={600}
                      c={t.deletedAt ? 'dimmed' : deposit ? 'green' : 'orange'}
                      td={t.deletedAt ? 'line-through' : undefined}
                      style={{ whiteSpace: 'nowrap' }}
                    >
                      {deposit ? '+' : '-'}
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
                          aria-label={`Hapus mutasi ${t.dateTime}`}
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
        title="Hapus mutasi tabungan"
        centered
      >
        <Stack gap="xs">
          <Text>
            Yakin ingin menghapus mutasi {pendingDelete ? formatCurrency(pendingDelete.amount) : ''}?
          </Text>
          <Text size="sm" c="red">
            Saldo tabungan akan disesuaikan kembali.
          </Text>
        </Stack>
        <Group justify="flex-end" mt="lg">
          <Button variant="default" onClick={() => setPendingDelete(null)}>
            Batal
          </Button>
          <Button color="red" loading={deleteTransaction.isPending} onClick={handleDelete}>
            Hapus
          </Button>
        </Group>
      </Modal>
    </>
  )
}

export default SavingsHistoryModal
