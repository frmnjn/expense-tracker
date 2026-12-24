import { useState } from 'react'
import { Button, Group, Modal, NumberInput, Select, Stack, Text, TextInput } from '@mantine/core'
import { useCreateTransfer } from '../hooks/useTransfers'
import { useOptions } from '../hooks/useOptions'
import { formatCurrency } from '../utils/currency'
import { getErrorMessage } from '../utils/error'
import { useToast } from './Toast'

function TransferModal({
  opened,
  fromBudget,
  onClose,
}: {
  opened: boolean
  fromBudget: string
  onClose: () => void
}) {
  const { data: options } = useOptions()
  const createTransfer = useCreateTransfer()
  const toast = useToast()
  const [toBudget, setToBudget] = useState<string | null>(null)
  const [amount, setAmount] = useState<string | number>('')
  const [description, setDescription] = useState('')

  const budgets = options?.budgets ?? []
  const fromBalance = budgets.find((b) => b.name === fromBudget)?.balance
  const destinationOptions = budgets
    .filter((b) => b.name !== fromBudget)
    .map((b) => ({ value: b.name, label: b.name }))

  const problem = !toBudget
    ? 'Pilih budget tujuan.'
    : Number(amount) <= 0
      ? 'Nominal harus lebih dari 0.'
      : null
  const submitDisabled = !!problem || createTransfer.isPending

  const handleClose = () => {
    setToBudget(null)
    setAmount('')
    setDescription('')
    onClose()
  }

  const handleSubmit = () => {
    if (!toBudget) return
    createTransfer.mutate(
      {
        fromBudget,
        toBudget,
        amount: Number(amount),
        description: description.trim() === '' ? undefined : description.trim(),
      },
      {
        onSuccess: () => {
          toast.success('Saldo berhasil dipindahkan', { title: 'Berhasil' })
          handleClose()
        },
        onError: (error) => toast.error(getErrorMessage(error), { title: 'Gagal' }),
      },
    )
  }

  return (
    <Modal opened={opened} onClose={handleClose} title={`Transfer Saldo — ${fromBudget}`} centered>
      <Stack>
        {fromBalance !== undefined && (
          <Text size="sm" c="dimmed">
            Saldo sumber:{' '}
            <Text span fw={600} c={fromBalance < 0 ? 'red' : undefined}>
              {formatCurrency(fromBalance)}
            </Text>
          </Text>
        )}
        <Select
          label="Budget tujuan"
          placeholder="Pilih budget tujuan"
          data={destinationOptions}
          value={toBudget}
          onChange={setToBudget}
          required
          size="md"
          searchable
          comboboxProps={{ withinPortal: false }}
        />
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
          <Button variant="default" onClick={handleClose}>
            Batal
          </Button>
          <Button onClick={handleSubmit} loading={createTransfer.isPending} disabled={submitDisabled}>
            Transfer
          </Button>
        </Group>
      </Stack>
    </Modal>
  )
}

export default TransferModal
