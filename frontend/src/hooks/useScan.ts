import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import {
  createExpensesBatch,
  deleteInvoice,
  getInvoiceDetail,
  getInvoices,
  retryInvoiceAnalysis,
  uploadInvoice,
} from '../services/expense'

export function useScanInvoices(period: string | null) {
  return useQuery({
    queryKey: ['scan-invoices', period],
    queryFn: () => getInvoices('', true, period ?? undefined),
    enabled: !!period,
    refetchInterval: (query) => {
      const hasAnalyzing = query.state.data?.invoices.some((i) => i.status === 'ANALYZING')
      return hasAnalyzing ? 3000 : false
    },
  })
}

export function useInvoiceDetail(id: string | null) {
  return useQuery({
    queryKey: ['invoice-detail', id],
    queryFn: () => getInvoiceDetail(id ?? ''),
    enabled: !!id,
    refetchInterval: (query) => (query.state.data?.status === 'ANALYZING' ? 3000 : false),
  })
}

export interface UploadProgress {
  current: number
  total: number
  percent: number
}

export interface UploadJob {
  file: File
  dateTime: string
}

export function useUploadInvoices() {
  const queryClient = useQueryClient()
  const [progress, setProgress] = useState<UploadProgress>({ current: 0, total: 0, percent: 0 })
  const mutation = useMutation({
    mutationFn: async (jobs: UploadJob[]) => {
      let succeeded = 0
      let failed = 0
      for (let i = 0; i < jobs.length; i++) {
        setProgress({ current: i + 1, total: jobs.length, percent: 0 })
        try {
          await uploadInvoice(jobs[i].file, jobs[i].dateTime, (percent) =>
            setProgress({ current: i + 1, total: jobs.length, percent }),
          )
          succeeded++
        } catch {
          failed++
        }
      }
      return { succeeded, failed }
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['scan-invoices'] })
    },
  })
  return { ...mutation, progress }
}

export function useRetryAnalysis() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => retryInvoiceAnalysis(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['scan-invoices'] })
      queryClient.invalidateQueries({ queryKey: ['invoice-detail'] })
    },
  })
}

export function useDeleteInvoice() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => deleteInvoice(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['scan-invoices'] })
      queryClient.invalidateQueries({ queryKey: ['invoice-detail'] })
    },
  })
}

export function useCreateExpenseBatch() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: Parameters<typeof createExpensesBatch>[0]) => createExpensesBatch(request),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['scan-invoices'] })
      queryClient.invalidateQueries({ queryKey: ['invoice-detail'] })
      queryClient.invalidateQueries({ queryKey: ['voice-notes'] })
      queryClient.invalidateQueries({ queryKey: ['voice-note-detail'] })
      queryClient.invalidateQueries({ queryKey: ['options'] })
      queryClient.invalidateQueries({ queryKey: ['expenses'] })
      queryClient.invalidateQueries({ queryKey: ['summary'] })
      queryClient.invalidateQueries({ queryKey: ['periods'] })
    },
  })
}
