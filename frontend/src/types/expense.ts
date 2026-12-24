export interface ExpenseRequest {
  dateTime: string
  name: string
  budget: string
  category?: string
  amount: number
  description?: string
  invoiceId?: string
  voiceNoteId?: string
}

export interface CategoryOption {
  id: number
  name: string
  description?: string
}

export interface CategoryCreateRequest {
  budgetName: string
  name: string
  description?: string
}

export interface CategoryUpdateRequest {
  name: string
  description?: string
}

export interface CategoriesResponse {
  categories: CategoryOption[]
}

export interface BudgetOption {
  name: string
  balance: number
  alertThreshold: number
  description?: string
  categories: CategoryOption[]
}

export interface BudgetCreateRequest {
  name: string
  balance?: number
  alertThreshold?: number
  description?: string
}

export interface BudgetUpdateRequest {
  name: string
  balance?: number
  alertThreshold?: number
  description?: string
}

export interface OptionsResponse {
  budgets: BudgetOption[]
}

export interface Expense {
  id: string
  dateTime: string
  name: string
  budget: string
  category?: string
  amount: number
  description?: string
  hasPhoto: boolean
  photoType?: 'image' | 'pdf' | string
  photoName?: string
  voiceNoteId?: string
}

export interface PeriodRange {
  period: string
  start: string
  end: string
  overridden: boolean
}

export interface PeriodsResponse {
  periods: string[]
  currentPeriod: string
  calendar: PeriodRange[]
}

export interface ExpensesResponse {
  expenses: Expense[]
}

export interface CategorySummary {
  category: string
  amount: number
  count: number
}

export interface BudgetSummary {
  budget: string
  amount: number
  count: number
  categories?: CategorySummary[]
}

export interface SummaryResponse {
  period: string
  total: number
  count: number
  byBudget: BudgetSummary[]
}

export interface TopUp {
  id: string
  dateTime: string
  budget: string
  amount: number
  description?: string
  deletedAt?: string | null
}

export interface TopUpsResponse {
  topUps: TopUp[]
}

export interface TopUpRequest {
  dateTime?: string
  budget: string
  amount: number
  description?: string
}

export interface BudgetTransfer {
  id: string
  dateTime: string
  fromBudget: string
  toBudget: string
  amount: number
  description?: string
  deletedAt?: string | null
}

export interface BudgetTransfersResponse {
  transfers: BudgetTransfer[]
}

export interface BudgetTransferRequest {
  dateTime?: string
  fromBudget: string
  toBudget: string
  amount: number
  description?: string
}

export interface TrendPoint {
  period: string
  total: number
  count: number
}

export interface TrendResponse {
  periods: TrendPoint[]
}

export interface Invoice {
  id: string
  createdAt: string
  status: 'ANALYZING' | 'TO_REVIEW' | 'SUBMITTED' | 'ERROR' | 'NOT_INVOICE' | string
  type: 'image' | 'pdf'
  name?: string
  retryCount?: number
  retryMax?: number
  provider?: string
}

export interface InvoicesResponse {
  invoices: Invoice[]
}

export interface AiInvoiceItem {
  name: string
  amount: number
  suggestedBudget?: string
  suggestedCategory?: string
}

export interface AiAnalysis {
  storeName?: string
  total?: number
  dateTime?: string
  currency?: string
  exchangeRate?: number
  exchangeDate?: string
  originalTotal?: number
  items: AiInvoiceItem[]
}

export interface InvoiceDetail {
  id: string
  type: 'image' | 'pdf'
  status: string
  errorMessage?: string
  name?: string
  analysis?: AiAnalysis
  retryCount?: number
  retryMax?: number
  provider?: string
  expenses?: Expense[]
}

export interface BatchExpenseItem {
  name: string
  budget: string
  category?: string
  amount: number
  description?: string
}

export interface BatchExpenseRequest {
  dateTime: string
  invoiceId?: string
  voiceNoteId?: string
  groups: BatchExpenseItem[]
}

export interface ApiResponse<T> {
  success: boolean
  message?: string
  data?: T
}


export interface VoiceNote {
  id: string
  createdAt: string
  status: 'ANALYZING' | 'TO_REVIEW' | 'SUBMITTED' | 'ERROR' | string
  durationMs?: number
  retryCount?: number
  retryMax?: number
  provider?: string
}

export interface VoiceNotesResponse {
  voiceNotes: VoiceNote[]
}

export interface VoiceAnalysis {
  transcript?: string
  isExpense?: boolean
  storeName?: string
  dateTime?: string
  items?: AiInvoiceItem[]
  name?: string
  amount?: number
  budget?: string
  category?: string
  description?: string
}

export interface VoiceNoteDetail {
  id: string
  status: string
  errorMessage?: string
  analysis?: VoiceAnalysis
  retryCount?: number
  retryMax?: number
  provider?: string
  durationMs?: number
  expenses?: Expense[]
}

export interface Savings {
  id: number
  name: string
  balance: number
  target?: number | null
}

export interface SavingsListResponse {
  savings: Savings[]
}

export interface SavingsRequest {
  name: string
  balance?: number
  target?: number | null
}

export interface SavingsTransaction {
  id: string
  dateTime: string
  savings: string
  type: 'DEPOSIT' | 'WITHDRAW'
  amount: number
  description?: string
  deletedAt?: string | null
}

export interface SavingsTransactionsResponse {
  transactions: SavingsTransaction[]
}

export interface SavingsTransactionRequest {
  type: 'DEPOSIT' | 'WITHDRAW'
  amount: number
  dateTime?: string
  description?: string
}
