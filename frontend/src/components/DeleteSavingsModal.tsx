import { Button, Group, Modal, Stack, Text } from '@mantine/core'
import { useDeleteSavings } from '../hooks/useSavings'
import { getErrorMessage } from '../utils/error'
import { formatCurrency } from '../utils/currency'
import type { Savings } from '../types/expense'
import { useToast } from './Toast'

function DeleteSavingsModal({
  savings,
  onClose,
}: {
  savings: Savings | null
  onClose: () => void
}) {
  const deleteSavings = useDeleteSavings()
  const toast = useToast()

  const handleDelete = () => {
    if (!savings) return
    deleteSavings.mutate(savings.id, {
      onSuccess: () => {
        toast.success('Tabungan dihapus', { title: 'Berhasil' })
        onClose()
      },
      onError: (error) => toast.error(getErrorMessage(error), { title: 'Gagal' }),
    })
  }

  return (
    <Modal opened={!!savings} onClose={onClose} title="Hapus tabungan" centered>
      <Stack gap="xs">
        <Text>
          Yakin ingin menghapus tabungan <strong>{savings?.name}</strong>?
        </Text>
        <Text size="sm" c="dimmed">
          Saldo {savings ? formatCurrency(savings.balance) : ''} dan riwayat mutasinya tetap tersimpan
          untuk laporan periode lama.
        </Text>
      </Stack>
      <Group justify="flex-end" mt="lg">
        <Button variant="default" onClick={onClose}>
          Batal
        </Button>
        <Button color="red" loading={deleteSavings.isPending} onClick={handleDelete}>
          Hapus
        </Button>
      </Group>
    </Modal>
  )
}

export default DeleteSavingsModal
