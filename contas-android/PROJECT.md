# Contas a Pagar — Android

## Objetivo
Aplicativo Android nativo, local e offline para organizar despesas, vencimentos e pagamentos pessoais.

## Limites do MVP
Sem conta/login, servidor, sincronização, anúncios, analytics, receitas ou integração bancária. Ver `docs/REQUIREMENTS.md`.

## Stack
Kotlin, Jetpack Compose, Material 3, Room/SQLite, MVVM + Repository, Coroutines/Flow, Hilt, Navigation Compose e Gradle Wrapper. Configurações locais simples de lembrete são persistidas em SharedPreferences; dados financeiros permanecem no Room.

## Fases
Ambiente (0), fundação (1), contas e categorias (2), pagamentos (3), recorrências (4), visualização/notificações (5), backup/estabilização (6). As Fases 1 a 6 foram implementadas em 2026-10-12. Na validação mais recente, passaram 11 testes unitários e 12 instrumentados, incluindo migração Room v1→v3, divisão parcelada e interface de edição; o APK debug foi montado e aberto no emulador.
