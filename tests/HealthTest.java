import com.fa1l0r.youtube.TunnelHealth;
public class HealthTest {
    public static void main(String[] args) {
        String secret="https://private.example/path/token";
        assert TunnelHealth.reason(new java.net.UnknownHostException(secret)).equals("DNS");
        assert TunnelHealth.reason(new java.net.SocketTimeoutException(secret)).equals("тайм-аут");
        assert TunnelHealth.reason(new javax.net.ssl.SSLHandshakeException(secret)).equals("TLS");
        assert !TunnelHealth.reason(new Exception(secret)).contains(secret);
        assert TunnelHealth.summary("OK","").startsWith("Подключён");
        assert TunnelHealth.summary("DNS","OK").startsWith("Подключён");
        assert !TunnelHealth.summary("DNS","тайм-аут").startsWith("Подключён");
        System.out.println("VPN diagnostics: 7 checks passed");
    }
}
