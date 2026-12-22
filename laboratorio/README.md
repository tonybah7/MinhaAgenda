# Minha Agenda — Laboratório 0.2
APK independente: br.com.minhaagenda.laboratorio. Não tem acesso aos dados
da agenda principal, não usa sua assinatura e não contém permissão de internet.
O workflow desta branch somente cria um artefato, nunca uma release.

1. Instale o APK no aparelho de teste. Abra Agenda — Laboratório.
2. Ative Agenda — teste de perfil nas configurações de acessibilidade.
   Se o Android bloquear a permissão para APK externo, abra Informações do
   aplicativo e, se disponível, menu > Permitir configurações restritas.
   Faça isso apenas se você conferiu a origem do APK.
3. Volte ao laboratório e toque Preparar teste manual. Confirme. Em até dois
   minutos, abra o WhatsApp comum ou Business e o perfil de um contato
   autorizado, não salvo. Toque Testar perfil no botão flutuante.
4. O resultado permanece apenas em memória e some ao fechar, mudar de
   aplicativo ou após 45 segundos. Informe somente se nome e telefone
   foram identificados, não os valores.
5. Feche e desative o serviço. Repita para outro aparelho se necessário.

O serviço observa somente eventos de mudança de janela (metadados,
sem ler textos nem origem do evento), apenas durante um teste armado.
Após um toque explícito, verifica pacote e classe de perfil permitidos,
confere a janela ativa e limita a leitura a campos de cabeçalho visíveis.
Classes não reconhecidas são recusadas; uma falha é inconclusiva e
pode indicar mudança de interface. Não utiliza screenshots, arquivos,
logs de dados, WebView, rede, contatos ou banco de dados.
O Android concede ao serviço uma capacidade ampla de acessibilidade;
ative apenas durante o teste e desative quando terminar.

## Diagnóstico 0.2
O painel separa a configuração de autorização do Android, a lista de serviços ativos, os callbacks de criação/vínculo e o canal local. Atualiza automaticamente enquanto aberto. Se conectado, toque em Testar evento local: o serviço aceita somente um evento de janela do próprio laboratório durante 10 segundos. Não lê textos ou origem do evento. Os estados ficam apenas em memória. Não tenta iniciar ou vincular o serviço diretamente: essa operação é exclusiva do Android. Se o vínculo continuar ausente, informe os estados exibidos. Para reinstalar um APK de teste assinado por um runner diferente, desinstale apenas o laboratório anterior (não a Minha Agenda).
