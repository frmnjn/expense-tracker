import { useMemo, useRef, useState } from 'react'
import {
  Button,
  Container,
  Group,
  Loader,
  Modal,
  Paper,
  Progress,
  Select,
  SimpleGrid,
  Stack,
  Text,
} from '@mantine/core'
import { useMediaQuery } from '@mantine/hooks'
import { IconCamera, IconFileTypePdf, IconPhoto, IconReceipt } from '@tabler/icons-react'
import dayjs from 'dayjs'
import { useScanInvoices, useUploadInvoices, useRetryAnalysis } from '../hooks/useScan'
import { getInvoicePhotoUrl } from '../services/expense'
import { getErrorMessage } from '../utils/error'
import { toUploadableImage } from '../utils/image'
import { useSelectedPeriod } from '../context/SelectedPeriodContext'
import { PageHeader } from '../components/PageHeader'
import { InvoiceCard } from '../components/InvoiceCard'
import ReviewModal from '../components/ReviewModal'
import DeleteInvoiceModal from '../components/DeleteInvoiceModal'
import { ImageViewerModal } from '../components/ImageViewerModal'
import SubmittedExpensesModal from '../components/SubmittedExpensesModal'
import { AppPagination } from '../components/AppPagination'
import { ErrorState } from '../components/ErrorState'
import { usePdfViewer } from '../components/PdfViewerContext'
import { useToast } from '../components/Toast'
import type { Invoice } from '../types/expense'

const DATE_TIME_FORMAT = 'YYYY-MM-DD HH:mm'

function ScanPage() {
  const [reviewId, setReviewId] = useState<string | null>(null)
  const [viewingInvoice, setViewingInvoice] = useState<Invoice | null>(null)
  const [deleting, setDeleting] = useState<Invoice | null>(null)
  const [viewingSubmitted, setViewingSubmitted] = useState<Invoice | null>(null)
  const { openPdf } = usePdfViewer()
  const cameraRef = useRef<HTMLInputElement>(null)
  const galleryRef = useRef<HTMLInputElement>(null)
  const isMobile = useMediaQuery('(max-width: 48em)')

  // Tanggal belanja diambil otomatis dari struk oleh AI (fallback ke waktu sistem).
  const { period: activePeriod, setPeriod, periodOptions: periodValues } = useSelectedPeriod()
  const { data, isPending, isError, refetch } = useScanInvoices(activePeriod)
  const upload = useUploadInvoices()
  const retry = useRetryAnalysis()
  const toast = useToast()
  const invoices = data?.invoices ?? []

  const periodOptions = useMemo(
    () => periodValues.map((p) => ({ value: p, label: p })),
    [periodValues],
  )

  const [statusFilter, setStatusFilter] = useState<string>('all')
  const [sortBy, setSortBy] = useState<string>('newest')

  const visible = useMemo(() => {
    let list = data?.invoices ?? []
    if (statusFilter !== 'all') {
      list = list.filter((i) => i.status === statusFilter)
    }
    const sorted = [...list]
    sorted.sort((a, b) => {
      const cmp = new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime()
      return sortBy === 'oldest' ? cmp : -cmp
    })
    return sorted
  }, [data, statusFilter, sortBy])

  const pickFiles = async (files: File[]) => {
    if (files.length === 0) return
    const dateTime = dayjs().format(DATE_TIME_FORMAT)
    const jobs: { file: File; dateTime: string }[] = []
    for (const file of files) {
      if (file.size > 10 * 1024 * 1024) {
        toast.error(`${file.name}: ukuran file maksimal 10 MB`, { title: 'File terlalu besar' })
        continue
      }
      try {
        const prepared = await toUploadableImage(file)
        jobs.push({ file: prepared, dateTime })
      } catch (error) {
        toast.error(
          `${file.name}: ${error instanceof Error ? error.message : 'Gagal memproses gambar'}`,
          { title: 'Gagal' },
        )
      }
    }
    if (jobs.length === 0) return
    upload.mutate(jobs, {
      onSuccess: ({ succeeded, failed }) => {
        if (failed === 0) {
          toast.success(`${succeeded} struk berhasil diunggah`)
        } else if (succeeded === 0) {
          toast.error(`${failed} struk gagal diunggah`, { title: 'Gagal upload' })
        } else {
          toast.warning(`${succeeded} berhasil, ${failed} gagal`, { title: 'Sebagian gagal' })
        }
      },
      onError: (error) => toast.error(getErrorMessage(error), { title: 'Gagal upload' }),
    })
  }

  const handleRetry = (id: string) => {
    retry.mutate(id, {
      onError: (error) => toast.error(getErrorMessage(error), { title: 'Gagal' }),
    })
  }

  return (
    <Container
      size="sm"
      px="md"
      py="lg"
      pb={isMobile ? 'calc(96px + env(safe-area-inset-bottom))' : 'lg'}
    >
      <Stack gap="lg">
        <PageHeader
          eyebrow="Pemindai Struk AI"
          title="Scan Struk dengan AI"
          subtitle="Unggah foto atau PDF struk, lalu biarkan AI membaca detail pengeluaran."
          titleSize="clamp(1.5rem, 5vw, 2rem)"
        />

        <Stack>
          <Text size="sm" c="dimmed">
            Tanggal belanja diambil otomatis dari struk. Jika tidak terbaca, dipakai waktu saat ini.
          </Text>

          <Group grow={isMobile}>
            <Button fullWidth leftSection={<IconCamera size={18} />} onClick={() => cameraRef.current?.click()} disabled={upload.isPending}>
              Ambil Foto
            </Button>
            <Button fullWidth variant="light" leftSection={<IconPhoto size={18} />} onClick={() => galleryRef.current?.click()} disabled={upload.isPending}>
              Galeri / PDF
            </Button>
          </Group>

          {upload.isPending && (
            <Paper withBorder p="sm" radius="md">
              <Group justify="space-between" mb={4}>
                <Text size="sm">
                  Mengunggah{upload.progress.total > 1 ? ` ${upload.progress.current}/${upload.progress.total}` : ''}...
                </Text>
                <Text size="sm" c="dimmed">
                  {upload.progress.percent}%
                </Text>
              </Group>
              <Progress value={upload.progress.percent} striped animated />
            </Paper>
          )}

          <Select
            label="Periode"
            placeholder="Pilih periode"
            data={periodOptions}
            value={activePeriod}
            onChange={setPeriod}
            searchable
            size="sm"
          />

          {invoices.length > 0 && (
            <SimpleGrid cols={{ base: 1, sm: 2 }} spacing="xs">
              <Select
                label="Filter status"
                size="xs"
                data={[
                  { value: 'all', label: 'Semua' },
                  { value: 'ANALYZING', label: 'Menunggu AI' },
                  { value: 'TO_REVIEW', label: 'Perlu Review' },
                  { value: 'SUBMITTED', label: 'Selesai' },
                  { value: 'ERROR', label: 'Gagal' },
                  { value: 'NOT_INVOICE', label: 'Bukan Invoice' },
                ]}
                value={statusFilter}
                onChange={(v) => setStatusFilter(v ?? 'all')}
              />
              <Select
                label="Urutkan"
                size="xs"
                data={[
                  { value: 'newest', label: 'Terbaru dulu' },
                  { value: 'oldest', label: 'Terlama dulu' },
                ]}
                value={sortBy}
                onChange={(v) => setSortBy(v ?? 'newest')}
              />
            </SimpleGrid>
          )}

          {isPending ? (
            <Group justify="center" py="xl">
              <Loader />
            </Group>
          ) : isError ? (
            <ErrorState message="Gagal memuat daftar struk." onRetry={() => void refetch()} />
          ) : invoices.length === 0 ? (
            <Paper withBorder p="xl" radius="md">
              <Stack align="center" gap={4}>
                <IconReceipt size={40} aria-hidden />
                <Text fw={600}>Belum ada struk</Text>
                <Text size="sm" c="dimmed" ta="center">
                  Unggah foto atau PDF struk di periode ini untuk mulai dianalisis AI.
                </Text>
              </Stack>
            </Paper>
          ) : (
            <>
              <Text size="sm" c="dimmed">
                {visible.length} struk
              </Text>
              <AppPagination data={visible} key={`${statusFilter}|${sortBy}|${activePeriod}`}>
                {(pageData) =>
                  pageData.length === 0 ? (
                    <Text size="sm" c="dimmed">
                      Tidak ada struk yang cocok dengan filter.
                    </Text>
                  ) : (
                    <Stack gap="sm">
                      {pageData.map((inv) => (
                        <InvoiceCard
                          key={inv.id}
                          invoice={inv}
                          onPreview={() => setViewingInvoice(inv)}
                          onReview={() => setReviewId(inv.id)}
                          onViewDetail={() => setViewingSubmitted(inv)}
                          onDelete={() => setDeleting(inv)}
                          onRetry={() => handleRetry(inv.id)}
                        />
                      ))}
                    </Stack>
                  )
                }
              </AppPagination>
            </>
          )}
        </Stack>
      </Stack>

      <input
        ref={cameraRef}
        type="file"
        accept="image/*"
        capture="environment"
        style={{ display: 'none' }}
        onChange={(e) => {
          const file = e.target.files?.[0] ?? null
          e.currentTarget.value = ''
          void pickFiles(file ? [file] : [])
        }}
      />
      <input
        ref={galleryRef}
        type="file"
        accept="image/*,application/pdf"
        multiple
        style={{ display: 'none' }}
        onChange={(e) => {
          const files = Array.from(e.target.files ?? [])
          e.currentTarget.value = ''
          void pickFiles(files)
        }}
      />

      {reviewId && (
        <ReviewModal
          invoiceId={reviewId}
          onClose={() => setReviewId(null)}
          onSubmitted={() => setReviewId(null)}
        />
      )}

      <DeleteInvoiceModal invoice={deleting} onClose={() => setDeleting(null)} />

      {viewingSubmitted && (
        <SubmittedExpensesModal
          invoiceId={viewingSubmitted.id}
          type={viewingSubmitted.type}
          onClose={() => setViewingSubmitted(null)}
        />
      )}

      {viewingInvoice && viewingInvoice.type !== 'pdf' && (
        <ImageViewerModal
          opened
          onClose={() => setViewingInvoice(null)}
          src={getInvoicePhotoUrl(viewingInvoice.id)}
          alt={viewingInvoice.name ?? 'Invoice'}
          title={viewingInvoice.name ?? 'Invoice'}
        />
      )}

      <Modal
        opened={!!viewingInvoice && viewingInvoice.type === 'pdf'}
        onClose={() => setViewingInvoice(null)}
        title={viewingInvoice?.name ?? 'Invoice'}
        size="md"
        centered
      >
        {viewingInvoice?.type === 'pdf' && (
          <Stack align="center" gap="sm">
            <IconFileTypePdf size={48} aria-hidden />
            <Button
              onClick={() => {
                const invoice = viewingInvoice
                setViewingInvoice(null)
                openPdf({
                  url: getInvoicePhotoUrl(invoice.id),
                  title: invoice.name ?? 'Invoice',
                  fileName: invoice.name ?? undefined,
                })
              }}
              variant="light"
            >
              Buka PDF
            </Button>
          </Stack>
        )}
      </Modal>
    </Container>
  )
}

export default ScanPage
