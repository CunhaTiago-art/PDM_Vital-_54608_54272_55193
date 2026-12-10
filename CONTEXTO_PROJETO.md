# Contexto do Projeto — Vital+ (PDM · UBI)

> **Última atualização:** 10/12/2026  
> **Objetivo deste ficheiro:** Permitir retomar o trabalho imediatamente (no Antigravity, Google Gemini ou com o resto do grupo) com todo o estado real do projeto.

---

## 1. Resumo e Arquitetura
- **Projeto:** **Vital+** — Miniprojeto de PDM (UBI), *Desafio Societal 1: Autonomia, Saúde e Segurança na Palma da Mão*.
- **Repositório:** `CunhaTiago-art/PDM_Vital-_54608_54272_55193` (branch principal `master`).
- **Linguagem / Stack:** **Java 11**, Android XML + Material 3 (`Theme.Material3.DayNight.NoActionBar`), `minSdk = 29`, `compileSdk = 37`, `targetSdk = 37`, Room `2.6.1` (**versão 5 da BD**, sem `fallbackToDestructiveMigration`), LiveData/ViewModel, Firebase BoM `33.7.0` (`firebase-auth` anónimo + `firebase-firestore`).
- **Package:** `pt.ubi.di.pdm.vital`
- **Regra de ouro (MVVM):** `Activity → ViewModel → VitalRepository → Room (7 DAOs) / Firestore`. Nunca aceder ao Room ou Firebase diretamente numa `Activity`.
- **Migrações Room (`AppDatabase` v5):**
  - `MIGRATION_1_2`: colunas `uidRemoto`, `idRemoto`, `sincronizado`.
  - `MIGRATION_2_3`: `quantidadePorToma` de `INTEGER` para `REAL` (quartos de comprimido).
  - `MIGRATION_3_4`: papel `MEDICO` migrado para `TERAPEUTA` (*Terapeuta ocupacional*).
  - `MIGRATION_4_5`: coluna `descricao` em `membros` (breve descrição no cartão de identificação).
- **Privacidade RGPD (*offline-first*):**
  - **Só no telemóvel (Room + `filesDir/fotos/`):** medicamentos, horários, tomas, métricas de saúde, consultas, notas e fotos. A BD clínica (`vital.db`, `-wal`, `-shm`, `-journal`) está excluída do backup automático na nuvem em `res/xml/data_extraction_rules.xml` e `res/xml/backup_rules.xml`.
  - **Telemóvel + Firestore:** comunicação familiar e metadados não clínicos de identificação/grupo (`/familias/{codigo}/mensagens|duvidas|respostas|perfil/info|removidos/{uid}`).

---

## 2. Utilitários e Infraestrutura Ativos
- `util/EnquadramentoEcra.java` — *Edge-to-edge* + `WindowInsets` (`systemBars | displayCutout | ime`) nas 14 Activities (`aplicar` para fundo claro; `aplicarFundoEscuro` para `AlertaAlarmeActivity`).
- `util/SeletorHoraDialog.java` — Seletor de hora em duas rodas contínuas (`NumberPicker` `00–23` e `00–59`), usado em `AdicionarRemedioActivity` e `MarcarConsultaActivity`.
- `util/FotosUtil.java` + `res/xml/file_paths.xml` + `FileProvider` (sem permissão `CAMERA`) — Gestão local de fotos (Câmara e Galeria), comprimidas em JPEG máx. `800px` em `filesDir/fotos/`.
- `util/Doses.java` — Formatação legível de quantidades fracionadas (*"Meio comprimido"*, *"1 comprimido e ¼"*, etc.) fora da camada de UI.
- `util/DataUtil.java`, `util/DiasSemana.java`, `util/Chamadas.java` (`ACTION_DIAL` para nunca ligar sozinho).
- `alarmes/` — `AgendadorAlarmes`, `AlarmeReceiver`, `LembreteConsultaReceiver`, `ArranqueReceiver`, `AcaoTomaReceiver`, `NotificacoesToma`, `NotificacoesConsulta` e **`NotificacoesChat`** (canal dedicado `mensagens_chat`).
- `VitalApp.java` — Regista os 3 canais de notificação, liga o agendador e o sincronizador (`enviarPendentes`, `publicarPerfilFamilia`, `publicarRemocaoMembro`), fornece o repositório partilhado (`obterRepositorio`), liberta a cache de fotos em `onTrimMemory`/`onLowMemory` e pausa escutas + rede do Firestore (`disableNetwork`/`enableNetwork`) em segundo plano para poupar bateria.
- **Otimizações de bateria e desempenho:**
  - `AgendadorAlarmes` cancela alarmes quando as notificações estão desativadas na app (zero despertares em Doze) e deduplica agendamentos idênticos.
  - `AlarmeReceiver` só chama `GeradorDeTomas` quando faltam menos de 3 dias de tomas geradas; `GeradorDeTomas` usa 1 única consulta SQL (`listarEntre`) em vez de queries N+1.
  - `SincronizacaoFirebase` desliga a rede do Firestore em segundo plano e agrupa alterações de snapshots num único lote na thread de BD.
  - `FotosUtil` usa `LruCache` em memória (máx. 4 MB) invalidado ao apagar/trocar fotos; `DuvidasActivity` aplica *debounce* de 250 ms na pesquisa SQL; `ChatAdapter` evita `notifyDataSetChanged()` redundante; todos os 9 ViewModels reutilizam o `VitalRepository` partilhado.

---

## 3. Estado das Funcionalidades e Alterações Implementadas

### Enquadramento, Estabilidade e Preservação de Estado
- Todos os 14 layouts XML enquadrados para qualquer tamanho de ecrã, *notch*, barra de navegação, teclado (`adjustResize`) e letras grandes.
- Estado dos formulários e caminhos temporários de foto preservados ao rodar o ecrã (`onSaveInstanceState`) em `AdicionarRemedioActivity`, `MarcarConsultaActivity`, `EntradaActivity`, `ComunidadeActivity` e `EmergenciaActivity`.
- Todos os bugs críticos anteriores resolvidos (duplicação de tomas ao editar/adiar, perda de campos, perda de alarmes por milissegundos, `USE_FULL_SCREEN_INTENT` no Android 14+, tomas futuras no Historial, medicamentos suspensos no Dashboard, `UID_REMOTO` na troca de perfil e proteção de `UNIQUE` no `uidRemoto`).

### Login e Modos Idoso vs. Cuidador
- **Entrada (`EntradaActivity`, `activity_entrada.xml`):**
  - Se já existir sessão guardada (e não vier de *Trocar de perfil*), salta direto para `MainActivity`.
  - Cartão de acesso rápido **"Perfis guardados"** apresenta ambos os perfis (**Idoso** e **Cuidador**) com os nomes mais recentes (Room + `SessionManager`) e o **código da família**.
  - Ao escolher **Idoso** ou **Cuidador** no formulário, pré-preenche automaticamente o respetivo nome atualizado e o código da família. No Modo Idoso os campos começam ocultos (1 toque em `ENTRAR`).
- **Dashboard (`MainActivity`, `activity_main.xml`, `DashboardViewModel`):**
  - Barra de topo atualiza automaticamente quando os nomes do Idoso/Cuidador mudam; ícone discreto abre `DefinicoesActivity`.
  - **Modo Idoso:** botão direto `✓  JÁ TOMEI` e `SOS` (toque curto abre Emergência; toque longo liga ao contacto principal).
  - **Modo Cuidador:** tema `vital_navy`, etiqueta `PRÓXIMA TOMA DO UTENTE`, confirmação ao registar toma, botão `SOS` substituído por `Contactos`. **Removidos** os 3 atalhos rápidos (`Historial`, `Consultas`, `Chat`) do ecrã principal.
  - **Badge do Chat no botão Comunidade:** indicador vermelho (`tvBadgeComunidade`, ex.: `1 nova` / `3 novas`) sempre que existem mensagens por ler de outros participantes.

### Definições e Controlo de Alertas
- **Definições (`DefinicoesActivity`, `activity_definicoes.xml`):**
  - Permite **ativar e desativar diretamente na app** (1 toque, guardado em `SessionManager`) tanto as **Notificações** como o **Alarme no ecrã bloqueado**, funcionando em todas as versões do Android (10–15+).
  - Botão verde (*Ativar*) quando desligado e botão branco com contorno vermelho (*Desativar*) quando ligado. Se faltar permissão no Android ao ativar, abre automaticamente o ecrã de definições do sistema correspondente.
  - Nota informativa no cartão de ecrã bloqueado quando as notificações estão desativadas.
  - Preferências respeitadas em `NotificacoesToma`, `NotificacoesConsulta`, `NotificacoesChat` e `MainActivity`.

### Comunidade, Historial, Consultas, Chat, Ajuda e Contactos
- **Comunidade (`ComunidadeActivity`, `activity_comunidade.xml`, `ComunidadeViewModel`):**
  - **Cartão de identificação dinâmico:** exibe a relação atualizada (ex.: **`Carlos a cuidar de Maria Silva`**), a **breve descrição** do Idoso (Modo Idoso) ou do Cuidador + resumo do Idoso (Modo Cuidador) e o **código da família**.
  - Em **Modo Cuidador**, tocar no cartão edita nomes e descrições de ambos (atualiza Room, `SessionManager`, Login, Dashboard e publica em Firestore `perfil/info`); em **Modo Idoso**, a identificação e a rede ficam em modo leitura e refletem automaticamente as atualizações do cuidador.
  - **Badge vermelho no cartão Chat** (`tvBadgeChat`) com número de mensagens por ler e destaque visual do cartão.
  - Cartão *"Dúvidas e ajuda"* renomeado para **Ajuda**.
- **Historial (`HistorialActivity`, `activity_historial.xml`, `HistorialViewModel`):**
  - Quatro separadores de filtro: **Tudo**, **Tomas**, **Consultas** e **Notas** (`HistorialViewModel.NOTAS = "NOTA"`).
- **Marcar Consulta (`MarcarConsultaActivity`, `activity_marcar_consulta.xml`):**
  - Secção *Quem acompanha?* simplificada para **Filha/o**, **Neta/o** e **Outro…** (removido *Enfermeiro*); se existirem vários membros no mesmo grupo (ex.: Filha e Filho), abre lista para escolher.
- **Chat da Família (`ChatFamiliaActivity`, `activity_chat_familia.xml`, `ChatViewModel`):**
  - Ditado por voz (`pt-PT`), marcação seletiva como lida apenas de mensagens de terceiros (`marcarOutrosComoLidos`) e notificações do sistema via `NotificacoesChat` (em ambos os modos, entre 2 telemóveis e ao trocar de perfil no mesmo telemóvel).
  - Em **Modo Cuidador**, zona expansível **"Gerir pessoas do grupo"** para remover participantes que não pertençam ao grupo (apaga o membro e mensagens localmente, bloqueia o UID e publica remoção em Firestore `removidos/{uid}`).
- **Ajuda (`DuvidasActivity`, `activity_duvidas.xml`, `DuvidasViewModel`):**
  - Título e pesquisa atualizados para **Ajuda**, sem os filtros de categoria.
- **Contactos / Emergência (`EmergenciaActivity`, `activity_emergencia.xml`, `item_contacto_adicional.xml`, `EmergenciaViewModel`):**
  - **Modo Idoso:** apenas ligar (`ACTION_DIAL`), incluindo contactos adicionais e botão `Ligar 112`.
  - **Modo Cuidador:** botão **+ Adicionar contacto** no rodapé, suporte dinâmico para **mais de 2 contactos** (Principal, Segundo + lista de contactos adicionais), edição de foto/dados e seletor de relação com 4 opções: **Filha/o**, **Neta/o**, **Terapeuta ocupacional** e **Outro** (`PapelMembro.OUTRO`).

### Testes Automáticos
- **Testes unitários (`app/src/test/`):** `DataUtilTest`, `DiasSemanaTest`, `LembretesConsultaTest`, `NotificacoesPreferenciasTest`, `PapelContactoTest`, `ExampleUnitTest` — todos a passar (`.\gradlew.bat testDebugUnitTest --offline`).
- **Testes instrumentados (`app/src/androidTest/`):** `BaseDeDadosTest`, `GeradorDeTomasTest`, `ExampleInstrumentedTest` — compilam sem erros (`compileDebugAndroidTestJavaWithJavac`).

---

## 4. O que falta fazer na próxima sessão
1. **Commit e push das alterações de 10/12/2026** para `master` (definições ativar/desativar, perfis/descrições na Comunidade e Login, filtro Notas, acompanhantes em Marcar Consulta, remoção de atalhos no Dashboard, gestão de grupo e notificações no Chat, Ajuda, Contactos dinâmicos e `firestore.rules`).
2. **Publicar as novas `firestore.rules`** na Consola Firebase (*Firestore Database → Rules → Publish*) para ativar a sincronização de `perfil/info` e `removidos/{uid}` entre 2 telemóveis.
3. **Rever a branch não fundida `origin/revisao-detalhes`** (André, 05/12): verificar se querem trazer para `master` o `util/TextoMedicamento` (fix *"Vitamina B12"*) e o *auto-refresh* de 30 s + mudança de dia à meia-noite na `MainActivity` (a parte de *Terapeuta ocupacional* já está em `master`).
4. **Testes em telemóvel real (ver `TESTES.md`):**
   - Casos marcados com 📱 (alarmes no bloqueio, reboot, app fechada nos recentes), notificações do chat entre 2 telemóveis, troca Idoso ↔ Cuidador e contactos adicionais.
   - Fechar casos ainda em `⏳`: A15, B5, C3, D2.
5. **APK final assinado:** gerar com `.\gradlew.bat assembleRelease` (usando `keystore.properties` fora do Git), verificar assinatura e repetir F1/F2 num telemóvel real.
