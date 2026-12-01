#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
python3 -m venv .venv-graphify
.venv-graphify/bin/python -m pip install 'graphifyy[sql]==0.9.121'
export GRAPHIFY_VIZ_NODE_LIMIT=0
.venv-graphify/bin/graphify update .
