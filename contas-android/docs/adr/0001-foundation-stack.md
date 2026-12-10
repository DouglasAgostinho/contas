# ADR 0001 — Fundação do aplicativo

- Status: aceita
- Data: 2026-10-12

## Contexto

A Fase 1 precisa fornecer navegação, tema, banco local e estrutura testável sem antecipar o CRUD financeiro.

## Decisão

Manter um único módulo Android; usar Compose + Material 3 + Navigation Compose, MVVM com Repository/Flow, Hilt para injeção e Room/SQLite para armazenamento. As telas mostram estados vazios conectados à observação Room. Fixar schema Room v1 exportado e persistir datas civis como epoch day e valores financeiros como centavos inteiros. A paleta deriva da amostra do cabeçalho azul do mockup, escurecida em cerca de 7%.

Versões nesta entrega: Navigation 2.10.2, Room 2.8.5, Hilt 2.60.1 e KSP 2.3.9, além das versões Android/Compose documentadas em `OPERATIONS.md`.

## Consequências

O banco pode evoluir com migrações explícitas, sem fallback destrutivo. Regras de negócio não são garantidas pelo DAO nesta fase e devem residir em casos de uso/repositórios antes de ativar operações financeiras. DataStore e abstrações de notificação/importação são adiadas até existir comportamento que as utilize.
