import com.fa1l0r.youtube.SubscriptionText;
import java.nio.charset.StandardCharsets;
import java.io.ByteArrayInputStream;

public class ImportTest {
    static final String URL="https://feed.example.org:8443/path?a=abc%2Fdef&b=2";
    static void accept(byte[] bytes) throws Exception {
        if(!URL.equals(SubscriptionText.read(new ByteArrayInputStream(bytes)))) throw new AssertionError();
    }
    static void reject(byte[] bytes) throws Exception {
        try {SubscriptionText.read(new ByteArrayInputStream(bytes));throw new AssertionError();}
        catch(SubscriptionText.Invalid expected) {}
    }
    public static void main(String[] args) throws Exception {
        accept(URL.getBytes(StandardCharsets.UTF_8));
        accept(("\uFEFF \r\n"+URL+" \r\n").getBytes(StandardCharsets.UTF_8));
        accept(URL.getBytes(StandardCharsets.UTF_16));
        for(String bad:new String[]{"","http://example.org","file:///tmp/url","https://","https://user:pass@example.org",URL+"\n"+URL,"URL "+URL,URL+"\0"})
            reject(bad.getBytes(StandardCharsets.UTF_8));
        reject(new byte[16385]);
        reject(new byte[]{(byte)0xff});
        System.out.println("TXT import: 13 checks passed");
    }
}
