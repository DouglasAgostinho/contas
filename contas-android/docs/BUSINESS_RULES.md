# Regras de negócio

- Dinheiro em centavos inteiros; total pago é a soma dos pagamentos e saldo é valor devido menos total pago. Nunca exceder o devido.
- Cada pagamento possui valor positivo e data efetiva independente do vencimento. Inclusão e edição validam o saldo dentro de uma transação Room; concorrência não pode ultrapassar o valor devido.
- O formulário mantém um identificador da operação durante a tentativa de gravação: cliques repetidos/retries da mesma ação são idempotentes e não geram pagamentos duplicados.
- Ao editar uma conta com pagamentos, o novo valor não pode ficar abaixo do total já pago. Uma conta que tem pagamentos não pode ser excluída, para não apagar o histórico financeiro.
- Excluir um pagamento exige confirmação e recalcula os totais e saldo a partir do histórico remanescente.
- Estados: pendente (total pago zero), parcialmente paga (total pago positivo e saldo restante positivo) e paga (saldo zero). Atraso é calculado separadamente pela data local e saldo positivo; uma conta parcial pode estar vencida.
- Despesa avulsa requer descrição não vazia (até 120 caracteres), valor positivo em centavos, vencimento e categoria ativa. Nome de categoria deve ser único sem distinção entre maiúsculas/minúsculas e ter até 40 caracteres.
- Arquivar uma categoria remove-a das novas escolhas, sem excluir nem alterar despesas existentes; é possível restaurá-la.
- Pesquisa mensal considera descrição, observações e nome da categoria; filtro de categoria e mês selecionado são aplicados à listagem.
- Vencimento e pagamento são datas distintas. A condição vencida considera data local e saldo positivo; pagamento parcial não remove vencimento.
- Pagamentos pertencem a ocorrências. Ocorrências excluídas deixam exceções persistentes; alterar séries não apaga histórico.
- Ocorrências mensais no dia inexistente usam o último dia do mês; 29/02 anual usa 28/02 em anos comuns.
- Em `REPEAT_AMOUNT`, frequência escolhe o período e `futureOccurrenceCount` limita ocorrências posteriores à conta inicial; `null` mantém a série indefinidamente. O modo indefinido mensal gera uma ocorrência em cada mês futuro. Em `INSTALLMENTS`, `installmentCount` é o total de parcelas, incluindo a ocorrência inicial.
- Confirmação para operações destrutivas e transações para mudanças financeiras relacionadas.
