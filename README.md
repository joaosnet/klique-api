# OmniFlash (Kotlin Multiplatform)

App pessoal de estudo para concursos, para Android e Windows (Compose Multiplatform).
Reescrita do zero do OmniFlash antigo (Python/FastAPI + React), que está preservado na tag
[`legacy-python-react`](../../tree/legacy-python-react).

## O que faz hoje (v0.4)

| Aba | Função |
| --- | --- |
| 🏰 Base | Herói e nível, botão **JOGAR** (próxima fase da campanha), missões do dia tiradas do plano mínimo (abrem o baú), atalho para os erros a revisar e jornada até a prova. O plano completo fica no Obsidian |
| ⚔️ Jogar | Campanha: um mundo por matéria, fases de 5 questões por assunto com 1–3 estrelas, chefão do mundo (10 questões, vence com 60%). Sobrevivência com 3 vidas e recorde. Revisão espaçada das questões erradas. Rodada cronometrada do Gran |
| 🃏 Revisar | Cada questão errada do Gran vira um card com SM-2 (arraste ← errei / acertei →); combo de acertos; filtro por matéria; anotar erro à mão; editar causa e "regra de 1 linha"; excluir |
| 📈 Progresso | Heróis por matéria, patentes, medalhas, conquistas, causas dos erros, som, data da prova, sincronização e versão |

As questões do jogo vêm das notas de questões (callout `[!answer]`) da pasta de concursos, lidas
só para leitura ao abrir o app no PC (`OMNIFLASH_NOTES_DIR` ou `notes.dir` em
`~/.omniflash/config.properties`). O celular recebe as questões, respostas e partidas pela sincronização.

Jogo: XP, nível com título, sequência de dias 🔥 com escudo (a cada 7 dias de estudo, até 2),
missões do dia com baú (+30 XP), combo (+10 XP a cada 5 acertos seguidos), +10 XP por estrela nova,
+50 XP por chefão, jornada até a prova, um herói por matéria (perde XP só ao perder um chefão; o nível
geral nunca cai) e 20 conquistas. Sons curtos, desligáveis em Progresso → Jogo.

No Windows: janela escura de jogo com barra própria, menu lateral, painel do jogador em telas
largas e atalhos (Ctrl+1..4 trocam de aba; no jogo, A–E ou 1–5 respondem e Enter segue;
nos cards, Espaço vira, ← errei, → acertei).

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

## Instalar no Windows (sem instalador)

- **Pela release:** baixe `OmniFlash-<versão>-windows.zip`, extraia e abra `OmniFlash\OmniFlash.exe`.
- **Pelo código:** `pwsh scripts/install-desktop.ps1` compila, copia para
  `%LOCALAPPDATA%\Programs\OmniFlash` e cria o atalho na área de trabalho e no menu Iniciar.

Os dados ficam em `%USERPROFILE%\.omniflash` e continuam ao trocar de versão.

## Publicar uma versão

Suba `versionCode` e `versionName` em `androidApp/build.gradle.kts` (e `packageVersion` em
`desktopApp/build.gradle.kts`), faça commit e push, e rode
`pwsh scripts/release.ps1`. O script só publica se os testes passarem e o APK estiver assinado com a
chave local (`~/.omniflash/signing/signing.properties`, fora do git). Publica o APK e o zip do Windows.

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
