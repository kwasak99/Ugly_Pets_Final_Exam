#!/bin/sh
# Installs dependencies (first run only) and starts the API on port 3000.
cd "$(dirname "$0")/backend" || exit 1
npm install && npm start
