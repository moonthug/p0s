#!/bin/sh
# Keeps the home lab on the latest images: CI publishes p0s-api and p0s-web to GHCR on every push to main, and this
# pulls them and restarts whatever changed. Leave it running on the printer host. Plain POSIX sh, so `sh script` works.
#
#   ./scripts/auto-update.sh [compose-dir]      # the directory with docker-compose.yml (default: the current one)
#   INTERVAL=60 ./scripts/auto-update.sh        # check every 60 s instead of 30
#
# To keep it running across logouts and reboots, run it as a systemd service, e.g. /etc/systemd/system/p0s-update.service:
#
#   [Unit]
#   Description=Pull and restart p0s when new images are published
#   After=docker.service
#   Requires=docker.service
#
#   [Service]
#   ExecStart=/home/pi/p0s/scripts/auto-update.sh /home/pi/p0s
#   Restart=always
#
#   [Install]
#   WantedBy=multi-user.target
#
# then: sudo systemctl enable --now p0s-update && journalctl -fu p0s-update
set -u

interval="${INTERVAL:-30}"
cd "${1:-.}" || exit 1

if [ ! -f docker-compose.yml ]; then
  echo "No docker-compose.yml in $(pwd); pass the directory it's in." >&2
  exit 1
fi

log() {
  printf '%s %s\n' "$(date '+%F %T')" "$*"
}

# The local image ID behind each image the compose file names. A pull that brings nothing new leaves these unchanged.
image_ids() {
  docker compose config --images | sort -u | while read -r image; do
    printf '%s %s\n' "$image" "$(docker image inspect --format '{{.Id}}' "$image" 2>/dev/null)"
  done
}

log "Watching $(pwd) for new images every ${interval}s"
docker compose up -d --remove-orphans

while true; do
  before="$(image_ids)"

  if docker compose pull --quiet; then
    after="$(image_ids)"

    if [ "$before" != "$after" ]; then
      log "New images:"
      printf '%s\n' "$after" | grep -vxF "$before" | sed 's/^/  /'

      # up -d recreates only the containers whose image changed.
      if docker compose up -d --remove-orphans; then
        docker image prune --force > /dev/null
        log "Updated"
      else
        log "Restart failed; will retry on the next check"
      fi
    fi
  else
    log "Pull failed (network or registry?); retrying in ${interval}s"
  fi

  sleep "$interval"
done
