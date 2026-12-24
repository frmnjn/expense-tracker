import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  createSavings,
  createSavingsTransaction,
  deleteSavings,
  deleteSavingsTransaction,
  getSavings,
  getSavingsTransactions,
  updateSavings,
} from '../services/expense'
import type { SavingsRequest, SavingsTransactionRequest } from '../types/expense'

function invalidateSavings(queryClient: ReturnType<typeof useQueryClient>, id?: number) {
  queryClient.invalidateQueries({ queryKey: ['savings'] })
  if (id !== undefined) {
    queryClient.invalidateQueries({ queryKey: ['savings-transactions', id] })
  }
}

export function useSavings() {
  return useQuery({
    queryKey: ['savings'],
    queryFn: getSavings,
  })
}

export function useSavingsTransactions(id: number | null) {
  return useQuery({
    queryKey: ['savings-transactions', id],
    queryFn: () => getSavingsTransactions(id as number),
    enabled: id !== null,
  })
}

export function useCreateSavings() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: SavingsRequest) => createSavings(request),
    onSuccess: () => invalidateSavings(queryClient),
  })
}

export function useUpdateSavings() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, request }: { id: number; request: SavingsRequest }) =>
      updateSavings(id, request),
    onSuccess: (_data, variables) => invalidateSavings(queryClient, variables.id),
  })
}

export function useDeleteSavings() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteSavings(id),
    onSuccess: () => invalidateSavings(queryClient),
  })
}

export function useCreateSavingsTransaction() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, request }: { id: number; request: SavingsTransactionRequest }) =>
      createSavingsTransaction(id, request),
    onSuccess: (_data, variables) => invalidateSavings(queryClient, variables.id),
  })
}

export function useDeleteSavingsTransaction() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, transactionId }: { id: number; transactionId: string }) =>
      deleteSavingsTransaction(id, transactionId),
    onSuccess: (_data, variables) => invalidateSavings(queryClient, variables.id),
  })
}
