# Plano de testes — Vital+ (Alarmes, Lembretes, Chat e SOS)

Cada caso tem um id para ser citado no relatório. Coluna **Resultado**:
✅ passou · ❌ falhou · ⚠️ passou com observação · ⏳ por fazer · — não aplicável.

**Execução 1 — 28/11/2026**, emulador `Medium_Phone` (Android API 37, imagem
Google Play, sem root), APK de debug. Os casos marcados com 📱 ainda têm de ser
repetidos num telemóvel real (fabricantes como Xiaomi/Samsung tratam os
alarmes de forma diferente do emulador).

---

## 0. Preparação

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
.\gradlew.bat installDebug
```

Comandos úteis durante os testes:

```powershell
# Que alarmes a app tem agendados neste momento (procurar ALARME_TOMA / LEMBRETE_CONSULTA)
& $adb shell "dumpsys alarm | grep -A1 'vital.action'"

# Registo do agendador ("Próxima toma: ... · próximo lembrete de consulta: ...")
& $adb logcat -s AgendadorAlarmes AlarmeReceiver LembreteConsulta ArranqueReceiver

# Bloquear / desbloquear o ecrã
& $adb shell input keyevent 26

# Forçar o modo Doze (telemóvel parado, ecrã apagado) e voltar ao normal
& $adb shell dumpsys deviceidle force-idle
& $adb shell dumpsys deviceidle unforce

# Modo avião
& $adb shell cmd connectivity airplane-mode enable
& $adb shell cmd connectivity airplane-mode disable

# Retirar a permissão de notificações
& $adb shell pm revoke pt.ubi.di.pdm.vital android.permission.POST_NOTIFICATIONS

# Notificações que a app tem abertas
& $adb shell dumpsys notification --noredact
```

> **Atenção:** "Forçar paragem" nas definições da app (ou `adb shell am force-stop`)
> apaga os alarmes — é comportamento do Android, não um erro. Fechar a app
> deslizando-a dos Recentes **não** os apaga (caso A13).

Para não esperar horas: criar os medicamentos com horário **2–3 minutos à frente**
da hora atual do emulador.

---

## A. Alarmes da medicação

| Id | Passos | Resultado esperado | Resultado |
|---|---|---|---|
| A0 | Instalação nova, entrar na app, `dumpsys alarm`. | Fica logo agendado o alarme da próxima toma dos dados de demonstração. | ✅ depois de corrigir o defeito D-1 |
| A1 📱 | Na primeira abertura, aceitar a permissão de notificações. Criar medicamento com horário daqui a 2 min. Esperar. | À hora marcada: notificação "Hora da medicação · HH:MM" com som de alarme, vibração e 3 botões (JÁ TOMEI, ADIAR, SOS). | ✅ alarme exato (`window=0`), canal de importância alta, categoria alarm, 3 botões |
| A2 📱 | Igual a A1, mas bloquear o ecrã antes da hora. | O ecrã acende e o ecrã de alarme aparece por cima do bloqueio, com o medicamento certo. | ✅ às 21:27:00 em ponto |
| A3 | Na notificação, carregar em **JÁ TOMEI**. | Notificação desaparece. No dashboard a toma fica "Tomado"; aparece no Historial. | ✅ |
| A4 | Na notificação, carregar em **ADIAR**. | Notificação desaparece. Historial mostra "Adiado". 10 min depois volta a tocar. | ✅ reagendado para +10 min e voltou a tocar (ver D-4) |
| A5 | Tocar na notificação → ecrã de alarme → **JÁ TOMEI**. | Toast "Toma registada.", ecrã fecha, notificação desaparece. | ✅ |
| A6 | Dois medicamentos com a **mesma hora**. | Duas notificações. Abrir cada uma mostra o seu medicamento (não o outro). | ✅ duas notificações; abrir a de MedY mostra MedY |
| A7 | Com a notificação visível, confirmar a toma no **dashboard**. | A notificação desaparece sozinha. | ✅ |
| A8 | Depois de A1, correr `dumpsys alarm`. | Já está agendado o alarme da toma seguinte (encadeamento contínuo). | ✅ |
| A9 | Suspender um medicamento com toma daqui a 2 min. | Não toca. | ⏳ botão "Suspender medicamento" já disponível ao editar o medicamento |
| A10 📱 | Agendar toma daqui a 5 min, `adb reboot` (ou desligar o telemóvel), **não abrir a app**. | Após o arranque, `dumpsys alarm` mostra o alarme e ele toca à hora. | ✅ reposto ~40 s depois do arranque e tocou à hora |
| A11 | Agendar toma daqui a 3 min, `deviceidle force-idle`, ecrã apagado. | Toca à hora mesmo em Doze. | ✅ em Doze profundo |
| A12 | Revogar permissão de notificações e reabrir a app. | Pede outra vez a permissão; se recusar, aparece o aviso. A app não fecha. | ⚠️ pede e avisa; o alarme dispara sem erros mas nada é mostrado (ver nota N-3) |
| A13 📱 | Agendar toma, fechar a app deslizando dos Recentes. | Toca à hora. | ✅ simulado com `am kill` (o gesto não funciona por adb); a app arrancou sozinha e notificou |
| A14 | Abrir o ecrã de alarme para uma toma a mais de 30 min. | "Ainda não são horas desta toma." — não confirma. | ✅ no dashboard o botão mostra "Ainda não são horas" |
| A15 | Deixar uma toma passar 2 h sem confirmar e reabrir a app. | Fica "Não tomado" no Historial e não volta a tocar. | ⏳ |

## B. Lembretes de consultas

| Id | Passos | Resultado esperado | Resultado |
|---|---|---|---|
| B1 | Marcar consulta para daqui a **62 min** com lembrete **1 hora**. | 2 min depois: notificação "Consulta de …" com data, hora e local. | ✅ "Consulta de Cardiologia · 28 nov. às 22:38" às 21:38 |
| B2 | Tocar nessa notificação. | Abre o ecrã Consultas. | ✅ |
| B3 | Marcar consulta para daqui a 2 dias com lembrete **1 semana**. | Não toca (o lembrete já tinha passado). | ✅ teste unitário `lembreteJaPassadoNaoEAgendado` |
| B4 | Marcar consulta com lembrete, apagá-la, `dumpsys alarm`. | O lembrete deixa de estar agendado (ou passa para a consulta seguinte). | ⏳ botão "Apagar" já disponível no ecrã Consultas |
| B5 | Toma e consulta à mesma hora. | Chegam as duas notificações, uma não apaga a outra. | ⏳ (ids separados por etiqueta no código) |
| B6 📱 | Consulta com lembrete daqui a 5 min, reiniciar. | O lembrete toca na mesma. | ✅ no emulador: o lembrete foi reposto depois do `reboot` (A10) |

## C. SOS

> No emulador o marcador abre mas não liga a ninguém — é seguro testar o 112.

| Id | Passos | Resultado esperado | Resultado |
|---|---|---|---|
| C1 | Dashboard → **um toque** no SOS. | Abre o ecrã Emergência com contacto principal, segundo contacto e 112. | ✅ Ana 912 345 678, Tiago 913 222 111, 112 |
| C2 | Dashboard → **premir sem largar** o SOS. | Vibra, Toast "A ligar a …", marcador abre com o número do contacto principal. | ✅ marcador com 912 345 678 |
| C3 | Sem contacto principal (ou sem número) → premir sem largar o SOS. | Abre o ecrã Emergência em vez do marcador. | ⏳ (os dados de demonstração têm sempre contacto principal) |
| C4 | Ecrã Emergência → Ligar principal / segundo / 112. | Marcador com o número certo; nunca liga sozinho. | ✅ 112 |
| C5 | Na notificação de uma toma, carregar em **SOS**. | Abre o ecrã Emergência. | ✅ |

## D. Funcionamento 100% offline

| Id | Passos | Resultado esperado | Resultado |
|---|---|---|---|
| D1 | Modo avião ligado. Repetir A1, A3, B1, C2. | Tudo funciona igual — alarmes, lembretes e SOS só usam a base de dados local. | ✅ em modo avião + reinício: alarme reposto, tocou e foi confirmado |
| D2 | Ainda em modo avião, enviar mensagem no chat. Desligar o modo avião. | A mensagem fica pendente e sobe quando volta a rede. | ⏳ (parte do Elemento 2) |

## E. Testes automáticos

```powershell
.\gradlew.bat test                 # sem emulador
.\gradlew.bat connectedAndroidTest # com o emulador ligado
```

| Id | Resultado esperado | Resultado |
|---|---|---|
| E1 | `testDebugUnitTest`: todos passam (inclui `AgendadorChatTest`, `DosesTest`, `LembretesConsultaTest`, `NotificacoesPreferenciasTest`, `PapelContactoTest`). | ✅ 35/35 |
| E2 | `connectedDebugAndroidTest`: todos passam (`BaseDeDadosTest` e `GeradorDeTomasTest`, inclui `adiarUmaTomaNaoAFazReaparecer`). | ✅ 23/23 (compila e passa em emulador) |

## F. Instalador final

| Id | Passos | Resultado esperado | Resultado |
|---|---|---|---|
| F1 📱 | Gerar o APK assinado, desinstalar a versão de debug, instalar o novo num telemóvel real. | Instala, abre, cria dados de demonstração. | ⏳ |
| F2 📱 | Repetir A1, A10, C2 com o APK final. | Igual à versão de debug. | ⏳ |

---

## Registo de defeitos

| Id | Caso | O que aconteceu | Causa | Corrigido em |
|---|---|---|---|---|
| D-1 | A0 | Na primeira instalação não ficava nenhum alarme agendado até alguma toma mudar. | Os dados de demonstração são inseridos numa tarefa que entra na fila **depois** do primeiro reagendamento, que corria com a tabela vazia. | `AppDatabase.SEED` avisa o agendador quando acaba de inserir. ✅ verificado |
| D-2 | A3 | O botão "ADIAR 10 MIN" aparecia cortado ("ADIAR 10…") na notificação. | Três botões não cabem com esse texto. | Rótulo passou a "ADIAR". ✅ verificado |
| D-3 | A3 | Confirmar na notificação deixava o ecrã de alarme aberto, a dizer "Sem tomas por confirmar". | O ecrã não reagia à toma ser tratada noutro sítio. | `AlertaAlarmeActivity` fecha-se sozinho quando a sua toma fica tomada/adiada. ✅ verificado |
| D-4 | A4 | Depois de **adiar**, a toma aparecia em duplicado na lista "Hoje" (à hora original e à hora adiada); a cópia à hora original ficaria dada como "Não tomado" no Historial. | Adiar muda a `dataPrevista`; o `GeradorDeTomas` procurava a toma pela hora exata, não a encontrava e criava-a outra vez. | O gerador considera existente qualquer toma do mesmo horário até 12 h depois da hora marcada (`contarNaJanela`). Teste de regressão `adiarUmaTomaNaoAFazReaparecer`. ✅ verificado no emulador |

## Notas técnicas

- **N-1 (resolvida):** na lista "Hoje", uma toma pendente cuja hora já passou mostra `"⏱ Por confirmar"` a vermelho.
- **N-2 (resolvida):** a suspensão de medicamentos (`AdicionarRemedioActivity`) e a eliminação/edição de consultas (`ConsultasActivity` / `MarcarConsultaActivity`) já estão disponíveis na interface e reagendam automaticamente os alarmes.
- **N-3 (relatório):** sem a permissão de notificações, o Android não deixa a app
  mostrar nada a partir do alarme — nem a notificação nem o ecrã inteiro. A app
  avisa no arranque ("Sem notificações, os lembretes da medicação não vão tocar.").
- **N-4:** com o telemóvel desbloqueado e em uso, o Android mostra o alarme como
  notificação no topo do ecrã em vez de abrir o ecrã inteiro — é o comportamento
  normal do sistema para alarmes.
- **N-5:** o nome "TesteA1" ficou gravado como "TesteA 1" (o formulário separa a
  dosagem do nome). Não afeta os alarmes.
