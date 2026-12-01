# COREMAX — Android Performance Engine

Versão atual: **0.1.0-etapa1 (Fundação)**

## O que esta etapa entrega

| Item | Estado |
|---|---|
| Projeto multi-módulo (Kotlin, Compose, Material 3) | ✅ |
| Identidade visual: tema escuro grafite com acentos em ciano | ✅ |
| Navegação type-safe entre as 9 telas do brief | ✅ |
| Banco Room com o **journal de alterações** (estado original, desejado, observado e status) | ✅ |
| Dashboard com dados reais de `android.os.Build` e contagem real do histórico | ✅ |
| Histórico lendo o banco (vazio, porque nada é alterado nesta etapa) | ✅ |
| Demais telas: painel "Etapa N · em desenvolvimento", sem nenhuma ação simulada | ✅ |

**Nesta versão, nenhuma configuração do sistema é alterada.** O app não declara nenhuma permissão.

## Requisitos

- Android Studio Quail (2026.1) ou mais recente, compatível com AGP 9.2
- JDK 17 ou superior (o JDK embutido no Android Studio serve)
- Android SDK Platform 37 (o Android Studio oferece a instalação no primeiro sync)

## Versões

| Componente | Versão |
|---|---|
| Android Gradle Plugin | 9.2.0 (Kotlin embutido) |
| Kotlin | 2.3.21 |
| KSP | 2.3.12 |
| Gradle | 9.5.0 |
| Compose BOM | 2026.08.00 |
| Room | 2.8.5 |
| Navigation Compose | 2.9.8 |
| compileSdk / targetSdk / minSdk | 37 / 36 / 31 |

Todas as versões ficam em `gradle/libs.versions.toml`.

## Como compilar e instalar no POCO F7

1. Abra a pasta `coremax` no Android Studio (**File › Open**) e aguarde o *Gradle Sync*.
2. No POCO F7, ative as **Opções do desenvolvedor**: *Configurações › Sobre o telefone* e toque 7 vezes em **Versão do SO**.
3. Em *Configurações adicionais › Opções do desenvolvedor*, ative:
   - **Depuração USB**
   - **Instalar via USB** (o HyperOS pode exigir conta Mi conectada e chip no aparelho)
4. Conecte o cabo, autorize o computador no aparelho e clique em **Run ▶** no Android Studio.

Para gerar só o APK: **Build › Build APK(s)**, ou no terminal:

```
./gradlew :app:assembleDebug
```

O APK fica em `app/build/outputs/apk/debug/app-debug.apk`.

## Estrutura

```
app/                  Activity, navegação, injeção de dependências manual
core/model            Modelos e enums do domínio (perfis, risco, reversibilidade, status)
core/designsystem     Tema e componentes (TechPanel, MetricRow, StatusChip, StagePlaceholder)
core/database         Room: journal de alterações (write-ahead) e ChangeJournal
feature/*             Uma tela por módulo: dashboard, diagnostics, optimizer, cpumemory,
                      gaming, apps, profiles, history, settings
```

Módulos previstos para as próximas etapas: `core:device` (Etapa 2), `core:privileged` (Etapa 4, Shizuku), `engine:catalog` e `engine:executor` (Etapa 5), `engine:benchmark` (Etapa 7) e `vendor:*` (adaptadores por fabricante).

## Regras do journal (usadas a partir da Etapa 5)

1. O estado original é gravado com status `PENDING` **antes** de qualquer execução.
2. Depois de executar, o valor é relido no sistema: `VERIFIED` ou `FAILED`.
3. Uma chave que não existia antes é registrada com `originalExisted = false`. Na restauração, ela é **removida**, não preenchida com um "valor padrão".
4. Status ou reversibilidade desconhecidos são lidos como `FAILED` e `NONE`, nunca como sucesso ou como restaurável.

## Testes

```
./gradlew :core:database:testDebugUnitTest
```
