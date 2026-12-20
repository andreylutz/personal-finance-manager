#!/usr/bin/env bash
set -euo pipefail
umask 077

for name in DEPLOY_HOST DEPLOY_USER DEPLOY_SSH_KEY DEPLOY_KNOWN_HOSTS DEPLOY_IMAGE REGISTRY_USERNAME REGISTRY_TOKEN; do
  if [[ -z "${!name:-}" ]]; then
    printf 'Missing required environment value %s\n' "$name" >&2
    exit 1
  fi
done

if [[ ! "$DEPLOY_IMAGE" =~ ^ghcr\.io/[a-z0-9][a-z0-9._-]*/personal-finance-manager@sha256:[a-f0-9]{64}$ ]]; then
  printf 'Expected the personal-finance-manager GHCR digest reference\n' >&2
  exit 1
fi

deploy_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
scratch=$(mktemp -d)
trap 'rm -rf -- "$scratch"' EXIT

export DEPLOY_KEY_FILE="$scratch/ssh_key"
export DEPLOY_KNOWN_HOSTS_FILE="$scratch/known_hosts"
printf '%s\n' "$DEPLOY_SSH_KEY" > "$DEPLOY_KEY_FILE"
printf '%s\n' "$DEPLOY_KNOWN_HOSTS" > "$DEPLOY_KNOWN_HOSTS_FILE"
unset DEPLOY_SSH_KEY DEPLOY_KNOWN_HOSTS
export ANSIBLE_HOST_KEY_CHECKING=True ANSIBLE_NOCOLOR=1 ANSIBLE_STDOUT_CALLBACK=default

run_playbook() {
  local label=$1 recap status=0 failed_task
  printf '%s\n' "$label"
  ansible-playbook -i "$deploy_dir/inventory.yml" "$deploy_dir/deploy.yml" > "$scratch/ansible.log" 2>&1 || status=$?

  # Publish only the fixed alias and Ansible counters.
  recap=$(awk '/^finance-server[[:space:]]*:[[:space:]]+ok=[0-9]+[[:space:]]+changed=[0-9]+[[:space:]]+unreachable=[0-9]+[[:space:]]+failed=[0-9]+[[:space:]]+skipped=[0-9]+[[:space:]]+rescued=[0-9]+[[:space:]]+ignored=[0-9]+[[:space:]]*$/ {
    $1=$1; print; exit
  }' "$scratch/ansible.log")

  if [[ -n "$recap" ]]; then
    printf '%s\n' "$recap"
  fi
  if (( status != 0 )) || [[ -z "$recap" ]]; then
    failed_task=$(awk '
      /^TASK \[[A-Za-z][A-Za-z ]*\] \*+$/ { task=$0; sub(/ \*+$/, "", task) }
      /^(fatal: \[finance-server\]|\[ERROR\]: Task failed)/ && task != "" { print task; exit }
    ' "$scratch/ansible.log")
    printf 'Ansible did not complete successfully (exit %d) %s\n' "$status" "$failed_task" >&2
    return 1
  fi

  printf 'Remote CLI accepted help and exit. The data volume is writable.\n'
  if [[ "$label" == "Idempotence check" && "$recap" != *" changed=0 "* ]]; then
    printf 'Repeated deployment must report changed=0\n' >&2
    return 1
  fi
}

printf 'Deploying %s\n' "$DEPLOY_IMAGE"
run_playbook "Initial deployment"
run_playbook "Idempotence check"
