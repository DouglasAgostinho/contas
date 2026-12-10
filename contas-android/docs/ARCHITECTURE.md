# Arquitetura atual

Aplicativo em módulo Android único. `MainActivity` é o ponto de entrada Compose e obtém `MainViewModel` pelo Hilt. A UI recebe estado observável; o ViewModel consome `ExpenseRepository`, `CategoryRepository`, `PaymentRepository`, `RecurrenceRepository` e `BackupRepository`. Os repositórios Room expõem fluxos do DAO e aplicam regras de escrita. `PaymentRepository`, edições recorrentes, operações de backup/restauração e atualizações financeiras usam transações de `ContasDatabase.withTransaction`.

```text
MainActivity → MainViewModel → {Expense, Category, Payment, Recurrence, Backup}Repository → ContasDao → Room/SQLite
                       ↓                                              ↑
              ContasApp + ContasTheme                          Domain rules
```

Navigation Compose contém os quatro destinos raiz: Início, Contas, Calendário e Relatórios, além dos fluxos de cadastro/edição/detalhes, categorias e configurações. O acesso ao seletor de documentos do sistema é feito por SAF; arquivos JSON são versionados, validados antes de restaurar e aplicados em uma transação Room. Os totais/status de pagamento são derivados do histórico, sem estado duplicado no banco.

## Persistência e evolução

Room schema versão 1 é exportado para `app/schemas/` e versionado. Datas civis usam `Long` em dias Unix (`epochDay`), evitando conversões de fuso; instantes técnicos de criação usam epoch milliseconds. Valores de dinheiro são `Long` em centavos. Alterações de schema futuras exigem incrementar versão, criar e testar migração explícita e manter o JSON de schema atualizado.

O banco abre em `Room.databaseBuilder` sem destructive fallback. Pagamentos são inseridos/editados com validação do saldo dentro da mesma transação que consulta o ledger, serializando tentativas concorrentes. A edição do valor da conta também checa os pagamentos na transação; exclusão da conta com histórico é bloqueada. Exclusão de pagamento recalcula os valores por derivação dos registros restantes.
