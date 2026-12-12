# Roadmap

Ordem de prioridade: a) flashcards dos erros, b) questões cronometradas, c) plano do dia.
Cada etapa só é publicada se compilar e os testes passarem.

## ✅ v0.1: esqueleto (10/12/2026)
- [x] Projeto KMP com módulos por função, Android + Windows
- [x] Leitor do CSV do Gran (pelo cabeçalho, UTC → Belém, colunas extras do histórico)
- [x] Questões erradas viram cards; reimportar não duplica nem perde progresso
- [x] Banco local SQLDelight com `updated_at`/`deleted` para sincronizar depois
- [x] SM-2 com card de arrastar, XP, nível e sequência 🔥
- [x] Cronômetro de rodada no ritmo da ALEPA
- [x] Plano mínimo/cheio com metas (em memória)
- [x] Progresso por matéria e por causa do erro

## ✅ v0.2: app completo para o dia a dia (10/12/2026)
- [x] Editar causa e "regra de 1 linha" no card; excluir card (sem voltar na reimportação)
- [x] Filtro por matéria na revisão; anotar erro manual (simulados, livros)
- [x] Sem "pisca" de estado vazio ao abrir
- [x] Sincronização pelo Google Drive: um arquivo `omniflash-sync.json`, último que grava vence por registro
- [x] Desktop: pasta do Drive configurada; Android: arquivo escolhido pelo seletor com permissão guardada
- [x] Testes de mesclagem (convergência, edição concorrente, metas e revisões, reaplicar)
- [x] Rodadas salvas no banco; perfis ALEPA (CETAP) e SEFAZ-AL (Cebraspe, erro anula acerto)
- [x] Plano do dia lido da nota (somente leitura), metas salvas por dia e contando para XP e 🔥
- [x] Aviso de versão nova (GitHub Releases) com botão para baixar
- [x] Android relê sozinho os CSVs já escolhidos; ícone do app

## ✅ v0.3: virou jogo + janela de jogo no Windows (10/12/2026)
- [x] Missões do dia com baú, combo de acertos, escudo da sequência, títulos por nível
- [x] Jornada até a prova (data editável), chefões nas rodadas de 20+ questões, medalhas
- [x] Herói por matéria com patente; perder chefão tira XP só do herói
- [x] 15 conquistas, confete e sons curtos desligáveis
- [x] Windows: janela de jogo escura com barra própria, menu lateral com ícones desenhados,
  painel do jogador, tela de abertura, atalhos de teclado, posição da janela lembrada
- [x] Ícone do app no Windows; pasta portátil em zip na release; atalho na área de trabalho
  (`scripts/install-desktop.ps1`), sem instalador

## ✅ v0.4.2: foco na banca (10/12/2026)
- [x] Revisar: filtro por banca/concurso (salvo e sincronizado) combinado com o de matéria, com cards para hoje em cada opção
- [x] Histórico sem banca usa o concurso (ex.: simulados) para o filtro

## ✅ v0.5.0: revisão final antes da prova (11/12/2026)
- [x] Revisar: botão ⚡ Revisão final na semana da prova (ou 🔁 Adiantar quando acabam os cards do dia) passa por todos os erros do filtro, do mais fraco ao mais firme
- [x] Acertar um card antes da hora não infla a agenda do SM-2; errar volta para amanhã; card revisado hoje sai da fila

## ✅ v0.5.1: erros da rodada viram cards (12/12/2026)
- [x] Fim da rodada cronometrada: botão 📝 Anotar erro 1 de N, com matéria e banca já preenchidas (a banca usa o nome que já está nos cards, ex.: CETAP → nome completo do Gran)
- [x] Cada erro anotado entra na revisão de hoje; diálogo Anotar erro compartilhado entre Revisar e Questões

## 1. Flashcards
- [ ] Guardar a sessão do simulado no card (hoje só o concurso entra, no lugar da banca)
- [ ] Avaliar FSRS no lugar do SM-2 (mesma interface `Sm2.review`)

## 2. Sincronização
- [ ] Limpar registros excluídos muito antigos do arquivo de sync
- [ ] Mostrar a hora da última sincronização

## 3. Questões
- [ ] Perfis TCE-GO (FCC) e BACEN (FGV) quando os editais saírem
- [x] Erro registrado na rodada vira card na hora (v0.5.1)

## 4. Plano
- [ ] Metas semanais

## 5. Atualização do app
- [x] Chave de assinatura local (fora do git) e build de release assinado
- [x] Script de release (`scripts/release.ps1`): versão, tag, APK no GitHub Releases deste repo
- [x] No app: verificar a última release e oferecer baixar (Android pede um toque para instalar)
- [x] Windows na release: zip portátil (sem instalador, por escolha)
- [x] CI no GitHub Actions: testes + build (desktop e APK debug) a cada push

## 6. Progresso e gamificação
- [ ] Gráfico de acertos por dia e por matéria
- [x] Atualizar o app do Windows sozinho (v0.4.3: botão Atualizar troca os arquivos e reabre)

## Depois
- [ ] Web (Compose/Wasm), só se sair barato
- [ ] Notas do caderno (StudyVault) virando cards
