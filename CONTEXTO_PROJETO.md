# Contexto do Projeto — Vital+ (PDM · UBI)

> **Última atualização:** 03/12/2026  
> **Objetivo deste ficheiro:** Permitir retomar o trabalho imediatamente (no Antigravity, Google Gemini ou com o resto do grupo) com todo o estado real do projeto.

---

## 1. Resumo e Arquitetura
- **Projeto:** **Vital+** — Miniprojeto de PDM (UBI), *Desafio Societal 1: Autonomia, Saúde e Segurança na Palma da Mão*.
- **Linguagem / Stack:** **Java 11**, Android XML + Material 3 (`Theme.Material3.DayNight.NoActionBar`), `minSdk = 29`, `compileSdk = 37`, `targetSdk = 37`, Room `2.6.1` (**versão 3 da BD**), LiveData/ViewModel, Firebase BoM `33.7.0` (`firebase-auth` anónimo + `firebase-firestore`).
- **Package:** `pt.ubi.di.pdm.vital`
- **Regra de ouro (MVVM):** `Activity → ViewModel → VitalRepository → Room (7 DAOs) / Firestore`. Nunca aceder ao Room ou Firebase diretamente numa `Activity`.
- **Privacidade RGPD (*offline-first*):**
  - **Só no telemóvel (Room + `filesDir/fotos/`):** medicamentos, horários, tomas, métricas de saúde, consultas, notas e fotos (medicamentos e contactos de emergência).
  - **Telemóvel + Firestore:** apenas comunicação familiar (`/familias/{codigo}/mensagens|duvidas|respostas`).

---

## 2. Utilitários e Infraestrutura Criados/Ativos
- `util/EnquadramentoEcra.java` — Ativa *edge-to-edge* e aplica `WindowInsets` (`systemBars | displayCutout | ime`) nas 14 Activities (`aplicar` para fundo claro; `aplicarFundoEscuro` para `AlertaAlarmeActivity`).
- `util/SeletorHoraDialog.java` — Seletor de hora em duas rodas contínuas (`NumberPicker` `00–23` e `00–59` com `setWrapSelectorWheel(true)`), usado em `AdicionarRemedioActivity` e `MarcarConsultaActivity`.
- `util/FotosUtil.java` + `res/xml/file_paths.xml` + `FileProvider` no `AndroidManifest.xml` (sem permissão `CAMERA`) — Gestão local de fotos (Câmara via `TakePicture` e Galeria via `GetContent`), comprimidas em JPEG máx. `800px` em `filesDir/fotos/`.
- `util/DataUtil.java`, `util/DiasSemana.java`, `util/Chamadas.java` (`ACTION_DIAL` para nunca ligar sozinho).

---

## 3. Estado das Funcionalidades e Correções Já Aplicadas

### Enquadramento e Responsividade
- Todos os 14 layouts XML enquadrados para qualquer tamanho de telemóvel, *notch*, barra de navegação, teclado (`adjustResize`) e letras grandes (`NestedScrollView`/`ScrollView`, `HorizontalScrollView` e alturas adaptativas).

### Bugs de Gravidade Alta (Todos Resolvidos)
- **#1 (Duplicação de tomas ao editar medicamento):** `VitalRepository.guardarMedicamento` apaga pendentes/adiadas de hoje em diante na transação; `GeradorDeTomas` verifica também `contarPorMedicamentoNaHora`.
- **#2 (Perda de campos ao editar medicamento):** `AdicionarRemedioActivity` reutiliza `medicamentoExistente`, preservando `instrucoes`, `fotoUri` e `criadoEm`.
- **#3 (Perda de alarmes por milissegundos):** `AlarmeReceiver` e `LembreteConsultaReceiver` usam `fim = Math.max(System.currentTimeMillis(), momento)` na listagem e passam esse mesmo `fim` a `AgendadorAlarmes.reagendarAgora(app, fim)`.
- **#4 (`USE_FULL_SCREEN_INTENT` no Android 14+):** `NotificacoesToma.podeUsarEcraInteiro(context)` verificado em `DefinicoesActivity` (em `onResume()`), com botão **"Ativar"** para `ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT` (removido o `AlertDialog` automático no arranque de `MainActivity` para não bloquear o idoso).
- **#5 (Tomas futuras no Historial):** `RegistoTomaDao.observarHistorial(filtro, ate)` oculta tomas futuras `PENDENTE`.
- **#6 (Medicamentos suspensos no Dashboard):** `RegistoTomaDao` filtra `m.ativo = 1` e `desativarMedicamento` apaga pendentes futuras em transação.
- **#7 (Troca de perfil / `UID_REMOTO`):** `SessionManager.terminarSessao()` limpa também `UID_REMOTO`.

### Bugs de Gravidade Média (Resolvidos)
- **#9:** `AlertaAlarmeActivity` valida `modelo.podeConfirmar(toma)` também no botão `ADIAR 10 MINUTOS`.
- **#11:** `MarcarConsultaActivity.escolherAcompanhante` só altera `acompanhanteId` se o papel existir na rede.
- **#12:** `ChatFamiliaActivity` marca mensagens recebidas como lidas enquanto o ecrã está aberto (sem ciclos infinitos).
- **#13:** `SincronizacaoFirebase` com `ativa` `volatile`, controlo de geração + `synchronized`, `codigoSeguro()` (sem `/` nem espaços) e fila `respostasEmEspera` para respostas que chegam antes da dúvida.
- **#15:** `firestore.rules` reforçadas nas regras `allow update` de `mensagens`, `duvidas` e `respostas`.

### Melhorias de UX / Acessibilidade Sénior (Implementadas)
- **N-1:** Na lista "Hoje" (`TomasHojeAdapter`), tomas pendentes já passadas da hora mostram **`⏱ Por confirmar`** a vermelho (`vital_red`).
- **N-2:** Botões com diálogo de confirmação para **Suspender medicamento** (`AdicionarRemedioActivity` em modo edição) e **Apagar consulta** (`ConsultasActivity` + `ConsultasAdapter`).
- **Entrada renovada e sem escrita no Modo Idoso (`EntradaActivity`, `activity_entrada.xml`):** se já existir sessão guardada e não vier do botão *"Trocar"*, salta imediatamente para a `MainActivity` antes de desenhar o ecrã (sessão permanente no `SessionManager`); no **Modo Idoso** (por defeito), os campos *O seu nome* e *Código da família* (+ *Gerar*, agrupados em `layoutCamposConfiguracao`) começam ocultos (`View.GONE`) com descrição *"Sem palavra-passe e sem precisar de escrever. A conta fica sempre ligada com alertas grandes e botão SOS."* e um botão discreto `btnMostrarCamposConfig` (*"Configurar nome ou código (opcional)"*) para expandir caso um familiar esteja a configurar o telemóvel — 1 toque em `ENTRAR` entra logo no Dashboard; no **Modo Cuidador**, `layoutCamposConfiguracao` abre visível e `btnMostrarCamposConfig` fica oculto. Ao tocar em *"Trocar"* (`EXTRA_TROCAR_PERFIL = true`), mostra ainda o cartão *"Continuar como…"* e selo RGPD.
- **Ecrã de Definições (`DefinicoesActivity`, `activity_definicoes.xml`):** acessível pelo botão discreto de roda dentada (`btnDefinicoes` + `ic_settings.xml`) na barra de perfil da `MainActivity`; inclui 3 cartões verificados em `onResume()`: **Alarme no ecrã bloqueado** (`Ativado` verde / `Desativado` vermelho + botão `Ativar` → `ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT` no Android 14+), **Notificações** (estado + botão para `ACTION_APP_NOTIFICATION_SETTINGS` quando desativadas) e **Perfil e Família** (perfil atual, código de família e botão `Trocar de perfil`).
- **Modos Idoso vs. Cuidador (`MainActivity`, `EmergenciaActivity`):** barra no topo com botão **"Trocar"** e ícone **Definições**; **Modo Idoso** com botão direto `✓  JÁ TOMEI` e botão `SOS` (toque longo liga logo ao contacto principal); **Modo Cuidador** em `vital_navy` com atalhos diretos (**Historial**, **Consultas**, **Chat**), etiqueta `PRÓXIMA TOMA DO UTENTE`, botão `Registar toma pelo idoso` com confirmação, e botão `SOS` substituído por **`Contactos`** (sem chamada rápida) que abre `EmergenciaActivity` em modo *"Gerir Contactos de Emergência"* — oculta (`View.GONE`) `btnLigar112`, `btnLigarPrincipal` (*"LIGAR AGORA"*) e `btnLigarSecundario` (*"Ligar"*), com instrução de topo dedicada a editar contactos e alterar fotos (em Modo Idoso todos os botões de chamada mantêm-se inalterados).
- **Contactos de emergência editáveis (`EmergenciaActivity`):** cartões de Contacto Principal e Segundo Contacto mostram *"Toque para adicionar"* quando vazios e abrem `AlertDialog` (Nome, Papel via `Spinner`, Telefone) gravando `Membro` com `ordemEmergencia = 1` ou `2`; quando preenchidos, tocar liga em Modo Idoso (ou edita em Modo Cuidador) e premir sem largar permite editar ou remover dos contactos de emergência (`ordemEmergencia = 0`).
- **Ditado por voz no Chat (`ChatFamiliaActivity`):** botão de microfone (`btnVozChat`) ligado a `RecognizerIntent.ACTION_RECOGNIZE_SPEECH` (`pt-PT`) via `ActivityResultLauncher` (`StartActivityForResult`), inserindo/acrescentando o texto reconhecido em `etMensagemChat` com cursor no fim e `Toast` de aviso se o dispositivo não tiver reconhecimento de voz.
- **Quartos de comprimido (`0,25` em `0,25`):** `quantidadePorToma` atualizado para `double` em `Medicamento`, `TomaDeHoje`, `MedicamentosAdapter` e `AdicionarRemedioActivity` (`AppDatabase` versão **3** com `MIGRATION_2_3` + `fallbackToDestructiveMigration()`).
- **Relógio em roda contínua:** `SeletorHoraDialog` em `AdicionarRemedioActivity` e `MarcarConsultaActivity`.
- **Fotos locais (Câmara + Galeria):** implementadas em `AdicionarRemedioActivity`, `MedicamentosAdapter`, `AlertaAlarmeActivity`, `EmergenciaActivity` (Contacto Principal e Segundo Contacto) e `ComunidadeActivity` (Idoso).
- **Comunidade editável e Chat limpo (`SeedData`, `ComunidadeActivity`, `ComunidadeViewModel`):** removidas as mensagens pré-feitas do chat em `SeedData`; cartão *"A CUIDAR DE"* permite editar nome e foto do idoso; chips de membros dinâmicos e editáveis/removíveis ao toque; botão `+ Convidar` permite adicionar membro ou gerir/gerar/partilhar o código da família (`Intent.ACTION_SEND`).

---

## 4. O que falta fazer na próxima sessão
1. **Fazer commit das alterações pendentes no Git** (desde `fe39558`: `DefinicoesActivity`, `activity_definicoes.xml`, `ic_settings.xml`, `AndroidManifest.xml`, `MainActivity`, `activity_main.xml`, `EmergenciaActivity`, `EntradaActivity`, `activity_entrada.xml` e `CONTEXTO_PROJETO.md` — todas validadas com `.\gradlew.bat testDebugUnitTest compileDebugAndroidTestJavaWithJavac assembleDebug` → `BUILD SUCCESSFUL`).
2. **Deploy das `firestore.rules`** na Consola do Firebase (*Firestore Database → Rules → Publish*) ou via `firebase deploy --only firestore:rules`.
3. **Testes em telemóvel real (ver `TESTES.md`):**
   - Alarmes com ecrã bloqueado (A1/A2), reboot (A10), app fechada nos recentes (A13), fotos (Câmara e Galeria) em Medicamentos e Emergência, troca Idoso ↔ Cuidador e doses em quartos (`0,25`, `0,5`, `0,75`).
   - Casos ainda por validar: A15, B5, C3, D2.
4. **APK final assinado:** `.\gradlew.bat assembleRelease` (com `keystore.properties` fora do Git) e validação F1/F2.
5. *(Opcional, se ainda houver tempo)*: guardar estado em `onSaveInstanceState` nos formulários (`AdicionarRemedioActivity`, `MarcarConsultaActivity`, `EntradaActivity`) e atualizar o Dashboard em `onResume()` para refletir mudanças de hora sem reabrir a app.
