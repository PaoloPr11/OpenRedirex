#!/bin/bash

export LHOST="https://evil.com"
RED='\033[0;31m'
NC='\033[0m' # No Color

OLLAMA_URL="${OLLAMA_URL:-http://127.0.0.1:11434}"
OLLAMA_MODEL="${OLLAMA_MODEL:-gpt-oss:20b}"
AI_ASSIST=false

usage() {
  cat <<EOF
Uso: $0 [opcoes]

Opcoes:
  --ai-assist             Inicia um assistente interativo usando Ollama
  --ollama-url URL        URL do Ollama (padrao: \$OLLAMA_URL ou http://127.0.0.1:11434)
  --ollama-model MODELO   Modelo Ollama (padrao: \$OLLAMA_MODEL ou gpt-oss:20b)
  -h, --help              Exibe esta ajuda
EOF
}

while [ "$#" -gt 0 ]; do
  case "$1" in
    --ai-assist)
      AI_ASSIST=true
      shift
      ;;
    --ollama-url)
      [ "$#" -ge 2 ] || { echo "Erro: --ollama-url requer uma URL."; exit 2; }
      OLLAMA_URL="$2"
      shift 2
      ;;
    --ollama-model)
      [ "$#" -ge 2 ] || { echo "Erro: --ollama-model requer um modelo."; exit 2; }
      OLLAMA_MODEL="$2"
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Erro: argumento desconhecido: $1"
      usage
      exit 2
      ;;
  esac
done

ollama_assist() {
  if ! command -v python3 >/dev/null 2>&1; then
    echo "Erro: python3 e necessario para usar o Ollama."
    return 1
  fi

  echo "Assistente Ollama (${OLLAMA_MODEL})"
  echo "Digite sair para encerrar."

  while true; do
    read -r -p "Voce: " question
    [ "$question" = "sair" ] && break
    [ -n "$question" ] || continue

    OLLAMA_URL="$OLLAMA_URL" OLLAMA_MODEL="$OLLAMA_MODEL" QUESTION="$question" python3 <<'PY'
import json
import os
import urllib.error
import urllib.request

url = os.environ["OLLAMA_URL"].rstrip("/") + "/api/chat"
payload = {
    "model": os.environ["OLLAMA_MODEL"],
    "stream": False,
    "messages": [
        {
            "role": "system",
            "content": (
                "Voce ajuda a operar uma ferramenta Bash de teste de open redirect. "
                "Explique comandos com cautela, use apenas URLs autorizadas pelo usuario "
                "e nao forneca instrucoes para invasao ou acesso nao autorizado."
            ),
        },
        {"role": "user", "content": os.environ["QUESTION"]},
    ],
}

request = urllib.request.Request(
    url,
    data=json.dumps(payload).encode("utf-8"),
    headers={"Content-Type": "application/json"},
    method="POST",
)

try:
    with urllib.request.urlopen(request, timeout=120) as response:
        data = json.loads(response.read().decode("utf-8"))
    print("Ollama:", data.get("message", {}).get("content", "").strip())
except urllib.error.URLError as error:
    print("Erro ao conectar ao Ollama:", error)
except (json.JSONDecodeError, KeyError) as error:
    print("Erro na resposta do Ollama:", error)
PY
  done
}

if [ "$AI_ASSIST" = true ]; then
  ollama_assist
  exit 0
fi

echo "Pilih mode pemindaian:"
echo "1) Single target"
echo "2) Mass scan dari daftar subdomain"
read -r -p "Masukkan pilihan Anda (1/2): " mode

echo "Pilih jenis payload:"
echo "1) Basic payload (https://evil.com)"
echo "2) Custom payload dari file"
read -r -p "Masukkan pilihan Anda (1/2): " payload_mode

if [ "$payload_mode" == "1" ]; then
  payload_list=("$LHOST")
elif [ "$payload_mode" == "2" ]; then
  read -r -p "Masukkan path ke file daftar payload: " payload_file
  
  if [ ! -f "$payload_file" ]; then
    echo "File tidak ditemukan: $payload_file"
    exit 1
  fi
  
  mapfile -t payload_list < "$payload_file"
else
  echo "Pilihan tidak valid. Keluar."
  exit 1
fi

# Tanya apakah hasil akan disimpan
read -r -p "Apakah Anda ingin menyimpan hasil yang rentan? (y/n): " save_results
if [ "$save_results" == "y" ]; then
  read -r -p "Masukkan nama file untuk menyimpan hasil: " output_file
  echo "Menyimpan hasil ke $output_file..."
  : > "$output_file"  # Buat file kosong atau timpa jika sudah ada
fi

scan_domain() {
  domain=$1
  echo "Memindai $domain untuk kerentanan open redirect..."

  for payload in "${payload_list[@]}"; do
    gau "$domain" | gf redirect | qsreplace "$payload" | while read -r url; do
      if curl -Is "$url" 2>&1 | grep -q "Location: $payload"; then
        echo -e "${RED}VULN! $url${NC}"
        if [ "$save_results" == "y" ]; then
          echo "VULN! $url" >> "$output_file"
        fi
      else
        echo "Not vulnerable: $url"
      fi
    done
  done
}

if [ "$mode" == "1" ]; then
  read -r -p "Masukkan URL target: " domain
  scan_domain "$domain"

elif [ "$mode" == "2" ]; then
  read -r -p "Masukkan path ke file daftar subdomain: " subdomain_file
  
  if [ ! -f "$subdomain_file" ]; then
    echo "File tidak ditemukan: $subdomain_file"
    exit 1
  fi
  
  while read -r domain; do
    scan_domain "$domain"
  done < "$subdomain_file"
  
else
  echo "Pilihan tidak valid. Keluar."
  exit 1
fi

if [ "$save_results" == "y" ]; then
  echo "Hasil yang rentan telah disimpan di $output_file."
fi
