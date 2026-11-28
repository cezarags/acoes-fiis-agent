#!/usr/bin/env bash
# Confere o seu token da brapi chamando cada rota v2 que o projeto usa, com PETR4 e VALE3.
#
# Uso:
#   export BRAPI_TOKEN='seu-token'     # ou: set -a; source .env; set +a
#   ./scripts/testar-brapi.sh
#
# O token vai só no cabeçalho Authorization e nunca é impresso.
# Sem token, só as rotas de cotação funcionam (sandbox: PETR4, VALE3, MGLU3, ITUB4).
set -euo pipefail

BASE="https://brapi.dev"
TOKEN="${BRAPI_TOKEN:-${BRAPI_API_KEY:-}}"
AUTH=()
if [[ -n "$TOKEN" ]]; then
  AUTH=(-H "Authorization: Bearer ${TOKEN}")
else
  echo "Aviso: BRAPI_TOKEN vazio. Testando só o sandbox."
fi

# O plano gratuito aceita 1 ativo por chamada; com Startup/Pro, use PETR4,VALE3 numa chamada só.
SIMBOLOS="${SIMBOLOS:-PETR4,VALE3}"

rotas=(
  "/api/v2/stocks/quote?symbols=${SIMBOLOS}"
  "/api/v2/stocks/historical?symbols=${SIMBOLOS}&range=5d&interval=1d"
  "/api/v2/stocks/dividends?symbols=${SIMBOLOS}"
  "/api/v2/stocks/statistics?symbols=${SIMBOLOS}"
  "/api/v2/stocks/income-statement?symbols=${SIMBOLOS}&period=annual"
  "/api/v2/stocks/balance-sheet?symbols=${SIMBOLOS}&period=annual"
  "/api/v2/fii/indicators?symbols=MXRF11,HGLG11"
  "/api/v2/fii/dividends?symbols=MXRF11,HGLG11"
  "/api/v2/currency?currency=USD-BRL,EUR-BRL"
  "/api/v2/macro/latest?symbols=selic,cdi,ipca"
)

for rota in "${rotas[@]}"; do
  corpo=$(mktemp)
  status=$(curl -sS -o "$corpo" -w '%{http_code}' "${AUTH[@]}" "${BASE}${rota}" || echo "000")
  printf '\n=== %s  ->  HTTP %s\n' "$rota" "$status"
  # Primeiros 600 caracteres: o suficiente para ver o formato ou a mensagem de erro.
  head -c 600 "$corpo"; echo
  rm -f "$corpo"
done

cat <<'FIM'

Como ler:
  200  ok
  401  token ausente ou inválido (confira BRAPI_TOKEN)
  403  o seu plano não inclui este dado (brapi.dev/pricing)
  400  com mais de 1 símbolo no plano gratuito: rode com SIMBOLOS=PETR4
  429  limite de requisições: espere o tempo do cabeçalho Retry-After
FIM
