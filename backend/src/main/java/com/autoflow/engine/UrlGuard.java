package com.autoflow.engine;

import com.autoflow.config.AppProperties;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import org.springframework.stereotype.Component;

/** SSRF protection: workflow HTTP nodes may not reach loopback, link-local or private network addresses. */
@Component
public class UrlGuard {

    private final boolean allowPrivateHosts;

    public UrlGuard(AppProperties props) {
        this.allowPrivateHosts = props.http().allowPrivateHosts();
    }

    public void check(URI uri) {
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
            throw new NodeExecutionException("Only http and https URLs are allowed", false);
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new NodeExecutionException("URL has no host", false);
        }
        if (allowPrivateHosts) {
            return;
        }
        try {
            for (InetAddress address : InetAddress.getAllByName(host)) {
                if (isInternal(address)) {
                    throw new NodeExecutionException(
                            "Requests to private or loopback addresses are blocked (" + host + ")", false);
                }
            }
        } catch (UnknownHostException e) {
            throw new NodeExecutionException("Unknown host: " + host, true, e);
        }
    }

    static boolean isInternal(InetAddress a) {
        if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress()
                || a.isSiteLocalAddress() || a.isMulticastAddress()) {
            return true;
        }
        byte[] b = a.getAddress();
        if (b.length == 4) {
            int first = b[0] & 0xff;
            int second = b[1] & 0xff;
            return first == 100 && second >= 64 && second <= 127; // carrier-grade NAT 100.64.0.0/10
        }
        return (b[0] & 0xfe) == 0xfc; // IPv6 unique local fc00::/7
    }
}
