# Vital+

Miniprojeto de Programação para Dispositivos Móveis (PDM · UBI) — *Desafio Societal 1: Autonomia, Saúde e Segurança na Palma da Mão*.

Aplicação Android (*offline-first*) para gestão de medicação de pessoas idosas, com dois modos de utilização (**Idoso** e **Cuidador**), alarmes locais, lembretes de consultas, registo de métricas de saúde, contactos de emergência/SOS e rede de apoio familiar.

---

## Requisitos, Versões e Dependências

| Componente | Versão |
|---|---|
| Linguagem | Java 11 |
| Android Gradle Plugin (AGP) | `9.3.3` |
| Gradle Wrapper | `9.5.0` |
| `minSdk` / `compileSdk` / `targetSdk` | `29` (Android 10) / `37` / `37` |
| AndroidX AppCompat | `1.8.0` |
| Material Components | `1.14.0` |
| Activity KTX | `1.13.0` |
| ConstraintLayout | `2.2.2` |
| RecyclerView | `1.3.2` |
| Room (SQLite local, BD v5) | `2.6.1` |
| Lifecycle (LiveData / ViewModel) | `2.8.7` |
| Firebase BoM (`firebase-auth`, `firebase-firestore`) | `33.7.0` |
| Google Services Plugin | `4.4.2` |
| Testes (JUnit / AndroidX Test / Espresso) | `4.13.2` / `1.3.0` / `3.7.0` |

As versões exatas estão centralizadas em [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

---

## Como Instalar e Executar

1. Clonar o repositório e abrir o projeto no **Android Studio** (JDK 17+ para o Gradle Daemon).
2. Configurar o Firebase: colocar o ficheiro `app/google-services.json` (fornecido pelo grupo por canal reservado ou obtido da Consola Firebase; ver o modelo [`app/google-services.json.exemplo`](app/google-services.json.exemplo)). Por segurança, `app/google-services.json` está excluído no `.gitignore` (assim como `keystore.properties` e `*.jks`).
3. Sincronizar o projeto (`File → Sync Project with Gradle Files`) ou compilar por linha de comandos:
   ```powershell
   .\gradlew.bat assembleDebug
   ```
4. Instalar e executar num telemóvel ou emulador Android 10+ (`API >= 29`):
   ```powershell
   .\gradlew.bat installDebug
   ```

### Dados de demonstração

Na primeira execução, a base de dados Room é criada e preenchida automaticamente por `SeedData` com dados de exemplo com datas relativas ao dia atual:
- **4 membros da rede de apoio** (Idoso *Maria Silva*, Filha *Ana*, Neto *Tiago* e *Enf. Carlos*);
- **3 medicamentos** (*Ramipril 5 mg*, *Metformina 500 mg*, *Atorvastatina 20 mg*), respetivos horários e tomas geradas para os próximos 14 dias;
- **3 consultas** (futuras e passada), **3 perguntas de Ajuda** com respostas, **1 nota no historial** e **7 dias de métricas de saúde**.

Para testar o chat familiar entre dois dispositivos, basta criar/introduzir o mesmo **código de família** (6 caracteres) na entrada ou no ecrã **Comunidade**.

---

## Privacidade e Onde Ficam os Dados (RGPD · *Offline-first*)

| Dados | Armazenamento | Justificação |
|---|---|---|
| Medicação, horários, tomas, métricas de saúde, consultas, notas e fotos locais | **Só no telemóvel** (Room/SQLite + `filesDir/fotos/`) | Dados de saúde (categoria especial no RGPD, Art. 9.º) |
| Mensagens do chat, perguntas/respostas da Ajuda, nomes/descrições de identificação (`perfil/info`) e participantes removidos (`removidos`) | **Telemóvel + Cloud Firestore** | Necessário para comunicação e sincronização entre telemóveis da família |

A aplicação escreve sempre primeiro no Room e sincroniza depois com o Firestore (autenticação anónima). Sem rede nada falha: o conteúdo fica pendente e sobe automaticamente assim que houver ligação. As regras de acesso da nuvem encontram-se em [`firestore.rules`](firestore.rules).

### Exclusão do backup automático na nuvem

Os ficheiros da base de dados clínica (`vital.db`, `-wal`, `-shm`, `-journal`) estão excluídos do backup na nuvem em:
- `app/src/main/res/xml/data_extraction_rules.xml` (Android 12+): excluído de `<cloud-backup>`, mantendo `<device-transfer>` direto entre aparelhos.
- `app/src/main/res/xml/backup_rules.xml` (Android 10–11): excluído do backup completo.

> Se `AppDatabase.NOME_BD` mudar de nome, ambos os ficheiros XML têm de ser atualizados em conjunto.

---

## Arquitetura (MVVM)

Todas as `Activities` seguem estritamente o fluxo **`Activity → ViewModel → VitalRepository → Room (7 DAOs) / Firestore`**.

- Todos os `ViewModels` partilham a mesma instância de `VitalRepository` através de `VitalApp.obterRepositorio(app)`.
- As leituras expõem `LiveData` (atualização reativa da interface com `DiffUtil` nos adaptadores `RecyclerView`).
- As escritas correm fora da thread principal (`AppDatabase.EXECUTOR`) e a descodificação/compressão de imagens corre num pool dedicado (`FotosUtil`) com cache LRU em memória.
- **Poupança de bateria:** em primeiro plano o Firestore usa escutas em tempo real; ao passar para segundo plano pausa as escutas contínuas (após 5 s de margem) e delega a deteção de novas mensagens do chat ao `AgendadorChat` com recuo progressivo (`30 s → 2 min → 5 min → 15 min`), cancelado automaticamente quando as notificações são desligadas ou não existe família configurada.

---

## Alarmes, Lembretes e Notificações

Existem 3 canais dedicados de notificação, controláveis diretamente no ecrã **Definições**:
1. **Lembretes de medicação (`NotificacoesToma`):** agendados via `AgendadorAlarmes` com `AlarmManager`, botões *JÁ TOMEI*, *ADIAR* e *SOS*, e ecrã inteiro sobre o bloqueio (`AlertaAlarmeActivity`).
2. **Lembretes de consultas (`NotificacoesConsulta`):** agendados 1 hora, 1 dia ou 1 semana antes conforme escolhido.
3. **Mensagens do chat (`NotificacoesChat`):** entregas imediatas em primeiro plano e verificações pontuais em segundo plano (`VerificadorChatReceiver`), mesmo com a app fechada ou após reinício (`ArranqueReceiver`).

---

## Testes

```powershell
# Testes unitários (lógica pura, sem emulador)
.\gradlew.bat testDebugUnitTest

# Testes instrumentados (base de dados Room em memória; requer emulador ou telemóvel)
.\gradlew.bat connectedDebugAndroidTest

# Análise estática Android Lint
.\gradlew.bat lintDebug
```

- **`app/src/test/` (35 testes unitários):** `AgendadorChatTest`, `DataUtilTest`, `DiasSemanaTest`, `DosesTest`, `LembretesConsultaTest`, `NotificacoesPreferenciasTest` e `PapelContactoTest`.
- **`app/src/androidTest/` (23 testes instrumentados):** `BaseDeDadosTest` e `GeradorDeTomasTest` (correm sobre BD em memória, sem afetar dados reais).
- **Plano de testes funcionais em dispositivo:** ver [`TESTES.md`](TESTES.md).

---

## Gerar o APK Final Assinado

A configuração de assinatura encontra-se em `app/build.gradle.kts`. A chave (`.jks`) e as palavras-passe (`keystore.properties`) ficam **sempre fora do Git** (ver [`keystore.properties.exemplo`](keystore.properties.exemplo) e `.gitignore`).

1. Criar `keystore.properties` na raiz do projeto a partir de `keystore.properties.exemplo`.
2. Executar testes: `.\gradlew.bat testDebugUnitTest` e `.\gradlew.bat connectedDebugAndroidTest`.
3. Compilar release:
   ```powershell
   .\gradlew.bat assembleRelease
   ```
   O APK é gerado em `app/build/outputs/apk/release/app-release.apk`.
4. Verificar assinatura:
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.0.0\apksigner.bat" verify --print-certs app\build\outputs\apk\release\app-release.apk
   ```

---

## Estrutura do Código

```text
app/src/main/java/pt/ubi/di/pdm/vital/
  *.java                 14 Activities + VitalApp
  alarmes/               AgendadorAlarmes, AgendadorChat, Receivers e Notificações
  data/
    model/               Entidades Room, projeções e enums
    dao/                 7 DAOs (Chat, Comunidade, Consulta, Medicamento, Membro, Métricas, Tomas)
    remote/              SincronizacaoFirebase (Firestore + Auth anónimo)
    AppDatabase          Base de dados Room (v5) e migrações 1→5
    VitalRepository      Ponto único de acesso aos dados
    GeradorDeTomas       Expansão de prescrições em tomas agendadas
    SeedData             Dados iniciais de demonstração
    SessionManager       Preferências de sessão, família e alertas
  ui/<ecrã>/             ViewModels e Adapters (com DiffUtil)
  util/                  Datas, dias da semana, doses, chamadas, fotos, enquadramento e seletor de hora
```
