#!/usr/bin/env bash
#
# deploy-prod-on-this-vps.sh
#
# Build & deploy produksi LANGSUNG di VPS ini memakai docker-compose.prod.yml.
# Tidak menjalankan git pull/push/commit/checkout: kode yang dideploy adalah
# working tree saat ini apa adanya.
#
# Alur:
#   1. validasi Docker, Compose, file compose, dan backend/.env
#   2. backup database via scripts/backup_mysql.sh (lewati dengan SKIP_BACKUP=1)
#   3. tag image backend sebelumnya ke rollback-<timestamp>
#   4. build image backend JVM (backend/Dockerfile) -> expense-tracker-backend-jvm:latest
#   5. docker compose -f docker-compose.prod.yml up -d --build
#   6. reload nginx host (bila ada) agar proxy memakai IP container terbaru
#   7. health gate /ready dengan retry
#   8. bersihkan dangling image
#   9. housekeeping tag rollback: hapus yang lebih tua dari KEEP_ROLLBACK_DAYS
#      atau melebihi KEEP_ROLLBACKS terbaru
#
# Variabel opsional:
#   SKIP_BACKUP=1             lewati backup database
#   KEEP_ROLLBACKS=2          jumlah tag rollback terbaru yang disimpan
#   KEEP_ROLLBACK_DAYS=14     umur maksimal tag rollback (hari)
#   BACKEND_IMAGE=...         override nama image backend
#
# Rollback:
#   docker tag expense-tracker-backend-jvm:rollback-<timestamp> expense-tracker-backend-jvm:latest
#   docker compose -f docker-compose.prod.yml up -d --no-build

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "${SCRIPT_DIR}"

COMPOSE_FILE="docker-compose.prod.yml"
IMAGE="${BACKEND_IMAGE:-expense-tracker-backend-jvm:latest}"
IMAGE_REPO="${IMAGE%:*}"
KEEP_ROLLBACKS="${KEEP_ROLLBACKS:-2}"
KEEP_ROLLBACK_DAYS="${KEEP_ROLLBACK_DAYS:-14}"

if ! [[ "${KEEP_ROLLBACKS}" =~ ^[0-9]+$ ]]; then
    echo "ERROR: KEEP_ROLLBACKS harus berupa angka >= 0" >&2
    exit 1
fi
if ! [[ "${KEEP_ROLLBACK_DAYS}" =~ ^[0-9]+$ ]]; then
    echo "ERROR: KEEP_ROLLBACK_DAYS harus berupa angka >= 0" >&2
    exit 1
fi
if ! command -v docker >/dev/null 2>&1; then
    echo "ERROR: docker tidak ditemukan" >&2
    exit 1
fi
if ! docker compose version >/dev/null 2>&1; then
    echo "ERROR: docker compose tidak tersedia" >&2
    exit 1
fi
if [ ! -f "${COMPOSE_FILE}" ]; then
    echo "ERROR: ${COMPOSE_FILE} tidak ditemukan di ${SCRIPT_DIR}" >&2
    exit 1
fi
if [ ! -f backend/.env ]; then
    echo "ERROR: backend/.env tidak ditemukan" >&2
    exit 1
fi

echo "==> [1/9] validasi compose produksi"
docker compose -f "${COMPOSE_FILE}" config >/dev/null

if command -v git >/dev/null 2>&1 && git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    echo "    branch : $(git branch --show-current 2>/dev/null || echo '-')"
    echo "    commit : $(git rev-parse --short HEAD 2>/dev/null || echo '-')"
    if [ -n "$(git status --porcelain)" ]; then
        echo "    catatan: working tree dirty; perubahan lokal ikut dideploy (git tidak diubah)"
    fi
fi

echo "==> [2/9] backup database"
if [ "${SKIP_BACKUP:-0}" = "1" ]; then
    echo "    dilewati (SKIP_BACKUP=1)"
else
    "${SCRIPT_DIR}/scripts/backup_mysql.sh"
fi

echo "==> [3/9] tag image rollback"
PREV_IMAGE_ID="$(docker image inspect "${IMAGE}" --format '{{.Id}}' 2>/dev/null || true)"
ROLLBACK_TAG=""
if [ -n "${PREV_IMAGE_ID}" ]; then
    ROLLBACK_TAG="${IMAGE_REPO}:rollback-$(date +%Y%m%d%H%M%S)"
    docker tag "${PREV_IMAGE_ID}" "${ROLLBACK_TAG}"
    echo "    ${ROLLBACK_TAG}"
else
    echo "    belum ada image ${IMAGE}, rollback tag dilewati"
fi

echo "==> [4/9] build image backend JVM (${IMAGE})"
docker build -f backend/Dockerfile -t "${IMAGE}" backend/

echo "==> [5/9] docker compose -f ${COMPOSE_FILE} up -d --build"
docker compose -f "${COMPOSE_FILE}" up -d --build

echo "==> [6/9] reload nginx host (bila ada)"
if docker ps --format '{{.Names}}' | grep -qx 'nginx'; then
    if docker exec nginx nginx -t >/dev/null 2>&1; then
        docker exec nginx nginx -s reload
        echo "    nginx direload"
    else
        echo "    PERINGATAN: konfigurasi nginx tidak valid, reload dilewati" >&2
    fi
else
    echo "    container nginx tidak ditemukan, dilewati"
fi

echo "==> [7/9] health gate /ready"
for i in $(seq 1 30); do
    if docker compose -f "${COMPOSE_FILE}" exec -T backend \
        curl -fsS http://localhost:8080/ready >/dev/null 2>&1; then
        echo "    backend ready (${i}x probe)"
        break
    fi
    if [ "${i}" = "30" ]; then
        echo "ERROR: backend tidak ready" >&2
        docker compose -f "${COMPOSE_FILE}" logs --tail=80 backend >&2
        exit 1
    fi
    sleep 2
done

echo "==> [8/9] bersihkan dangling image"
docker image prune -f || true

echo "==> [9/9] housekeeping tag rollback (maks ${KEEP_ROLLBACK_DAYS} hari, simpan ${KEEP_ROLLBACKS} terbaru)"
mapfile -t ROLLBACK_TAGS < <(
    docker images "${IMAGE_REPO}" --format '{{.Tag}}' \
        | grep '^rollback-' \
        | sort -r \
        || true
)
CUTOFF_EPOCH=$(( $(date +%s) - KEEP_ROLLBACK_DAYS * 86400 ))
KEPT_ROLLBACKS=0
for tag in "${ROLLBACK_TAGS[@]}"; do
    delete_reason=""
    tag_epoch=""
    if [[ "${tag}" =~ ^rollback-([0-9]{14})$ ]]; then
        tag_epoch="$(date -d "${BASH_REMATCH[1]}" +%s 2>/dev/null || true)"
    fi
    if [ -n "${tag_epoch}" ] && [ "${tag_epoch}" -lt "${CUTOFF_EPOCH}" ]; then
        delete_reason="lebih tua dari ${KEEP_ROLLBACK_DAYS} hari"
    elif [ "${KEPT_ROLLBACKS}" -ge "${KEEP_ROLLBACKS}" ]; then
        delete_reason="melebihi ${KEEP_ROLLBACKS} rollback terbaru"
    fi

    if [ -n "${delete_reason}" ]; then
        echo "    hapus ${tag} (${delete_reason})"
        docker rmi "${IMAGE_REPO}:${tag}" || true
    else
        KEPT_ROLLBACKS=$((KEPT_ROLLBACKS + 1))
    fi
done
if [ "${#ROLLBACK_TAGS[@]}" -eq 0 ]; then
    echo "    belum ada tag rollback"
fi

echo ""
echo "Deploy produksi di VPS selesai."
docker compose -f "${COMPOSE_FILE}" ps
echo ""
echo "Log    : docker compose -f ${COMPOSE_FILE} logs -f backend"
if [ -n "${ROLLBACK_TAG}" ]; then
    echo "Rollback:"
    echo "  docker tag ${ROLLBACK_TAG} ${IMAGE}"
    echo "  docker compose -f ${COMPOSE_FILE} up -d --no-build"
fi
