# Arquitetura

Decisões tomadas por João em 09/12/2026.

## 1. Dados: local-first + Google Drive

- Cada aparelho guarda tudo num banco SQLite local (SQLDelight) e funciona offline.
- Sincronização por uma pasta do Google Drive dedicada ao app (ex.: `Meu Drive/OmniFlash-sync`).
  Sem servidor próprio, sem Firebase/Supabase, sem custo.
- Conflitos: **último que grava vence, por registro**. Toda tabela tem `updated_at` (epoch ms) e
  `deleted` (exclusão lógica), para que a mesclagem não ressuscite registros apagados.
- Fontes de conteúdo (Gran CSV, notas do Obsidian) são **somente leitura**: o app nunca escreve nelas.
- Formato: um único `omniflash-sync.json` (cards, revisões, dias do plano, metas marcadas, rodadas).
  Cada aparelho lê o arquivo, aplica o que for mais novo (`Lww.newerRemote`), une o histórico de
  revisões e grava de volta o retrato mesclado. Um arquivo só porque o Android, pelo seletor do
  sistema, consegue guardar permissão para um arquivo do Drive, mas não para listar uma pasta.
- Banco versionado por migrações do SQLDelight (`1.sqm` → versão 2: plano, metas e rodadas).

## 2. Módulos por função (Clean Architecture)

```mermaid
graph TD
    androidApp --> shared
    desktopApp --> shared
    shared --> featureCards[feature:cards]
    shared --> featureQuestoes[feature:questoes]
    shared --> featurePlano[feature:plano]
    shared --> featureProgresso[feature:progresso]
    featureCards --> data[core:data]
    featureCards --> ds[core:designsystem]
    featureQuestoes --> data
    featurePlano --> data
    featureProgresso --> data
    data --> domain[core:domain]
    ds --> domain
```

| Módulo | Conteúdo | Depende de UI? |
| --- | --- | --- |
| `core:domain` | Modelos, leitor do CSV do Gran, SM-2, ritmo de prova, XP/sequência | Não (Kotlin puro + kotlinx-datetime) |
| `core:data` | Banco SQLDelight, `OmniRepository`, sincronização, plano, rodadas, verificação de versão | Não |
| `core:designsystem` | Tema claro/escuro, XP/🔥, barras, card de arrastar | Sim |
| `feature:*` | Uma tela por aba | Sim |
| `shared` | Raiz do app e barra de navegação com 4 abas | Sim |
| `androidApp` / `desktopApp` | Cascas: criam o banco e a fonte de CSV da plataforma | Sim |

Alvos KMP: `android` (plugin `com.android.kotlin.multiplatform.library`) e `jvm("desktop")`.
Web fica para depois, só se sair barato.

Regras com teste obrigatório: SRS, importação do CSV, cronômetro, gamificação e repositório.

## 3. Design: gamificado

XP por revisão (acerto +10, erro +4: aparecer já conta), nível a cada 100 XP, sequência de dias 🔥,
barras de progresso por matéria e cards de arrastar (← errei / acertei →). Objetivo: facilitar o
começo nos dias de pouca energia. Tema claro e escuro seguem o sistema.

Camada de jogo (`core/domain/game/Game.kt`, calculada a partir dos dados, sem tabela própria):
missões do dia e baú, combo, escudo da sequência, títulos, jornada até a prova (`exam.date`),
chefões nas rodadas de 20+ questões (vence com ≥ 60%), heróis por matéria (150 XP por nível; chefão
perdido tira 40 XP só do herói), patentes, medalhas e conquistas. Sons sintetizados em código
(`Sfx.kt`), sem arquivos de áudio; `local.sound` desliga e não sincroniza.

## 4. Navegação

4 abas: **Hoje** · **Revisar** · **Questões** · **Progresso**. Barra inferior em telas estreitas;
menu lateral em telas largas (≥ 840 dp) e painel do jogador a partir de 1080 dp. No Windows a
janela não tem moldura do sistema: barra de título própria (`GameWindow.kt`), atalhos de teclado e
tamanho/posição salvos em `~/.omniflash/window.properties`.

## 5. Atualização

- **Conteúdo:** desktop lê `gran-*.csv` e a nota do plano ao abrir; Android relê os CSVs já
  escolhidos no seletor (permissão guardada) e recebe o plano pela sincronização. Reimportar é
  idempotente, preserva o progresso do SRS e não ressuscita cards excluídos.
- **App:** releases no GitHub; o app consulta a última release ao abrir e mostra um aviso com
  botão para baixar (no Android, instalar pede um toque do usuário). APK assinado com chave local
  fora do git.
- **Código:** rodadas autônomas 2x por dia; só publica se compilar e os testes passarem.

## Versões

Kotlin 2.5.0 · Compose Multiplatform 1.13.0 · AGP 9.5.3 · Gradle 9.9.3 · SQLDelight 2.4.1 ·
compileSdk 37.1 · targetSdk 36 · minSdk 26.
