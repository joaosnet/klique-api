# OmniFlash (Kotlin Multiplatform)

App pessoal de estudo para concursos, para Android e Windows (Compose Multiplatform).
Reescrita do zero do OmniFlash antigo (Python/FastAPI + React), que está preservado na tag
[`legacy-python-react`](../../tree/legacy-python-react).

## O que faz hoje (v0.1)

| Aba | Função |
| --- | --- |
| ☀️ Hoje | Plano mínimo (~2 h) ou cheio (5–6 h) com metas marcáveis |
| 🃏 Revisar | Importa o CSV do Gran; cada questão errada vira um card revisado com SM-2 (arraste ← errei / acertei →) |
| ⏱️ Questões | Cronômetro de rodada no ritmo da prova (ex.: ALEPA, 50 questões em 3 h = 3:36 por questão) |
| 📈 Progresso | Domínio por matéria e causas de erro mais comuns |

Gamificação: XP, nível, sequência de dias 🔥. Tema claro e escuro.

## Instalar no celular

1. No celular, abra as [Releases](../../releases/latest) e baixe `OmniFlash-<versão>.apk`.
2. Toque no arquivo baixado. Na primeira vez, o Android pede para permitir instalar apps dessa
   origem (navegador ou app de arquivos): permita e volte.
3. Versões novas instalam por cima da antiga sem perder os dados (mesma chave de assinatura).

## Publicar uma versão

Suba `versionCode` e `versionName` em `androidApp/build.gradle.kts`, faça commit e push, e rode
`pwsh scripts/release.ps1`. O script só publica se os testes passarem e o APK estiver assinado com a
chave local (`~/.omniflash/signing/signing.properties`, fora do git).

## Rodar

Requisitos: JDK 21+ e Android SDK com a plataforma `android-37.1`.

```bash
./gradlew :desktopApp:run                 # Windows / desktop
./gradlew :androidApp:assembleDebug       # APK em androidApp/build/outputs/apk/debug/
./gradlew :core:domain:desktopTest :core:data:desktopTest   # testes das regras e do banco
```

No desktop, a pasta dos CSVs do Gran é lida sozinha ao abrir. Configure fora do git em
`~/.omniflash/config.properties`:

```properties
gran.dir=C:/caminho/para/a/pasta/do/Gran
```

(ou a variável de ambiente `OMNIFLASH_GRAN_DIR`). No Android, use **Importar CSV do Gran** e escolha o
arquivo no Google Drive.

## Privacidade

Este repositório é público. **Nenhum dado de estudo** (CSV, notas, banco) entra nele: os dados ficam
no aparelho e na pasta de sincronização do Google Drive. `*.csv`, `*.db`, chaves e `.env` estão no
`.gitignore`. Os testes usam só dados fictícios.

Veja [ARCHITECTURE.md](ARCHITECTURE.md) e [ROADMAP.md](ROADMAP.md).
