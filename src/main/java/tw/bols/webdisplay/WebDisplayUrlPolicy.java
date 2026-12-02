package tw.bols.webdisplay;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

public final class WebDisplayUrlPolicy {
    private WebDisplayUrlPolicy() {
    }

    public static boolean isAllowed(String value) {
        if (value == null || value.isBlank() || value.length() > 2048) {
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
