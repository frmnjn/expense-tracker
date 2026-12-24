import { useMemo, useState } from 'react'
import { Button, Container, Grid, Group, Select, SimpleGrid, Stack } from '@mantine/core'
import { useMediaQuery } from '@mantine/hooks'
import { Link } from 'react-router-dom'
import { IconCalendarEvent, IconFileText } from '@tabler/icons-react'
import { PageHeader } from '../components/PageHeader'
import { useExpenses, usePeriods, useSummary, useTrend } from '../hooks/useExpenses'
import { useOptions } from '../hooks/useOptions'
import { useSavings } from '../hooks/useSavings'
import { useSelectedPeriod } from '../context/SelectedPeriodContext'
import TopUpModal from '../components/TopUpModal'
import TopUpHistoryModal from '../components/TopUpHistoryModal'
import TransferModal from '../components/TransferModal'
import TransferHistoryModal from '../components/TransferHistoryModal'
import AddBudgetModal from '../components/AddBudgetModal'
import EditBudgetModal from '../components/EditBudgetModal'
import DeleteBudgetModal from '../components/DeleteBudgetModal'
import ManageCategoriesModal from '../components/ManageCategoriesModal'
import PaydaySettingsModal from '../components/PaydaySettingsModal'
import SavingsFormModal from '../components/SavingsFormModal'
import SavingsTransactionModal from '../components/SavingsTransactionModal'
import SavingsHistoryModal from '../components/SavingsHistoryModal'
import DeleteSavingsModal from '../components/DeleteSavingsModal'
import { SpendingSummary } from '../components/dashboard/SpendingSummary'
import { BudgetHealth } from '../components/dashboard/BudgetHealth'
import { SpendingTrend } from '../components/dashboard/SpendingTrend'
import { SpendingByBudget } from '../components/dashboard/SpendingByBudget'
import { FinancialInsights } from '../components/dashboard/FinancialInsights'
import { TransferHistory } from '../components/dashboard/TransferHistory'
import { SavingsSection } from '../components/dashboard/SavingsSection'
import { useTopUps } from '../hooks/useTopUps'
import { isDateInPeriod, previousPeriod, parsePeriodStart, elapsedDayCount } from '../utils/period'
import { buildInsights } from '../utils/insights'
import type { Savings } from '../types/expense'

function DashboardPage() {
  const { data: periodsData, isPending: periodsLoading, isError: periodsError } = usePeriods()
  const { data: options, isPending: optionsLoading, isError: optionsError } = useOptions()
  const { data: savingsData, isPending: savingsLoading, isError: savingsError } = useSavings()
  const { data: topUpsData } = useTopUps()
  const [selectedTopUpBudget, setSelectedTopUpBudget] = useState<string | null>(null)
  const [selectedTopUpHistoryBudget, setSelectedTopUpHistoryBudget] = useState<string | null>(null)
  const [selectedTransferBudget, setSelectedTransferBudget] = useState<string | null>(null)
  const [selectedTransferHistoryBudget, setSelectedTransferHistoryBudget] = useState<string | null>(null)
  const [addBudgetOpened, setAddBudgetOpened] = useState(false)
  const [deleteBudgetName, setDeleteBudgetName] = useState<string | null>(null)
  const [manageCategoriesBudget, setManageCategoriesBudget] = useState<string | null>(null)
  const [editBudget, setEditBudget] = useState<{ name: string; balance: number | undefined; alertThreshold: number | undefined; description: string | undefined } | null>(null)
  const [paydaySettingsOpened, setPaydaySettingsOpened] = useState(false)
  const [savingsForm, setSavingsForm] = useState<{ savings: Savings | null } | null>(null)
  const [savingsTx, setSavingsTx] = useState<{ savings: Savings; type: 'DEPOSIT' | 'WITHDRAW' } | null>(null)
  const [savingsHistory, setSavingsHistory] = useState<Savings | null>(null)
  const [deleteSavingsTarget, setDeleteSavingsTarget] = useState<Savings | null>(null)
  const isMobile = useMediaQuery('(max-width: 48em)')

  const { period, setPeriod, periodOptions } = useSelectedPeriod()

  const calendar = useMemo(() => periodsData?.calendar ?? [], [periodsData])
  const prevPeriod = period ? previousPeriod(period) : null
  const { data: summary, isPending: summaryLoading, isError: summaryError } = useSummary(period)
  const {
    data: prevExpensesData,
    isPending: prevExpensesLoading,
    isError: prevExpensesError,
  } = useExpenses(prevPeriod)
  const trendMonths = Math.min(Math.max(periodsData?.periods.length ?? 3, 1), 24)
  const { data: trend, isPending: trendLoading, isError: trendError } = useTrend(trendMonths)
  const { data: expensesData, isPending: expensesLoading } = useExpenses(period)

  const periods = useMemo(() => periodOptions.map((p) => ({ value: p, label: p })), [periodOptions])
  const budgets = useMemo(() => options?.budgets ?? [], [options])
  const savings = useMemo(() => savingsData?.savings ?? [], [savingsData])
  const savingsTotal = useMemo(() => savings.reduce((sum, item) => sum + item.balance, 0), [savings])
  const byBudget = useMemo(() => summary?.byBudget ?? [], [summary])
  const topUpTotals = useMemo(() => {
    const totals: Record<string, number> = {}
    if (!period) return totals
    for (const topUp of topUpsData?.topUps ?? []) {
      if (topUp.deletedAt) continue
      if (!isDateInPeriod(topUp.dateTime, period, calendar)) continue
      totals[topUp.budget] = (totals[topUp.budget] ?? 0) + topUp.amount
    }
    return totals
  }, [topUpsData, period, calendar])
  const selectedTopUpBalance = selectedTopUpBudget
    ? budgets.find((b) => b.name === selectedTopUpBudget)?.balance
    : undefined

  // Perbandingan jumlah hari: N hari pertama periode ini dibandingkan dengan
  // N hari pertama periode sebelumnya. Untuk periode lama, bandingkan periode penuh.
  const comparison = useMemo(() => {
    if (!period || !prevPeriod) return { prevTotal: null as number | null, partial: false, days: null as number | null }
    const prevExpenses = prevExpensesData?.expenses ?? []
    const isRunning = period === periodsData?.currentPeriod

    if (!isRunning) {
      const total = prevExpenses.reduce((s, e) => s + e.amount, 0)
      return { prevTotal: total > 0 ? total : null, partial: false, days: null }
    }

    // oxlint-disable-next-line react/purity -- butuh tanggal berjalan saat render untuk hitung elapsed days
    const days = elapsedDayCount(period, new Date(), calendar)
    const prevStart = parsePeriodStart(prevPeriod, calendar)
    if (days === null || !prevStart) return { prevTotal: null, partial: false, days: null }
    const cutoff = new Date(prevStart.getFullYear(), prevStart.getMonth(), prevStart.getDate() + days)
    const total = prevExpenses
      .filter((e) => new Date(e.dateTime.replace(' ', 'T')) < cutoff)
      .reduce((s, e) => s + e.amount, 0)
    return { prevTotal: total > 0 ? total : null, partial: true, days }
  }, [period, prevPeriod, prevExpensesData, calendar, periodsData?.currentPeriod])

  const comparisonNote = comparison.partial && comparison.days
    ? `dibanding ${comparison.days} hari pertama periode sebelumnya`
    : 'dibanding periode sebelumnya'

  const insights = useMemo(() => {
    if (!summary) return []
    return buildInsights({
      selectedTotal: summary.total,
      prevTotal: comparison.prevTotal,
      byBudget: summary.byBudget ?? [],
      budgets,
      expenses: expensesData?.expenses ?? [],
      comparisonNote,
    })
  }, [summary, comparison, budgets, comparisonNote, expensesData])

  return (
    <Container size="lg" px={{ base: 'md', sm: 'md' }} py={{ base: 'md', sm: 'md' }} pb={{ base: 'calc(96px + env(safe-area-inset-bottom))', sm: 'md' }}>
      <Stack gap="xl">
        <PageHeader
          eyebrow="Ringkasan"
          title="Dashboard"
          subtitle="Ringkasan keuangan dan budget kamu."
          right={
            isMobile ? (
              <Stack gap="xs">
                <Select
                  w="100%"
                  placeholder={periodsLoading ? 'Memuat...' : 'Pilih periode'}
                  data={periods}
                  value={period}
                  onChange={setPeriod}
                  searchable
                  size="sm"
                  aria-label="Periode"
                />
                <Group grow gap="xs">
                  <Button
                    variant="light"
                    size="sm"
                    leftSection={<IconCalendarEvent size={16} />}
                    onClick={() => setPaydaySettingsOpened(true)}
                  >
                    Atur Gajian
                  </Button>
                  <Button
                    component={Link}
                    to="/laporan"
                    variant="light"
                    size="sm"
                    leftSection={<IconFileText size={16} />}
                  >
                    Laporan
                  </Button>
                </Group>
              </Stack>
            ) : (
              <Group align="flex-end" gap="xs" wrap="nowrap">
                <Select
                  w={190}
                  placeholder={periodsLoading ? 'Memuat...' : 'Pilih periode'}
                  data={periods}
                  value={period}
                  onChange={setPeriod}
                  searchable
                  size="sm"
                  aria-label="Periode"
                />
                <Button
                  variant="light"
                  size="sm"
                  leftSection={<IconCalendarEvent size={16} />}
                  onClick={() => setPaydaySettingsOpened(true)}
                >
                  Atur Gajian
                </Button>
                <Button
                  component={Link}
                  to="/laporan"
                  variant="light"
                  size="sm"
                  leftSection={<IconFileText size={16} />}
                >
                  Laporan
                </Button>
              </Group>
            )
          }
        />

        <SpendingSummary
          total={summary?.total ?? 0}
          prevTotal={comparison.prevTotal}
          comparisonNote={comparisonNote}
          isLoading={summaryLoading || prevExpensesLoading}
          isError={summaryError || prevExpensesError || periodsError}
          hasPeriod={!!period}
          savingsTotal={savingsTotal}
          savingsCount={savings.length}
          savingsLoading={savingsLoading}
        />

        <SimpleGrid cols={{ base: 1, sm: 2 }} spacing="xl">
          <SpendingByBudget
            byBudget={byBudget}
            total={summary?.total ?? 0}
            isLoading={summaryLoading}
            isError={summaryError}
          />
          <FinancialInsights
            insights={insights}
            isLoading={summaryLoading || expensesLoading}
            isError={summaryError}
            hasPeriod={!!period}
          />
        </SimpleGrid>

        <Grid gap="xl">
          <Grid.Col span={{ base: 12, sm: 8 }}>
            <BudgetHealth
              budgets={budgets}
              byBudget={byBudget}
              topUpTotals={topUpTotals}
              isLoading={optionsLoading}
              isError={optionsError}
              onAddBudget={() => setAddBudgetOpened(true)}
              onTopUp={(name) => setSelectedTopUpBudget(name)}
              onHistory={(name) => setSelectedTopUpHistoryBudget(name)}
              onTransfer={(name) => setSelectedTransferBudget(name)}
              onTransferHistory={(name) => setSelectedTransferHistoryBudget(name)}
              onManageCategories={(name) => setManageCategoriesBudget(name)}
              onEdit={setEditBudget}
              onDelete={(name) => setDeleteBudgetName(name)}
            />
          </Grid.Col>
          <Grid.Col span={{ base: 12, sm: 4 }}>
            <SpendingTrend
              periods={trend?.periods ?? []}
              selectedPeriod={period}
              isLoading={trendLoading}
              isError={trendError}
            />
          </Grid.Col>
        </Grid>

        <SavingsSection
          savings={savings}
          period={period}
          calendar={calendar}
          isLoading={savingsLoading}
          isError={savingsError}
          onAdd={() => setSavingsForm({ savings: null })}
          onDeposit={(item) => setSavingsTx({ savings: item, type: 'DEPOSIT' })}
          onWithdraw={(item) => setSavingsTx({ savings: item, type: 'WITHDRAW' })}
          onHistory={setSavingsHistory}
          onEdit={(item) => setSavingsForm({ savings: item })}
          onDelete={setDeleteSavingsTarget}
        />

        <TransferHistory period={period} calendar={calendar} />

        <TopUpModal
          opened={!!selectedTopUpBudget}
          budget={selectedTopUpBudget ?? ''}
          balance={selectedTopUpBalance}
          onClose={() => setSelectedTopUpBudget(null)}
        />
        <TopUpHistoryModal
          opened={!!selectedTopUpHistoryBudget}
          budget={selectedTopUpHistoryBudget ?? ''}
          currentPeriod={periodsData?.currentPeriod ?? ''}
          calendar={calendar}
          onClose={() => setSelectedTopUpHistoryBudget(null)}
        />
        <TransferModal
          opened={!!selectedTransferBudget}
          fromBudget={selectedTransferBudget ?? ''}
          onClose={() => setSelectedTransferBudget(null)}
        />
        <TransferHistoryModal
          opened={!!selectedTransferHistoryBudget}
          budget={selectedTransferHistoryBudget ?? ''}
          currentPeriod={periodsData?.currentPeriod ?? ''}
          calendar={calendar}
          onClose={() => setSelectedTransferHistoryBudget(null)}
        />
        <AddBudgetModal opened={addBudgetOpened} onClose={() => setAddBudgetOpened(false)} />
        {savingsForm && (
          <SavingsFormModal
            key={`${savingsForm.savings?.id ?? 'new'}-${savingsForm.savings?.balance ?? 0}`}
            opened
            savings={savingsForm.savings}
            onClose={() => setSavingsForm(null)}
          />
        )}
        {savingsTx && (
          <SavingsTransactionModal
            key={`${savingsTx.savings.id}-${savingsTx.type}-${savingsTx.savings.balance}`}
            opened
            savings={savingsTx.savings}
            type={savingsTx.type}
            onClose={() => setSavingsTx(null)}
          />
        )}
        <SavingsHistoryModal
          opened={!!savingsHistory}
          savings={savingsHistory}
          currentPeriod={periodsData?.currentPeriod ?? ''}
          calendar={calendar}
          onClose={() => setSavingsHistory(null)}
        />
        <DeleteSavingsModal savings={deleteSavingsTarget} onClose={() => setDeleteSavingsTarget(null)} />
        <EditBudgetModal
          key={editBudget?.name ?? 'closed'}
          budget={editBudget?.name ?? null}
          balance={editBudget?.balance}
          alertThreshold={editBudget?.alertThreshold}
          description={editBudget?.description}
          onClose={() => setEditBudget(null)}
        />
        <DeleteBudgetModal name={deleteBudgetName} onClose={() => setDeleteBudgetName(null)} />
        {manageCategoriesBudget && (
          <ManageCategoriesModal
            budget={manageCategoriesBudget}
            onClose={() => setManageCategoriesBudget(null)}
          />
        )}
        <PaydaySettingsModal
          key={paydaySettingsOpened ? 'open' : 'closed'}
          opened={paydaySettingsOpened}
          calendar={calendar}
          currentPeriod={periodsData?.currentPeriod ?? period ?? ''}
          onClose={() => setPaydaySettingsOpened(false)}
        />
      </Stack>
    </Container>
  )
}

export default DashboardPage
