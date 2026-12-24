import { useState } from 'react'
import { Button, Group, Modal, NumberInput, Stack, Text, TextInput } from '@mantine/core'
import { useCreateSavings, useUpdateSavings } from '../hooks/useSavings'
import { getErrorMessage } from '../utils/error'
import type { Savings } from '../types/expense'
import { useToast } from './Toast'

function SavingsFormModal({
  opened,
  savings,
  onClose,
}: {
  opened: boolean
  savings: Savings | null
  onClose: () => void
}) {
  const createSavings = useCreateSavings()
  const updateSavings = useUpdateSavings()
  const toast = useToast()
  const editing = savings !== null
  const [name, setName] = useState(savings?.name ?? '')
  const [balance, setBalance] = useState<string | number>(savings?.balance ?? '')
  const [target, setTarget] = useState<string | number>(savings?.target ?? '')

  const pending = createSavings.isPending || updateSavings.isPending
  const problem = name.trim() === ''
    ? 'Nama tabungan wajib diisi.'
    : balance !== '' && Number(balance) < 0
      ? 'Saldo tidak boleh negatif.'
      : target !== '' && Number(target) < 0
        ? 'Target tidak boleh negatif.'
        : null
  const submitDisabled = !!problem || pending

  const handleSubmit = () => {
    const payload = {
      name: name.trim(),
      balance: balance === '' ? 0 : Number(balance),
      target: target === '' || Number(target) === 0 ? null : Number(target),
    }
    const options = {
      onSuccess: () => {
        toast.success(editing ? 'Tabungan diperbarui' : 'Tabungan ditambahkan', { title: 'Berhasil' })
        onClose()
      },
      onError: (error: unknown) => toast.error(getErrorMessage(error), { title: 'Gagal' }),
    }
    if (editing) {
      updateSavings.mutate({ id: savings.id, request: payload }, options)
    } else {
      createSavings.mutate(payload, options)
    }
  }

  return (
    <Modal opened={opened} onClose={onClose} title={editing ? 'Edit Tabungan' : 'Tambah Tabungan'} centered>
      <Stack>
        <TextInput
          label="Nama"
          placeholder="Mis. Dana Darurat"
          value={name}
          onChange={(e) => setName(e.currentTarget.value)}
          maxLength={255}
          required
          size="md"
        />
        <NumberInput
          label={editing ? 'Saldo' : 'Saldo awal (opsional)'}
          placeholder="0"
          value={balance}
          onChange={setBalance}
          min={0}
          allowNegative={false}
          prefix="Rp"
          thousandSeparator="."
          decimalSeparator=","
          description={editing ? 'Perubahan saldo dicatat sebagai mutasi penyesuaian.' : undefined}
          size="md"
        />
        <NumberInput
          label="Target (opsional)"
          placeholder="Mis. 5000000"
          value={target}
          onChange={setTarget}
          min={0}
          allowNegative={false}
          prefix="Rp"
          thousandSeparator="."
          decimalSeparator=","
          description="Kosongkan bila tidak ada target. Progress tampil di kartu tabungan."
          size="md"
        />
        {problem && (
          <Text size="xs" c="dimmed">
            {problem}
          </Text>
        )}
        <Group justify="flex-end" mt="md">
          <Button variant="default" onClick={onClose}>
            Batal
          </Button>
          <Button onClick={handleSubmit} loading={pending} disabled={submitDisabled}>
            {editing ? 'Simpan' : 'Tambah'}
          </Button>
        </Group>
      </Stack>
    </Modal>
  )
}

export default SavingsFormModal
