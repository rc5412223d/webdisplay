package tw.bols.webdisplay;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class WebDisplayUrlPolicy {
    public static final int MAX_URL_BYTES = 2048;

    private WebDisplayUrlPolicy() {
    }

    public static boolean isAllowed(String value) {
        if (value == null || value.isBlank()
                || value.getBytes(StandardCharsets.UTF_8).length > MAX_URL_BYTES) {
            return false;
        }

        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme();
            return uri.isAbsolute()
                    && uri.getHost() != null
                    && uri.getUserInfo() == null
                    && scheme != null
                    && (scheme.toLowerCase(Locale.ROOT).equals("http")
                        || scheme.toLowerCase(Locale.ROOT).equals("https"));
        } catch (URISyntaxException exception) {
            return false;
        }
    }
}
