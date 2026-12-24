import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { createTransfer, deleteTransfer, getTransfers } from '../services/expense'
import type { BudgetTransferRequest } from '../types/expense'

function invalidateBudgetQueries(queryClient: ReturnType<typeof useQueryClient>) {
  queryClient.invalidateQueries({ queryKey: ['transfers'] })
  queryClient.invalidateQueries({ queryKey: ['options'] })
  queryClient.invalidateQueries({ queryKey: ['summary'] })
}

export function useTransfers() {
  return useQuery({
    queryKey: ['transfers'],
    queryFn: getTransfers,
  })
}

export function useCreateTransfer() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: BudgetTransferRequest) => createTransfer(request),
    onSuccess: () => invalidateBudgetQueries(queryClient),
  })
}

export function useDeleteTransfer() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => deleteTransfer(id),
    onSuccess: () => invalidateBudgetQueries(queryClient),
  })
}
