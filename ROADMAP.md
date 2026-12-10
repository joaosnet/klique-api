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

## 1. Flashcards completos
- [ ] Editar a "regra de 1 linha" e a causa do erro direto no card
- [ ] Filtro por matéria/banca/concurso na revisão
- [ ] Erros de simulados (além do Gran): importar `gran-historico.csv` com sessão e concurso; formulário rápido de erro manual
- [ ] Avaliar FSRS no lugar do SM-2 (mesma interface `Sm2.review`)
- [ ] Mostrar estado vazio só depois de o banco carregar (hoje pisca "Importe o CSV" por um instante)

## 2. Sincronização pelo Google Drive (local-first)
- [ ] Exportar alterações para `OmniFlash-sync/<aparelho>.jsonl` (cards e revisões com `updated_at`)
- [ ] Mesclar arquivos dos outros aparelhos: último que grava vence por registro
- [ ] Desktop: pasta do Drive espelhada no PC. Android: pasta escolhida pelo seletor (SAF) com permissão persistente
- [ ] Testes de mesclagem (conflito, exclusão, reaplicar o mesmo arquivo)

## 3. Questões cronometradas de verdade
- [ ] Salvar rodadas (matéria, banca, acertos, tempo por questão, causa do erro) no banco
- [ ] Perfis de prova: SEFAZ-AL (Cebraspe, C/E), TCE-GO (FCC), BACEN (FGV)
- [ ] Erro registrado na rodada vira card na hora

## 4. Plano do dia a partir das notas
- [ ] Ler o plano diário das notas do Obsidian (somente leitura) e montar mínimo/cheio
- [ ] Salvar o que foi feito por dia (conta para a sequência 🔥)
- [ ] Metas semanais e contagem regressiva das provas

## 5. Atualização do app
- [x] Chave de assinatura local (fora do git) e build de release assinado
- [x] Script de release (`scripts/release.ps1`): versão, tag, APK no GitHub Releases deste repo
- [ ] MSI do Windows na release (`packageMsi`)
- [ ] No app: verificar a última release e oferecer baixar/instalar (Android pede um toque)
- [ ] CI no GitHub Actions: testes + build a cada push

## 6. Progresso e gamificação
- [ ] Gráfico de acertos por dia e por matéria
- [ ] Conquistas (primeira semana 🔥, 100 cards dominados…)
- [ ] Ícone do app e tela de abertura

## Depois
- [ ] Web (Compose/Wasm), só se sair barato
- [ ] Notas do caderno (StudyVault) virando cards
