package com.adobe.support.aem.linkchecker;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.util.List;
import java.util.concurrent.Callable;

import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.client5.http.impl.routing.DefaultProxyRoutePlanner;
import org.apache.hc.core5.http.io.HttpClientResponseHandler;

import java.io.IOException;
import org.apache.hc.core5.http.ProtocolException;

@Command(name = "linkchecker", mixinStandardHelpOptions = true, version = "1.0-SNAPSHOT", description = "A utility to check for broken links in AEM", footer = "Example: linkchecker --proxy http://proxy:8080 https://example.com https://test.com")
public class Main implements Callable<Integer> {

    @Option(names = { "-p", "--proxy" }, description = "Proxy server URL (e.g., http://proxy:8080)")
    private String proxyUrl;

    @Option(names = { "--proxy-host" }, description = "Proxy hostname")
    private String proxyHost;

    @Option(names = { "--proxy-port" }, description = "Proxy port number")
    private Integer proxyPort;

    @Parameters(paramLabel = "URL", description = "URLs to check for broken links", arity = "1..*")
    private List<String> urls;

    @Override
    public Integer call() throws Exception {
        System.out.println("Link Checker Starting...");

        HttpHost proxy = null;
        DefaultProxyRoutePlanner routePlanner = null;
        CloseableHttpClient httpClient = null;

        // Display proxy configuration if provided
        if (proxyUrl != null) {
            System.out.println("Using proxy: " + proxyUrl);
            proxy = HttpHost.create(proxyUrl);
        } else if (proxyHost != null && proxyPort != null) {
            System.out.println("Using proxy: " + proxyHost + ":" + proxyPort);
            proxy = new HttpHost(proxyHost, proxyPort);
        }

        // Display URLs to check
        System.out.println("URLs to check:");
        System.out.println("  - " + urls.size() + " URLs to check");
        for (String url : urls) {
            System.out.println("  - " + url);
            if (proxy != null) {
                routePlanner = new DefaultProxyRoutePlanner(proxy);
                httpClient = HttpClients.custom()
                        .setRoutePlanner(routePlanner)
                        .build();
            } else {
                httpClient = HttpClients.createDefault();
            }

            ClassicHttpRequest request = new HttpGet(url);
            HttpClientResponseHandler<String> responseHandler = new HttpClientResponseHandler<String>() {
                @Override
                public String handleResponse(ClassicHttpResponse response) throws IOException {
                    if (response.getCode() >= 300 && response.getCode() < 400) {
                        try {
                            var locationHeader = response.getHeader("Location");
                            if (locationHeader != null) {
                                String location = locationHeader.getValue();
                                System.err.println("Redirected to: " + location);
                                return location;
                            }
                        } catch (ProtocolException e) {
                            System.err.println("Protocol error accessing Location header: " + e.getMessage());
                        }
                    }
                    if (response.getCode() >= 400 && response.getCode() < 500) {
                        System.err.println("Client error: " + response.getCode());
                        return null;
                    }
                    if (response.getCode() >= 500 && response.getCode() < 600) {
                        System.err.println("Server error: " + response.getCode());
                        return null;
                    }
                    if (response.getCode() == 200) {
                        System.out.println("Success: " + response.getCode());
                        return null;
                    }

                    return "Received response code: " + response.getCode();
                }
            };

            httpClient.execute(request, responseHandler);
        }

        return 0; // Success exit code
    }

    public static void main(String[] args) {
        int exitCode = new CommandLine(new Main()).execute(args);
        System.exit(exitCode);
    }
}
