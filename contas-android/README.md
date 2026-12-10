# Contas a Pagar — Android

Aplicativo Android nativo offline para organização pessoal de contas a pagar. Inclui cadastro de despesas/categorias, pagamentos parciais e totais, recorrências, dashboard, calendário, relatórios, lembretes locais, backup JSON com restauração e exportação CSV; usa Compose, Room e Hilt.

## Ambiente
Consulte [OPERATIONS.md](docs/OPERATIONS.md) para o diagnóstico, versões efetivamente instaladas e comandos de reprodução. O estado desta fase está registrado em `TODO.md`.

## Build, teste e execução
Com JDK/SDK disponíveis e dentro do diretório do projeto:

```sh
export JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home'
export ANDROID_HOME="$HOME/Library/Android/sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
export GRADLE_USER_HOME="$PWD/.gradle-home"
./gradlew testDebugUnitTest connectedDebugAndroidTest assembleDebug
```

Para abrir no AVD ARM64, execute `emulator -avd Medium_Phone_API_37.0 -no-snapshot -no-audio -gpu auto`. Em outro terminal, instale e inicie:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n br.com.ares.contas/.MainActivity
```

O APK debug, assinado para instalação direta, é gerado em `app/build/outputs/apk/debug/app-debug.apk`. Backup e relatório CSV ficam em Configurações e usam o seletor de documentos do Android. Veja [ARCHITECTURE.md](docs/ARCHITECTURE.md), [DATA_MODEL.md](docs/DATA_MODEL.md), [UX.md](docs/UX.md) e [TESTING.md](docs/TESTING.md). A distribuição de release exige configurar uma chave de assinatura.
