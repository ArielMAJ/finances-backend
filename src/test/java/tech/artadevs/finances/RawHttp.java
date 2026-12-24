package tech.artadevs.finances;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Sends a request with any header, and gives the headers of the answer with their names in lower case */
final class RawHttp {
    private RawHttp() {
    }

    static Map<String, String> get(String rootUri, String path, Map<String, String> headers) {
        URI uri = URI.create(rootUri);
        StringBuilder request = new StringBuilder("GET " + path + " HTTP/1.1\r\nHost: " + uri.getAuthority()
                + "\r\nConnection: close\r\n");
        headers.forEach((name, value) -> request.append(name).append(": ").append(value).append("\r\n"));
        request.append("\r\n");

        try (Socket socket = new Socket(uri.getHost(), uri.getPort())) {
            socket.getOutputStream().write(request.toString().getBytes(StandardCharsets.US_ASCII));
            String answer = new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> result = new HashMap<>();
            for (String line : answer.split("\r\n\r\n", 2)[0].split("\r\n")) {
                int colon = line.indexOf(": ");
                if (colon > 0)
                    result.put(line.substring(0, colon).toLowerCase(Locale.ROOT), line.substring(colon + 2));
            }
            return result;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
