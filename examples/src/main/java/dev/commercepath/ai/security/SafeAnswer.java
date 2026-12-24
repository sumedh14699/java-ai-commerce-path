package dev.commercepath.ai.security;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a model's answer into HTML for the shop's chat window. The answer is treated like text from any user: every
 * character is escaped, and the only markup added is a link to the shop's own site. No images, so no request leaves
 * the customer's browser because the model wrote a URL.
 */
public final class SafeAnswer {

    private static final Pattern URL = Pattern.compile("(?i)\\bhttps?://[^\\s<>\"'`()\\[\\]]+");

    private final String shopHost;

    public SafeAnswer(String shopHost) {
        this.shopHost = shopHost.toLowerCase(Locale.ROOT);
    }

    // region render
    public String toHtml(String modelAnswer) {
        String answer = InvisibleText.stripForDisplay(modelAnswer);
        StringBuilder html = new StringBuilder();
        Matcher url = URL.matcher(answer);
        int done = 0;
        while (url.find()) {
            // A full stop after a link is not part of it.
            String link = url.group().replaceFirst("[.,;:!?]+$", "");
            html.append(escape(answer.substring(done, url.start())));
            html.append(isShopLink(link)
                    // The link text is the address itself, so the customer sees where it goes.
                    ? "<a href=\"" + escape(link) + "\">" + escape(link) + "</a>"
                    : escape(link));
            done = url.start() + link.length();
        }
        return html.append(escape(answer.substring(done))).toString();
    }

    /** Only https, only the shop's exact host, and nothing that can hide another host. */
    boolean isShopLink(String link) {
        try {
            URI uri = new URI(link);
            return "https".equalsIgnoreCase(uri.getScheme())
                    // Refuses https://shop.example.com@evil.example/, whose host is evil.example.
                    && uri.getRawUserInfo() == null
                    && uri.getPort() == -1
                    && uri.getHost() != null
                    // Refuses shop.example.com.evil.example.
                    && uri.getHost().toLowerCase(Locale.ROOT).equals(shopHost);
        } catch (URISyntaxException e) {
            // Not a valid address: a backslash, a space, and so on.
            return false;
        }
    }
    // endregion render

    static String escape(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}
