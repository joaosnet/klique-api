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

## 1. Flashcards
- [ ] Filtro por banca/concurso; importar `gran-historico.csv` com sessão e concurso
- [ ] Avaliar FSRS no lugar do SM-2 (mesma interface `Sm2.review`)

## 2. Sincronização
- [ ] Limpar registros excluídos muito antigos do arquivo de sync
- [ ] Mostrar a hora da última sincronização

## 3. Questões
- [ ] Perfis TCE-GO (FCC) e BACEN (FGV) quando os editais saírem
- [ ] Erro registrado na rodada vira card na hora

## 4. Plano
- [ ] Metas semanais e contagem regressiva das provas

## 5. Atualização do app
- [x] Chave de assinatura local (fora do git) e build de release assinado
- [x] Script de release (`scripts/release.ps1`): versão, tag, APK no GitHub Releases deste repo
- [x] No app: verificar a última release e oferecer baixar (Android pede um toque para instalar)
- [ ] MSI do Windows na release (`packageMsi`)
- [x] CI no GitHub Actions: testes + build (desktop e APK debug) a cada push

## 6. Progresso e gamificação
- [ ] Gráfico de acertos por dia e por matéria
- [ ] Conquistas (primeira semana 🔥, 100 cards dominados…)
- [ ] Tela de abertura

## Depois
- [ ] Web (Compose/Wasm), só se sair barato
- [ ] Notas do caderno (StudyVault) virando cards
