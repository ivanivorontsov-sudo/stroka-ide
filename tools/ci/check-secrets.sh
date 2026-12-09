#!/usr/bin/env bash
# Не даём закоммитить ключи подписи и пароли (после утечки общего ключа user-apps.p12 до 1.13).
# Запуск: tools/ci/check-secrets.sh (в CI — перед сборкой). Код выхода 1 — найдено.
set -u
cd "$(git rev-parse --show-toplevel)"
fail=0
keys=$(git ls-files | grep -Ei '\.(p12|pfx|jks|keystore|bks|pem|key)$' || true)
if [ -n "$keys" ]; then
  echo "::error::В репозитории лежат файлы ключей:"; echo "$keys"; fail=1
fi
pattern='(store|key)Password[[:space:]]*[=:(][[:space:]]*["'"'"'][^"'"'"'$]+["'"'"']|DEFAULT_PASSWORD[[:space:]]*=|-----BEGIN ([A-Z]+ )?PRIVATE KEY-----|ghp_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,}|AKIA[0-9A-Z]{16}|xox[baprs]-[A-Za-z0-9-]{10,}|-storepass[[:space:]]+[^$[:space:]]+|stroka-user["'"'"']'
hits=$(git ls-files -z | grep -zvE '^tools/ci/check-secrets\.sh$|\.(png|jpg|jpeg|webp|gif|ico|jar|aar|so|dll|exe|apk|zip|gz|xz|ttf|otf|bin)$' \
  | xargs -0 grep -nIE "$pattern" 2>/dev/null || true)
if [ -n "$hits" ]; then
  echo "::error::Похоже на пароль или секрет в коде:"; echo "$hits"; fail=1
fi
[ $fail = 0 ] && echo "Секретов и ключей в репозитории не найдено."
exit $fail
