#!/bin/bash
cd "$(dirname "$0")"
command -v node >/dev/null || { echo "Node.js kurulu değil. https://nodejs.org adresinden LTS sürümünü kurup tekrar çalıştırın."; read -p "Enter..."; exit 1; }
[ -d node_modules/three ] || { echo "Gerekli paketler indiriliyor, bir kez yapılır..."; npm install || exit 1; }
npx playwright install chromium || exit 1
node render-pc.js tr 2
read -p "Bitti. Kapatmak için Enter..."
