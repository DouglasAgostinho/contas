# Plano de trabalho

## Fase 0 — Ambiente
- [x] Inspecionar Mac, arquitetura, ferramentas existentes, espaço e repositório.
- [x] Preparar Android Studio, runtime Java, SDK, command-line tools e emulador ARM64. (JBR 25 do Android Studio; JDK 17 dedicado ficou pendente por restrições do instalador/link.)
- [x] Criar app mínimo Kotlin/Compose e Wrapper do Gradle.
- [x] Compilar, executar no emulador e validar teste básico.
- [x] Registrar versões, instruções e pendências.

## Fase 1 — Fundação (concluída em 2026-10-12; autorização recebida)
- [x] Definir e registrar versões de Navigation, Room, Hilt/KSP e estratégia inicial do banco.
- [x] Implementar tema Material 3 e navegação inferior para Início, Contas, Calendário e Relatórios.
- [x] Criar MVVM + Repository e banco Room local com modelo inicial e relações.
- [x] Adicionar testes de navegação e persistência Room; executar build, testes e validar no emulador.
- [x] Atualizar arquitetura, dados, UX, testes, operações e README com decisões e evidências.

## Fase 2 — Contas e categorias (concluída em 2026-10-12; autorização recebida)
- [x] Criar e validar entidades/casos de uso de despesas avulsas, incluindo valores em centavos.
- [x] Seed local das categorias iniciais e gerenciamento de adicionar, renomear e arquivar/restaurar.
- [x] Implementar cadastro, edição e exclusão confirmada de despesas avulsas.
- [x] Implementar listagem mensal, pesquisa textual e filtro por categoria.
- [x] Cobrir validações, filtros, CRUD e navegação com testes unitários/Room/Compose; validar no emulador.
- [x] Atualizar documentação e decisões da fase.

## Fase 3 — Pagamentos (concluída em 2026-10-12; autorização recebida)
- [x] Registrar pagamentos integrais, parciais e múltiplos com data efetiva.
- [x] Consultar, editar e excluir pagamentos com confirmação e recálculo automático.
- [x] Calcular total pago, saldo, estados pendente/parcial/paga e vencida independente do estado de quitação.
- [x] Validar pagamentos dentro de transação, tornar retries idempotentes, bloquear concorrência acima do saldo e proteger histórico em edição/exclusão da conta.
- [x] Testar lógica, persistência, concorrência e fluxo Compose no emulador; atualizar documentação.

## Fase 4 — Recorrências (implementada e validada em 2026-10-12)
- [x] Regras diária, semanal, mensal e anual com intervalos e geração sob demanda do mês visualizado.
- [x] Ocorrências independentes, exclusão com exceção para evitar reaparecimento e edição desta ocorrência, desta e futuras ou de toda série.
- [x] Preservar IDs e pagamentos durante edição; tratar dia 31 e 29 de fevereiro.
- [x] Migração Room v1→v2 e testes unitários das datas especiais; build debug concluído.

## Fase 5 — Visualização e notificações (implementada e validada em 2026-10-12)
- [x] Dashboard com totais previstos, pagos, pendentes, atrasos de meses anteriores, contagem e próximos vencimentos.
- [x] Calendário mensal com indicadores de vencimento e contas por dia selecionado.
- [x] Relatórios por vencimento, categoria, comparação mensal e histórico por data efetiva de pagamento.
- [x] Configurações locais de lembrete, horário e escolha de quais avisos enviar.
- [x] Notificações locais reagendadas ao alterar despesas/pagamentos e após reinício; permissão Android 13+ respeitada.
- [x] Build, testes unitários e fluxo instrumentado no emulador aprovados.

## Fase 6 — Backup e estabilização
- [x] Planejar e implementar backup versionado JSON completo, incluindo entidades financeiras, exceções e configurações de lembrete.
- [x] Restaurar via seletor nativo após confirmação; validar arquivo antes da transação e preservar a base em erro.
- [x] Exportar relatório CSV usando vencimento da conta e data efetiva dos pagamentos.
- [x] Testar round-trip do backup, rejeição de arquivo inválido com rollback e exportação CSV.
- [x] Executar regressão unitária/instrumentada, revisar acessibilidade e desempenho.
- [x] Gerar, instalar e abrir APK final de debug; documentar estado para build de release assinado.
