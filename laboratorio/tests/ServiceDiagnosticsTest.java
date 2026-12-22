package br.com.minhaagenda.laboratorio;
public class ServiceDiagnosticsTest {
    private static void check(boolean b){if(!b)throw new AssertionError("Diagnóstico inválido");}
    public static void main(String[] args){
        ServiceDiagnostics d=new ServiceDiagnostics();
        check(!d.ready()&&!d.startProbe());
        d.created();check(!d.ready());
        d.connected(false);check(!d.ready()&&!d.startProbe());
        d.connected(true);check(d.ready()&&d.startProbe());
        d.event(false);check(d.probe==ServiceDiagnostics.Probe.WAITING);
        d.event(true);check(d.probe==ServiceDiagnostics.Probe.RECEIVED);
        d.timeout();check(d.probe==ServiceDiagnostics.Probe.RECEIVED);
        check(d.startProbe());d.timeout();check(d.probe==ServiceDiagnostics.Probe.TIMEOUT);
        check(d.startProbe());d.disconnected();check(!d.ready()&&d.probe==ServiceDiagnostics.Probe.CANCELLED);
        d.created();d.connected(true);check(d.ready());
        System.out.println("PASS: ciclo de vida, configuração, probe próprio, timeout e desconexão.");
    }
}
