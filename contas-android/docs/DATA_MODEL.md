# Modelo de dados — Room v4

Schema Room v4 exportado em `app/schemas/br.com.ares.contas.data.local.ContasDatabase/4.json` (schemas v1 a v3 permanecem disponíveis para migrações).

| Tabela | Campos-chave | Relações e regras |
|---|---|---|
| `categories` | `id`, `name`, `colorHex`, `archived` | Nome único; categorias arquivadas podem permanecer ligadas ao histórico. |
| `recurrence_rules` | `id`, `frequency`, `interval`, `anchorDateEpochDay`, `description`, `amountCents`, `categoryId`, `notes?`, `endDateEpochDay?`, `amountMode`, `installmentCount?`, `futureOccurrenceCount?` | Identidade e dados-base da série; a frequência determina o período e o número opcional limita quantas ocorrências vêm após a âncora. `null` significa sem limite; frequência mensal sem limite cria uma conta em todos os meses futuros. `REPEAT_AMOUNT` repete o valor em cada ocorrência; `INSTALLMENTS` divide o total no número definido de parcelas, com centavos residuais atribuídos às primeiras. |
| `expenses` | `id`, `description`, `amountCents`, `dueDateEpochDay`, `categoryId`, `recurrenceId?`, `occurrenceDateEpochDay?`, `occurrenceEdited` | FK categoria `RESTRICT`; FK série `SET_NULL`; índices por categoria/série/vencimento e unicidade `(recurrenceId, occurrenceDateEpochDay)`. |
| `recurrence_exceptions` | `(recurrenceId, occurrenceDateEpochDay)`, `reason` | Chave composta; FK série `CASCADE`. |
| `payments` | `id`, `expenseId`, `amountCents`, `paidAtEpochDay` | Cada pagamento aponta para uma despesa/ocorrência; FK `CASCADE` no banco, enquanto a camada de repositório bloqueia exclusão de despesas com pagamentos. |

Dinheiro é `Long` em centavos. Vencimentos, pagamentos e datas âncora são `Long` em dias Unix (datas civis, sem horário/fuso); timestamps técnicos são epoch milliseconds. IDs são strings. As dez categorias iniciais são inseridas idempotentemente pela camada de repositório; contas, pagamentos e recorrências não são pré-semeados.

## Integridade e migração

Room aplica FKs e índices; `ContasDatabase` exporta schema e está na versão 4. A migração 1→2 adiciona os campos do template da série e a marca de edição da ocorrência; a migração 2→3 acrescenta modo e quantidade de parcelas; a migração 3→4 acrescenta o limite de ocorrências futuras e normaliza o intervalo para 1. Ocorrências são geradas idempotentemente apenas para o mês selecionado e o plano parcelado termina após N ocorrências. Exclusões recorrentes registram exceções; pagamentos permanecem ligados ao ID da ocorrência. Alterações são transacionais e verificam que o valor devido não fique abaixo do total pago. O estado da despesa é derivado do total do histórico.

O backup portátil usa JSON com `format = "contas-a-pagar-backup"` e `formatVersion = 1`; inclui todas as cinco tabelas, preferências de lembrete e tela inicial. Backups anteriores sem `appSettings` restauram a tela inicial padrão Contas. A validação checa referências, IDs duplicados, datas, valores e limites antes da transação de substituição. O limite de leitura e escrita é 20 MiB. A restauração limpa/inclui as tabelas em ordem de FK dentro de uma transação; erro de inserção reverte a substituição inteira. A versão do arquivo é independente da versão de schema do Room.
