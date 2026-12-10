# Operação e ambiente

## Diagnóstico inicial (2026-10-12)
- MacBook Pro 14,3 / Mac14,9, Apple M2 Pro, 10 núcleos, ARM64, 16 GB.
- macOS 26.6.2 (25G83); 83 GiB livres no volume de dados de 460 GiB.
- Git 2.54.0 (Apple Git); Homebrew em `/opt/homebrew`.
- JDK de sistema e SDK Android não estavam configurados; Android Studio 2026.2.1.8 (Rabbit 1) foi instalado/registrado pelo Homebrew.
- Android Studio inclui JBR 25.0.3 ARM64, disponível em `/Applications/Android Studio.app/Contents/jbr/Contents/Home`; o build mínimo foi validado com esse runtime. JDK 17 dedicado não foi instalado: o instalador Temurin exigia senha administrativa interativa e a fórmula Homebrew encontrou conflito de link em `/opt/homebrew/opt/freetype`.
- Projeto original não era repositório Git.

## Ambiente instalado e validado
Android Studio foi instalado via Homebrew. O Setup Wizard instalou SDK Platform 37.0, Build Tools 36.0.0, Platform Tools 37.0.1, Emulator 37.2.12 e imagem Google Play ARM64 API 37 (Android 17), além de Sources. O usuário autorizou aceitar os contratos Android SDK em 2026-10-12. O compartilhamento de dados do Android Studio foi recusado no primeiro início.

O SDK está em `/Users/ares/Library/Android/sdk`. O SDK Manager também instalou Android SDK Command-line Tools 23.0; `sdkmanager` agora redireciona para o comando `android` e avisa que está depreciado. O AVD `Medium_Phone_API_37.0` usa imagem `arm64-v8a`, resolução 1080×2400 e foi usado para instalar e abrir o APK. Na inicialização, o emulador aumentou a memória de 2048 para 4096 MB e usou renderização GLES por software. O primeiro boot foi lento e mostrou um aviso transitório de falta de resposta do System UI; após aguardar, o sistema recuperou e o app abriu normalmente. Execute apenas um emulador por vez neste Mac.

O projeto usa AGP 9.4.1, Gradle Wrapper 9.6.0, Kotlin/Compose plugin 2.4.10, Compose BOM 2026.09.00, Navigation 2.10.2, Room 2.8.5, Hilt 2.60.1 com KSP 2.3.9, compile/target SDK 37 e min SDK 29. Na validação da Fase 3, `testDebugUnitTest`, `assembleDebug` e `connectedDebugAndroidTest` concluíram com sucesso: 7 testes unitários, 4 testes Room e 1 teste Compose de pagamento parcial. O APK de depuração foi atualizado.

A instalação do cask `temurin@17` falhou porque o instalador do pacote pede senha administrativa em terminal interativo. Tentativa via fórmula Homebrew encontrou conflito de link numa pasta preexistente `/opt/homebrew/opt/freetype` e não instalou OpenJDK 17. Nenhuma tentativa de forçar ou substituir esse link foi feita. O JBR 25 do Studio será usado inicialmente, condicionado ao build de validação.

O Homebrew executou limpeza automática de caches durante a operação, removendo caches antigos (incluindo um arquivo de cache do Codex) e atualizando dependências. O workspace não foi apagado.

## Referências oficiais consultadas
- Android Studio: https://developer.android.com/studio/install
- Download oficial (inclui pacote ARM para Mac): https://developer.android.com/studio
- Compatibilidade AGP/Gradle: https://developer.android.com/build/releases/about-agp
- AGP 9.4 informa Gradle 9.6.0 e JDK 17: https://developer.android.com/build/releases/agp-9-4-0-release-notes
- Configuração do Compose e versões usadas: https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler
- Room 2.8.5: https://developer.android.com/jetpack/androidx/releases/room
- Navigation 2.10.2: https://developer.android.com/jetpack/androidx/releases/navigation
- Testes instrumentados Compose: https://developer.android.com/develop/ui/compose/testing
- Hilt e KSP: https://dagger.dev/hilt/gradle-setup e https://dagger.dev/dev-guide/ksp.html

## Comandos de reprodução
No terminal, dentro da raiz `contas-android`:

```sh
export JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home'
export ANDROID_HOME="$HOME/Library/Android/sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
export GRADLE_USER_HOME="$PWD/.gradle-home"
./gradlew --no-daemon testDebugUnitTest connectedDebugAndroidTest assembleDebug
emulator -avd Medium_Phone_API_37.0 -no-snapshot -no-audio -gpu auto
```

Em outro terminal, instalar e abrir o app:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n br.com.ares.contas/.MainActivity
```

O emulador pode levar alguns minutos no primeiro boot. No ambiente sandbox, iniciar o daemon do ADB/emulador pode exigir permissão de acesso ao socket local; essa configuração foi validada nesta máquina. O projeto permanece local. A Fase 6 foi concluída: backup JSON versionado e restauração ficam em Início → Configurações → Backup e exportação; CSV também é exportado pelo seletor de documentos nativo. O APK debug foi compilado, instalado e aberto no emulador; está em `app/build/outputs/apk/debug/app-debug.apk`. Para distribuição em loja, configure uma chave de assinatura de release fora do repositório. Notificações locais usam alarmes inexactos e exigem permissão de notificação no Android 13 ou superior.
