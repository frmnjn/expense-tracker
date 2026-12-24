import apiClient from './api'
import { newIdempotencyKey } from '../utils/idempotency'
import { getAccessCode } from '../utils/access'
import { demoAssetUrl, isDemoMode } from '../utils/demo'
import type {
  ApiResponse,
  BatchExpenseRequest,
  BudgetCreateRequest,
  BudgetTransferRequest,
  BudgetTransfersResponse,
  BudgetUpdateRequest,
  CategoriesResponse,
  CategoryCreateRequest,
  CategoryUpdateRequest,
  Expense,
  ExpenseRequest,
  ExpensesResponse,
  InvoiceDetail,
  InvoicesResponse,
  OptionsResponse,
  PeriodsResponse,
  SavingsListResponse,
  SavingsRequest,
  SavingsTransactionsResponse,
  SavingsTransactionRequest,
  SummaryResponse,
  TopUpRequest,
  TopUpsResponse,
  TrendResponse,
} from '../types/expense'

export async function createBudget(request: BudgetCreateRequest): Promise<ApiResponse<void>> {
  const response = await apiClient.post<ApiResponse<void>>('/budgets', request, {
    headers: { 'Idempotency-Key': newIdempotencyKey() },
  })
  return response.data
}

export async function updateBudget(name: string, request: BudgetUpdateRequest): Promise<ApiResponse<void>> {
  const response = await apiClient.put<ApiResponse<void>>(`/budgets/${encodeURIComponent(name)}`, request)
  return response.data
}

export async function deleteBudget(name: string): Promise<ApiResponse<void>> {
  const response = await apiClient.delete<ApiResponse<void>>(`/budgets/${encodeURIComponent(name)}`)
  return response.data
}

export async function getCategories(budget: string): Promise<CategoriesResponse> {
  const response = await apiClient.get<ApiResponse<CategoriesResponse>>('/categories', {
    params: { budget },
  })
  return response.data.data ?? { categories: [] }
}

export async function createCategory(request: CategoryCreateRequest): Promise<ApiResponse<void>> {
  const response = await apiClient.post<ApiResponse<void>>('/categories', request, {
    headers: { 'Idempotency-Key': newIdempotencyKey() },
  })
  return response.data
}

export async function updateCategory(id: number, request: CategoryUpdateRequest): Promise<ApiResponse<void>> {
  const response = await apiClient.put<ApiResponse<void>>(`/categories/${id}`, request)
  return response.data
}

export async function deleteCategory(id: number): Promise<ApiResponse<void>> {
  const response = await apiClient.delete<ApiResponse<void>>(`/categories/${id}`)
  return response.data
}

export async function createExpense(request: ExpenseRequest): Promise<{ id: string }> {
  const response = await apiClient.post<ApiResponse<{ id: string }>>('/expenses', request, {
    headers: { 'Idempotency-Key': newIdempotencyKey() },
  })
  return response.data.data ?? { id: '' }
}

function accessSuffix(): string {
  const code = getAccessCode()
  return code ? `?access_code=${encodeURIComponent(code)}` : ''
}

const DEMO_EXPENSE_PHOTOS: Record<string, string> = {
  'exp-demo-submitted-groceries': 'demo-receipt-submitted.png',
  'exp-demo-submitted-household': 'demo-receipt-submitted.png',
}

const DEMO_INVOICE_PHOTOS: Record<string, string> = {
  'inv-demo-review': 'demo-receipt-review.png',
  'inv-demo-submitted': 'demo-receipt-submitted.png',
  'inv-demo-not-invoice': 'demo-not-invoice.png',
}

export function getPhotoUrl(id: string): string {
  if (isDemoMode) {
    const fileName = DEMO_EXPENSE_PHOTOS[id]
    return fileName ? demoAssetUrl(fileName) : ''
  }
  return `${apiClient.defaults.baseURL}/expenses/${encodeURIComponent(id)}/photo${accessSuffix()}`
}

export function getInvoicePhotoUrl(id: string): string {
  if (isDemoMode) {
    const fileName = DEMO_INVOICE_PHOTOS[id]
    return fileName ? demoAssetUrl(fileName) : ''
  }
  return `${apiClient.defaults.baseURL}/invoices/${encodeURIComponent(id)}/photo${accessSuffix()}`
}

export async function getInvoices(dateTime: string, scanOnly = false, period?: string): Promise<InvoicesResponse> {
  const response = await apiClient.get<ApiResponse<InvoicesResponse>>('/invoices', {
    params: {
      ...(dateTime ? { date: dateTime } : {}),
      ...(scanOnly ? { scan: 'true' } : {}),
      ...(period ? { period } : {}),
    },
  })
  return response.data.data ?? { invoices: [] }
}

export async function uploadInvoice(
  file: File,
  dateTime: string,
  onProgress?: (percent: number) => void,
): Promise<{ invoiceId: string }> {
  const formData = new FormData()
  formData.append('file', file)
  formData.append('date', dateTime)
  const response = await apiClient.post<ApiResponse<{ invoiceId: string }>>('/invoices', formData, {
    headers: { 'Idempotency-Key': newIdempotencyKey() },
    onUploadProgress: (event) => {
      if (!onProgress || !event.total) return
      onProgress(Math.round((event.loaded / event.total) * 100))
    },
  })
  return response.data.data ?? { invoiceId: '' }
}

export async function getInvoiceDetail(id: string): Promise<InvoiceDetail> {
  const response = await apiClient.get<ApiResponse<InvoiceDetail>>(`/invoices/${encodeURIComponent(id)}`)
  return response.data.data ?? { id, type: 'image', status: 'ERROR' }
}

export async function retryInvoiceAnalysis(id: string): Promise<ApiResponse<void>> {
  const response = await apiClient.post<ApiResponse<void>>(`/invoices/${encodeURIComponent(id)}/retry`)
  return response.data
}

export async function createExpensesBatch(request: BatchExpenseRequest): Promise<{ count: number }> {
  const response = await apiClient.post<ApiResponse<{ count: number }>>('/expenses/batch', request, {
    headers: { 'Idempotency-Key': newIdempotencyKey() },
  })
  return response.data.data ?? { count: 0 }
}

export async function uploadPhoto(
  id: string,
  file: File,
  onProgress?: (percent: number) => void,
): Promise<ApiResponse<void>> {
  const formData = new FormData()
  formData.append('file', file)
  const response = await apiClient.post<ApiResponse<void>>(`/expenses/${id}/photo`, formData, {
    headers: { 'Idempotency-Key': newIdempotencyKey() },
    onUploadProgress: (event) => {
      if (!onProgress || !event.total) return
      onProgress(Math.round((event.loaded / event.total) * 100))
    },
  })
  return response.data
}

export async function deletePhoto(id: string): Promise<ApiResponse<void>> {
  const response = await apiClient.delete<ApiResponse<void>>(`/expenses/${id}/photo`)
  return response.data
}

export async function getOptions(): Promise<OptionsResponse> {
  const response = await apiClient.get<ApiResponse<OptionsResponse>>('/options')
  return response.data.data ?? { budgets: [] }
}

export async function getPeriods(): Promise<PeriodsResponse> {
  const response = await apiClient.get<ApiResponse<PeriodsResponse>>('/periods')
  return response.data.data ?? { periods: [], currentPeriod: '', calendar: [] }
}

export async function savePaydayOverride(period: string, date: string): Promise<ApiResponse<void>> {
  const response = await apiClient.put<ApiResponse<void>>(`/payday-overrides/${encodeURIComponent(period)}`, {
    date,
  })
  return response.data
}

export async function deletePaydayOverride(period: string): Promise<ApiResponse<void>> {
  const response = await apiClient.delete<ApiResponse<void>>(`/payday-overrides/${encodeURIComponent(period)}`)
  return response.data
}

export async function getExpenses(period: string): Promise<ExpensesResponse> {
  const response = await apiClient.get<ApiResponse<ExpensesResponse>>('/expenses', {
    params: { period },
  })
  return response.data.data ?? { expenses: [] }
}

export async function getExpense(id: string): Promise<Expense | null> {
  const response = await apiClient.get<ApiResponse<Expense>>(`/expenses/${id}`)
  return response.data.data ?? null
}

export async function getSummary(period: string): Promise<SummaryResponse> {
  const response = await apiClient.get<ApiResponse<SummaryResponse>>('/summary', {
    params: { period },
  })
  return response.data.data ?? { period, total: 0, count: 0, byBudget: [] }
}

export async function getTopUps(): Promise<TopUpsResponse> {
  const response = await apiClient.get<ApiResponse<TopUpsResponse>>('/topups')
  return response.data.data ?? { topUps: [] }
}

export async function createTopUp(request: TopUpRequest): Promise<ApiResponse<void>> {
  const response = await apiClient.post<ApiResponse<void>>('/topups', request, {
    headers: { 'Idempotency-Key': newIdempotencyKey() },
  })
  return response.data
}

export async function deleteTopUp(id: string): Promise<ApiResponse<void>> {
  const response = await apiClient.delete<ApiResponse<void>>(`/topups/${encodeURIComponent(id)}`)
  return response.data
}

export async function getTransfers(): Promise<BudgetTransfersResponse> {
  const response = await apiClient.get<ApiResponse<BudgetTransfersResponse>>('/transfers')
  return response.data.data ?? { transfers: [] }
}

export async function createTransfer(request: BudgetTransferRequest): Promise<ApiResponse<void>> {
  const response = await apiClient.post<ApiResponse<void>>('/transfers', request, {
    headers: { 'Idempotency-Key': newIdempotencyKey() },
  })
  return response.data
}

export async function deleteTransfer(id: string): Promise<ApiResponse<void>> {
  const response = await apiClient.delete<ApiResponse<void>>(`/transfers/${encodeURIComponent(id)}`)
  return response.data
}

export async function getTrend(months = 3): Promise<TrendResponse> {
  const response = await apiClient.get<ApiResponse<TrendResponse>>('/trend', {
    params: { months },
  })
  return response.data.data ?? { periods: [] }
}

export async function updateExpense(id: string, request: ExpenseRequest): Promise<ApiResponse<void>> {
  const response = await apiClient.put<ApiResponse<void>>(`/expenses/${id}`, request)
  return response.data
}

export async function deleteExpense(id: string): Promise<ApiResponse<void>> {
  const response = await apiClient.delete<ApiResponse<void>>(`/expenses/${id}`)
  return response.data
}

export async function deleteInvoice(id: string): Promise<ApiResponse<void>> {
  const response = await apiClient.delete<ApiResponse<void>>(`/invoices/${id}`)
  return response.data
}

export async function getSavings(): Promise<SavingsListResponse> {
  const response = await apiClient.get<ApiResponse<SavingsListResponse>>('/savings')
  return response.data.data ?? { savings: [] }
}

export async function createSavings(request: SavingsRequest): Promise<ApiResponse<void>> {
  const response = await apiClient.post<ApiResponse<void>>('/savings', request, {
    headers: { 'Idempotency-Key': newIdempotencyKey() },
  })
  return response.data
}

export async function updateSavings(id: number, request: SavingsRequest): Promise<ApiResponse<void>> {
  const response = await apiClient.put<ApiResponse<void>>(`/savings/${id}`, request)
  return response.data
}

export async function deleteSavings(id: number): Promise<ApiResponse<void>> {
  const response = await apiClient.delete<ApiResponse<void>>(`/savings/${id}`)
  return response.data
}

export async function getSavingsTransactions(id: number, period?: string): Promise<SavingsTransactionsResponse> {
  const response = await apiClient.get<ApiResponse<SavingsTransactionsResponse>>(
    `/savings/${id}/transactions`,
    { params: period ? { period } : undefined },
  )
  return response.data.data ?? { transactions: [] }
}

export async function createSavingsTransaction(
  id: number,
  request: SavingsTransactionRequest,
): Promise<ApiResponse<void>> {
  const response = await apiClient.post<ApiResponse<void>>(`/savings/${id}/transactions`, request, {
    headers: { 'Idempotency-Key': newIdempotencyKey() },
  })
  return response.data
}

export async function deleteSavingsTransaction(id: number, transactionId: string): Promise<ApiResponse<void>> {
  const response = await apiClient.delete<ApiResponse<void>>(
    `/savings/${id}/transactions/${encodeURIComponent(transactionId)}`,
  )
  return response.data
}
