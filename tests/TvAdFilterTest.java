import com.liskovsoft.sharedutils.okhttp.TvAdFilter;

public class TvAdFilterTest {
    static int checks;
    static void expect(boolean b, String domain, String path) {
        if (TvAdFilter.blocks(domain, path) != b) throw new AssertionError(domain + path);
        checks++;
    }
    public static void main(String[] args) {
        for (String domain : new String[]{"googleads.g.doubleclick.net","DoubleClick.Net.","pagead2.googlesyndication.com","ads.youtube.com","www.googleadservices.com"})
            expect(true, domain, "/");
        for (String path : new String[]{"/pagead/interaction/","/get_midroll_info","/api/stats/ads","/youtubei/v1/player/ad_break"})
            expect(true, "www.youtube.com", path);
        for (String path : new String[]{"/youtubei/v1/player","/youtubei/v1/browse","/youtubei/v1/search","/api/stats/watchtime","/api/stats/adsother","/watch","/generate_204","/qr/activate/"})
            expect(false, "www.youtube.com", path);
        for (String domain : new String[]{"notdoubleclick.net","youtube.com.example.org","doubleclick.net.example.org","accounts.google.com","github.com","r2.googlevideo.com","i.ytimg.com","sponsor.ajay.app"})
            expect(false, domain, "/pagead/test");
        TvAdFilter.setEnabled(false);
        expect(false,"ads.youtube.com","/");
        expect(false,"www.youtube.com","/pagead/test");
        System.out.println("TV AdBlock: "+checks+" checks passed");
    }
}
