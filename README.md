# OmniFlash (Kotlin Multiplatform)

App pessoal de estudo para concursos, para Android e Windows (Compose Multiplatform).
Reescrita do zero do OmniFlash antigo (Python/FastAPI + React), que está preservado na tag
[`legacy-python-react`](../../tree/legacy-python-react).

## O que faz hoje (v0.2)

| Aba | Função |
| --- | --- |
| ☀️ Hoje | Plano do dia lido da nota do plano diário (mínimo ~2 h ou cheio 5–6 h), metas marcáveis e prévia de amanhã |
| 🃏 Revisar | Cada questão errada do Gran vira um card com SM-2 (arraste ← errei / acertei →); filtro por matéria; anotar erro à mão; editar causa e "regra de 1 linha"; excluir |
| ⏱️ Questões | Rodada cronometrada no ritmo da prova (ALEPA/CETAP e SEFAZ-AL/Cebraspe, onde um erro anula um acerto); rodadas ficam salvas |
| 📈 Progresso | Domínio por matéria, causas dos erros, sincronização e versão do app |

Gamificação: XP (revisões, metas do plano e questões das rodadas), nível, sequência de dias 🔥.
Tema claro e escuro. Aviso de versão nova no topo, com botão para baixar.

## Sincronizar celular e PC (Google Drive)

Os dois aparelhos leem e gravam um único arquivo, `omniflash-sync.json`, numa pasta do Drive só do
app (ex.: `Meu Drive/OmniFlash-sync`). Em conflito, vale a alteração mais recente de cada registro.

1. **PC:** em `~/.omniflash/config.properties`, aponte `sync.dir` para a pasta (veja abaixo). Ao abrir,
   o app cria o arquivo; ele sincroniza ao abrir, 20 s depois de cada mudança e ao fechar.
2. **Celular:** aba **Progresso** → **Escolher arquivo** → Google Drive → `OmniFlash-sync` →
   `omniflash-sync.json`. Depois disso, sincroniza sozinho (ao abrir, após mudanças e ao sair).

O plano do dia chega ao celular por esse arquivo: o PC lê a nota e o celular recebe os dias.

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

No desktop, configure fora do git em `~/.omniflash/config.properties`:

```properties
gran.dir=C:/caminho/para/a/pasta/do/Gran        # CSVs gran-*.csv, lidos ao abrir (só leitura)
sync.dir=C:/caminho/para/Meu Drive/OmniFlash-sync
plan.note=C:/caminho/para/Plano_Diario.md       # nota do plano diário (só leitura)
```

(ou as variáveis `OMNIFLASH_GRAN_DIR`, `OMNIFLASH_SYNC_DIR` e `OMNIFLASH_PLAN_NOTE`). No Android, use
**Importar CSV do Gran** e escolha os arquivos no Google Drive: o app guarda a permissão e relê esses
arquivos sozinho a cada abertura.

A nota do plano usa uma tabela com uma linha por dia:
`| **Qui 10/12** | metas do mínimo | metas do cheio |`, metas separadas por ` · ` ou `<br>`.

## Privacidade

Este repositório é público. **Nenhum dado de estudo** (CSV, notas, banco) entra nele: os dados ficam
no aparelho e na pasta de sincronização do Google Drive. `*.csv`, `*.db`, chaves e `.env` estão no
`.gitignore`. Os testes usam só dados fictícios.

Veja [ARCHITECTURE.md](ARCHITECTURE.md) e [ROADMAP.md](ROADMAP.md).
