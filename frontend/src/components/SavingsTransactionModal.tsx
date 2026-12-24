import { useState } from 'react'
import { Button, Group, Modal, NumberInput, Stack, Text, TextInput } from '@mantine/core'
import { useCreateSavingsTransaction } from '../hooks/useSavings'
import { formatCurrency } from '../utils/currency'
import { getErrorMessage } from '../utils/error'
import type { Savings } from '../types/expense'
import { useToast } from './Toast'

function SavingsTransactionModal({
  opened,
  savings,
  type,
  onClose,
}: {
  opened: boolean
  savings: Savings
  type: 'DEPOSIT' | 'WITHDRAW'
  onClose: () => void
}) {
  const createTransaction = useCreateSavingsTransaction()
  const toast = useToast()
  const [amount, setAmount] = useState<string | number>('')
  const [description, setDescription] = useState('')
  const deposit = type === 'DEPOSIT'

  const problem = Number(amount) <= 0
    ? 'Nominal harus lebih dari 0.'
    : !deposit && Number(amount) > savings.balance
      ? `Nominal melebihi saldo tabungan (${formatCurrency(savings.balance)}).`
      : null
  const submitDisabled = !!problem || createTransaction.isPending

  const handleSubmit = () => {
    createTransaction.mutate(
      {
        id: savings.id,
        request: {
          type,
          amount: Number(amount),
          description: description.trim() === '' ? undefined : description.trim(),
        },
      },
      {
        onSuccess: () => {
          toast.success(deposit ? 'Setoran dicatat' : 'Penarikan dicatat', { title: 'Berhasil' })
          onClose()
        },
        onError: (error) => toast.error(getErrorMessage(error), { title: 'Gagal' }),
      },
    )
  }

  return (
    <Modal
      opened={opened}
      onClose={onClose}
      title={`${deposit ? 'Setor' : 'Tarik'} — ${savings.name}`}
      centered
    >
      <Stack>
        <Text size="sm" c="dimmed">
          Saldo saat ini: <Text span fw={600}>{formatCurrency(savings.balance)}</Text>
        </Text>
        <NumberInput
          label="Nominal"
          placeholder="0"
          value={amount}
          onChange={setAmount}
          min={1}
          allowNegative={false}
          prefix="Rp"
          thousandSeparator="."
          decimalSeparator=","
          required
          size="md"
        />
        <TextInput
          label="Deskripsi (opsional)"
          placeholder="Catatan tambahan"
          value={description}
          onChange={(e) => setDescription(e.currentTarget.value)}
          maxLength={255}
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
          <Button onClick={handleSubmit} loading={createTransaction.isPending} disabled={submitDisabled}>
            {deposit ? 'Setor' : 'Tarik'}
          </Button>
        </Group>
      </Stack>
    </Modal>
  )
}

export default SavingsTransactionModal
