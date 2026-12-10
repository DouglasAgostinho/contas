# Contas a Pagar

Aplicativo Android nativo para organizar contas a pagar pessoais. Funciona 100% offline: não tem login, servidor, nuvem, anúncios nem telemetria. Todos os dados ficam no aparelho.

<p align="center">
  <img src="template/Mockup%20do%20App%20Contas%20a%20Pagar%20em%20Azul%20Pastel.png" alt="Mockup do app" width="360">
</p>

## Funcionalidades

- **Contas e categorias:** cadastro, edição e exclusão de despesas; categorias que podem ser criadas, renomeadas, arquivadas e restauradas.
- **Pagamentos:** pagamentos integrais, parciais e múltiplos, cada um com data efetiva própria. Status calculado automaticamente (pendente, parcialmente paga, paga) e indicação de atraso.
- **Recorrências:** diária, semanal, mensal e anual, com repetição do valor ou divisão em parcelas. Edição de uma ocorrência, das próximas ou da série inteira.
- **Visão geral:** dashboard do mês com previsto, pago, pendente e atrasos; calendário de vencimentos; relatórios por categoria e comparação com o mês anterior.
- **Lembretes:** notificações locais 3 dias antes, 1 dia antes e no vencimento, no horário escolhido.
- **Backup:** exportação e restauração completa em JSON e exportação de relatório em CSV.

## Tecnologias

Kotlin · Jetpack Compose · Material 3 · Navigation Compose · Room (SQLite) · Hilt · Coroutines/Flow · arquitetura MVVM + Repository.

| Item | Versão |
|---|---|
| Android Gradle Plugin | 9.4.1 |
| Gradle (wrapper) | 9.6.0 |
| Kotlin / Compose compiler | 2.4.10 |
| compileSdk / targetSdk | 37 |
| minSdk | 29 (Android 10) |
| JDK | 17 ou superior (o JBR do Android Studio funciona) |

## Estrutura do repositório

```
contas-android/          projeto Android (abra esta pasta no Android Studio)
├── app/
│   ├── src/main/        código do app (br.com.ares.contas)
│   ├── src/test/        testes unitários
│   ├── src/androidTest/ testes instrumentados (Room e Compose)
│   └── schemas/         schemas exportados do Room (necessários para migrações)
├── docs/                arquitetura, modelo de dados, regras de negócio, UX e testes
├── gradle/              catálogo de versões e wrapper
└── TODO.md              plano de trabalho por fases
template/                mockup visual do app
```

## Como rodar

1. Instale o [Android Studio](https://developer.android.com/studio) com o SDK Platform 37.
2. Clone o repositório e abra a pasta `contas-android` no Android Studio. O arquivo `local.properties` com o caminho do SDK é criado automaticamente.
3. Rode a configuração `app` em um emulador ou aparelho com Android 10 ou superior.

Pelo terminal, dentro de `contas-android`:

```sh
./gradlew assembleDebug               # gera app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest           # testes unitários
./gradlew connectedDebugAndroidTest   # testes instrumentados (precisa de emulador ou aparelho)
```

Para instalar e abrir o APK no emulador:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n br.com.ares.contas/.MainActivity
```

## Decisões importantes

- Valores em dinheiro são guardados em **centavos inteiros** (`Long`), nunca em ponto flutuante.
- Datas de vencimento e pagamento são **datas civis** (`epochDay`), sem conversão de fuso.
- O banco Room está na **versão 4**, com migrações explícitas e sem fallback destrutivo. Toda mudança de schema exige nova versão, migração e teste.
- Uma conta que já tem pagamentos não pode ser excluída nem ter o valor reduzido abaixo do total pago.

Mais detalhes em [ARCHITECTURE.md](contas-android/docs/ARCHITECTURE.md), [DATA_MODEL.md](contas-android/docs/DATA_MODEL.md), [BUSINESS_RULES.md](contas-android/docs/BUSINESS_RULES.md), [UX.md](contas-android/docs/UX.md) e [TESTING.md](contas-android/docs/TESTING.md).

## Status

As fases 0 a 6 do plano (fundação, contas, pagamentos, recorrências, visualização, notificações e backup) estão implementadas. Na última validação, os 11 testes unitários passaram e 12 de 13 testes instrumentados passaram; o teste `editingOneOffExpenseCanEnableInstallments` ainda falha ao localizar o texto "Contas" na navegação.

## Build de release

O repositório só gera o APK de depuração. Para publicar, crie uma chave de assinatura de release e configure-a **fora do repositório** (o `.gitignore` já bloqueia arquivos `.jks`, `.keystore` e `keystore.properties`).
