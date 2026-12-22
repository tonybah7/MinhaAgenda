# Minha Agenda — versão 1.2

Agenda pessoal de atendimentos de depilação e terapias para Android 8 ou posterior. Sem conta, mensalidade, anúncios ou servidor.

## Testar a interface
Abra `app/src/main/assets/index.html` no Chrome ou Edge, ou use o HTML entregue separadamente. A prévia começa vazia e permite carregar exemplos fictícios. Cadastro, agenda, contagem de tempo, WhatsApp e backup funcionam nessa prévia. Os alertas do navegador são apenas visuais e dependem de a página permanecer aberta. Dados da prévia não são transferidos ao Android automaticamente; use o recurso de backup caso queira transferi-los.

## Gerar o APK no Windows
1. Baixe o Android Studio no site oficial: https://developer.android.com/studio
2. Instale com as opções padrão. Abra o SDK Manager e instale Android 15 (API 35), Android SDK Platform-Tools e Android SDK Build-Tools 35.0.0. Aceite as licenças no SDK Manager.
3. Extraia toda a pasta do ZIP. Execute `compilar-windows.bat` **na pasta extraída**. O script usa o JDK do Android Studio (ou JAVA_HOME configurado) e baixa a distribuição oficial do Gradle 8.9 na primeira execução. É necessária internet para obter Gradle e o plugin Android 8.7.3.
4. O resultado previsto é `MinhaAgenda.apk` ao lado do script. Alternativamente, use o Gradle 8.9 e JDK 17/21, rode `gradle assembleDebug` e use `app/build/outputs/apk/debug/app-debug.apk`.
5. Transfira o APK ao celular. Abra-o pelo gerenciador de arquivos e permita instalar esse aplicativo quando solicitado. A instalação é direta (fora da Play Store). O aplicativo de teste é assinado com a chave de debug do computador; guarde a mesma chave para poder instalar atualizações sem desinstalar. Não desinstale sem fazer backup.

## Configurar no celular
- Ao abrir, toque no alerta de lembretes. Autorize notificações e, depois, alarmes e lembretes exatos se o Android solicitar.
- Acesse o sino e use “Testar lembrete”. Depois, faça um agendamento de teste para 12 minutos no futuro (antecedência padrão de 10 minutos), saia do app bloqueando a tela, e verifique o lembrete após aproximadamente dois minutos. 
- O app usa AlarmManager.setExactAndAllowWhileIdle quando autorizado, com lembretes locais e restauração após reiniciar o aparelho. Caso não haja autorização para alarmes exatos, o Android poderá entregar avisos com atraso. Não force a parada do app; isso pode cancelar os alarmes até que você o abra novamente. Modo Não Perturbe, volume de notificações e restrições de bateria do fabricante podem impedir som ou pontualidade. Alarmes em modo de economia intensa podem ser limitados pelo Android. Faça um teste real no aparelho.
- O teste pelo botão do sino comprova a permissão de notificação, mas não substitui o teste de agendamento com a tela bloqueada.

## Utilização
- Novo agendamento: selecione uma cliente cadastrada ou informe nome e WhatsApp. O telefone é opcional. Inclua o DDD (números brasileiros são armazenados com +55).
- Agenda: toque em um dia. Um ponto nos dias indica horas marcadas. Altere um atendimento tocando nele, ou use o botão Cancelar diretamente no card (é solicitada confirmação antes de cancelar). O sistema bloqueia horários de início idênticos, sem exigir a duração do serviço.
- Conclusão automática: quando chega o horário de outro atendimento não cancelado, os anteriores são considerados atendidos. O último atendimento iniciado permanece com o horário iniciado até o próximo horário (inclusive em outro dia) ou até a conclusão manual. Ao reabrir a agenda, ela também atualiza os registros anteriores. Essa conclusão é uma presunção baseada no horário; se a cliente não compareceu, use Cancelar no card para corrigir. A confirmação manual permanece disponível nos detalhes.
- Quanto tempo tenho?: calcula o intervalo até o primeiro atendimento futuro não cancelado nem concluído, mesmo que seja em outro dia.
- WhatsApp: toque no ícone para abrir a conversa. Em Atendimento > Lembrar cliente pelo WhatsApp, uma mensagem com a data e hora é preparada; a mãe precisa confirmar o envio no WhatsApp. Não há mensagens automáticas.
- Clientes: cadastros vinculados aos atendimentos, com busca e histórico.
- Sino > Configurações: antecedência de 10, 15, 30 ou 60 min, backup e restauração. Backup JSON inclui nomes, números e horários; guarde em local privado. Para migrar, salve antes de desinstalar, transfira o arquivo para o novo celular e restaure.

## Privacidade
A versão 1.2 usa internet apenas para verificar e baixar atualizações públicas do GitHub. A agenda continua funcionando offline. Os dados são armazenados nos dados privados do app, em SharedPreferences. Ações do WhatsApp abrem um aplicativo externo. O app não pede acesso aos contatos. Não há coleta remota. As notificações são marcadas como privadas para limitar o conteúdo na tela bloqueada conforme a configuração do Android.

## Atualizações online
O repositório configurado é tonybah7/MinhaAgenda. Veja [ATUALIZACOES.md](ATUALIZACOES.md) para assinatura e publicação.

## Estrutura
- Interface: HTML, CSS e JavaScript integrados em app/src/main/assets/index.html; usa ponte Java somente quando executada dentro do app Android.
- MainActivity.java: WebView restrita aos recursos internos, armazenamento, permissões, abertura do WhatsApp, backup com seletor de arquivos.
- Reminders.java, ReminderReceiver.java e RestoreReceiver.java: alarmes locais, notificação, reagendamento após reinício/alteração de hora e cancelamento quando o atendimento é alterado.

## Limitações de validação
O projeto foi preparado como código-fonte compilável, mas o ambiente de criação não dispõe do Android SDK nem conseguiu acessar os servidores de dependências. Não há APK pré-compilado neste pacote. Execute a compilação local e teste os lembretes no aparelho antes de substituir a agenda de papel.

## Testes de desenvolvimento

- `node tests/core-test.cjs`: aprovado no ambiente de criação; valida as funções, manipuladores de formulário, conclusão automática, cancelamento rápido e estrutura dos cabeçalhos da interface com DOM simulado.
- `tests/browser-test.cjs`: teste opcional de ponta a ponta (requer Node.js, Playwright e Chromium). Não foi possível executá-lo aqui, pois o executável do navegador local não está instalado.
- O teste do Android real ainda é necessário para confirmar instalação, permissões, abertura do WhatsApp e alarmes com a tela bloqueada.
