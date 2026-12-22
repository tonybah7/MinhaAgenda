package br.com.minhaagenda.laboratorio;

/** Volatile, process-local state. Never contains package names, event text or PII. */
final class ServiceDiagnostics {
    enum Stage { NOT_STARTED, CREATED, CONNECTED, DISCONNECTED }
    enum Probe { NOT_TESTED, WAITING, RECEIVED, TIMEOUT, CANCELLED }
    Stage stage=Stage.NOT_STARTED;
    Probe probe=Probe.NOT_TESTED;
    boolean configured=false;
    boolean interrupted=false;
    void created(){stage=Stage.CREATED;configured=false;interrupted=false;probe=Probe.NOT_TESTED;}
    void connected(boolean configurationOk){stage=Stage.CONNECTED;configured=configurationOk;interrupted=false;}
    void disconnected(){stage=Stage.DISCONNECTED;configured=false;cancelProbe();}
    boolean ready(){return stage==Stage.CONNECTED&&configured;}
    boolean startProbe(){if(!ready())return false;probe=Probe.WAITING;return true;}
    void event(boolean ownWindowEvent){if(ownWindowEvent&&probe==Probe.WAITING)probe=Probe.RECEIVED;}
    void timeout(){if(probe==Probe.WAITING)probe=Probe.TIMEOUT;}
    void cancelProbe(){if(probe==Probe.WAITING)probe=Probe.CANCELLED;}
    String initialization(){switch(stage){
        case CREATED:return "Criado — aguardando vínculo";
        case CONNECTED:return "Inicializado";
        case DISCONNECTED:return "Desconectado";
        default:return "Sem callback de criação neste processo";
    }}
    String binding(){switch(stage){
        case CONNECTED:return configured?"Conectado, configuração confirmada":"Conectado, configuração não confirmada";
        case CREATED:return "Aguardando onServiceConnected";
        case DISCONNECTED:return "Vínculo encerrado";
        default:return "Sem confirmação";
    }}
    String probeText(){switch(probe){
        case WAITING:return "Aguardando evento deste laboratório";
        case RECEIVED:return "Evento local recebido";
        case TIMEOUT:return "Nenhum evento local em 10 segundos";
        case CANCELLED:return "Teste cancelado";
        default:return "Ainda não testado";
    }}
}
