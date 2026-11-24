#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
VENV_DIR="${SCRIPT_DIR}/.venv"

if [ ! -d "${VENV_DIR}" ]; then
  if python3 -m venv "${VENV_DIR}" 2>/dev/null; then
    echo "Created virtual environment with ensurepip."
  else
    echo "ensurepip unavailable; creating venv --without-pip and bootstrapping pip..."
    python3 -m venv --without-pip "${VENV_DIR}"
    curl -fsSL https://bootstrap.pypa.io/get-pip.py -o /tmp/voxcare_get_pip.py
    "${VENV_DIR}/bin/python" /tmp/voxcare_get_pip.py
    rm -f /tmp/voxcare_get_pip.py
  fi
fi

"${VENV_DIR}/bin/python" -m pip install --upgrade pip
"${VENV_DIR}/bin/python" -m pip install -r "${SCRIPT_DIR}/requirements-test.txt"
"${VENV_DIR}/bin/python" -m unittest discover -s "${SCRIPT_DIR}/tests" -v
