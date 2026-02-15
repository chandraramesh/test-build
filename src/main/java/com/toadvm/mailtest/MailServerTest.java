package com.toadvm.mailtest;

import java.io.*;
import java.net.*;
import java.util.*;
import javax.net.ssl.*;

/**
 * Mail Server Test Suite for toadvm.com
 *
 * Tests connectivity and functionality of the mail server at mail.toadvm.com (167.172.239.141)
 *
 * Compile & Run:
 *   mvn compile exec:java -Dexec.mainClass="com.toadvm.mailtest.MailServerTest"
 *
 * Optional args:
 *   java -cp target/classes com.toadvm.mailtest.MailServerTest --host mail.example.com
 */
public class MailServerTest {

    // ── Configuration ──────────────────────────────────────────────────
    static String MAIL_HOST = "mail.toadvm.com";
    static String SERVER_IP = "167.172.239.141";
    static String DOMAIN = "toadvm.com";
    static final int TIMEOUT_MS = 10_000;

    // ── Counters ───────────────────────────────────────────────────────
    static int passed = 0;
    static int failed = 0;
    static int skipped = 0;

    // ── Colors ─────────────────────────────────────────────────────────
    private static final String GREEN  = "\u001B[32m";
    private static final String RED    = "\u001B[31m";
    private static final String YELLOW = "\u001B[33m";
    private static final String CYAN   = "\u001B[36m";
    private static final String BOLD   = "\u001B[1m";
    private static final String RESET  = "\u001B[0m";

    public static void main(String[] args) {
        parseArgs(args);

        System.out.println();
        System.out.println(BOLD + CYAN + "╔══════════════════════════════════════════════════════╗" + RESET);
        System.out.println(BOLD + CYAN + "║     Mail Server Test Suite — " + DOMAIN + "          ║" + RESET);
        System.out.println(BOLD + CYAN + "║     Host: " + padRight(MAIL_HOST, 42) + "║" + RESET);
        System.out.println(BOLD + CYAN + "║     IP:   " + padRight(SERVER_IP, 42) + "║" + RESET);
        System.out.println(BOLD + CYAN + "╚══════════════════════════════════════════════════════╝" + RESET);
        System.out.println();

        // ── DNS Tests ──────────────────────────────────────────────────
        section("DNS Records");
        testDnsResolve();
        testMxRecord();
        testReverseDns();

        // ── Port Connectivity Tests ────────────────────────────────────
        section("Port Connectivity");
        testPort(25,  "SMTP");
        testPort(465, "SMTPS");
        testPort(587, "Submission");
        testPort(993, "IMAPS");
        testPort(995, "POP3S");
        testPort(443, "HTTPS");
        testPort(80,  "HTTP");

        // ── SMTP Protocol Tests ────────────────────────────────────────
        section("SMTP Protocol");
        testSmtpBanner();
        testSmtpEhlo();
        testSmtpStarttls();

        // ── SSL/TLS Tests ──────────────────────────────────────────────
        section("SSL/TLS Certificates");
        testSslCertificate(443, "HTTPS");
        testSslCertificate(993, "IMAPS");
        testSslCertificate(465, "SMTPS");

        // ── HTTPS / Webmail Tests ──────────────────────────────────────
        section("Web Services");
        testHttpsUrl("https://" + MAIL_HOST + "/roundcube", "Roundcube Webmail");
        testHttpsUrl("https://" + MAIL_HOST + "/admin.php", "Admin Panel");

        // ── IMAP Protocol Test ─────────────────────────────────────────
        section("IMAP Protocol");
        testImapBanner();

        // ── Summary ────────────────────────────────────────────────────
        printSummary();
    }

    // ════════════════════════════════════════════════════════════════════
    //  DNS Tests
    // ════════════════════════════════════════════════════════════════════

    private static void testDnsResolve() {
        String test = "DNS A record resolves for " + MAIL_HOST;
        try {
            InetAddress addr = InetAddress.getByName(MAIL_HOST);
            String ip = addr.getHostAddress();
            if (ip.equals(SERVER_IP)) {
                pass(test, "→ " + ip);
            } else {
                fail(test, "Expected " + SERVER_IP + ", got " + ip);
            }
        } catch (UnknownHostException e) {
            fail(test, "DNS resolution failed: " + e.getMessage());
        }
    }

    private static void testMxRecord() {
        String test = "MX record exists for " + DOMAIN;
        try {
            ProcessBuilder pb = new ProcessBuilder("dig", "+short", "MX", DOMAIN);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            String output = readStream(p.getInputStream()).trim();
            p.waitFor();
            if (output.toLowerCase().contains(MAIL_HOST) || output.toLowerCase().contains("mail." + DOMAIN)) {
                pass(test, "→ " + output.replace("\n", ", "));
            } else if (!output.isEmpty()) {
                fail(test, "MX does not point to " + MAIL_HOST + ": " + output);
            } else {
                fail(test, "No MX record found");
            }
        } catch (Exception e) {
            skip(test, "dig command not available");
        }
    }

    private static void testReverseDns() {
        String test = "PTR record for " + SERVER_IP;
        try {
            InetAddress addr = InetAddress.getByName(SERVER_IP);
            String host = addr.getCanonicalHostName();
            if (host.equals(SERVER_IP)) {
                fail(test, "No PTR record (returned raw IP)");
            } else if (host.toLowerCase().contains(MAIL_HOST) || host.toLowerCase().contains(DOMAIN)) {
                pass(test, "→ " + host);
            } else {
                fail(test, "PTR points to " + host + ", expected " + MAIL_HOST);
            }
        } catch (Exception e) {
            fail(test, e.getMessage());
        }
    }

    // ════════════════════════════════════════════════════════════════════
    //  Port Connectivity
    // ════════════════════════════════════════════════════════════════════

    private static void testPort(int port, String service) {
        String test = service + " port " + port + " is open";
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(SERVER_IP, port), TIMEOUT_MS);
            pass(test, "Connected");
        } catch (IOException e) {
            fail(test, e.getMessage());
        }
    }

    // ════════════════════════════════════════════════════════════════════
    //  SMTP Protocol Tests
    // ════════════════════════════════════════════════════════════════════

    private static void testSmtpBanner() {
        String test = "SMTP banner on port 25";
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(SERVER_IP, 25), TIMEOUT_MS);
            socket.setSoTimeout(TIMEOUT_MS);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            String banner = in.readLine();
            if (banner != null && banner.startsWith("220")) {
                pass(test, banner);
            } else {
                fail(test, "Unexpected banner: " + banner);
            }
        } catch (IOException e) {
            fail(test, e.getMessage());
        }
    }

    private static void testSmtpEhlo() {
        String test = "SMTP EHLO response";
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(SERVER_IP, 25), TIMEOUT_MS);
            socket.setSoTimeout(TIMEOUT_MS);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);

            in.readLine(); // banner
            out.println("EHLO test.local");

            StringBuilder response = new StringBuilder();
            String line;
            boolean hasStarttls = false;
            while ((line = in.readLine()) != null) {
                response.append(line).append(" | ");
                if (line.toUpperCase().contains("STARTTLS")) hasStarttls = true;
                if (line.startsWith("250 ")) break; // last line of EHLO
            }
            out.println("QUIT");

            List<String> capabilities = new ArrayList<>();
            if (hasStarttls) capabilities.add("STARTTLS");
            if (response.toString().contains("AUTH")) capabilities.add("AUTH");
            if (response.toString().contains("SIZE")) capabilities.add("SIZE");

            pass(test, "Capabilities: " + String.join(", ", capabilities));
        } catch (IOException e) {
            fail(test, e.getMessage());
        }
    }

    private static void testSmtpStarttls() {
        String test = "SMTP STARTTLS on port 587";
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(SERVER_IP, 587), TIMEOUT_MS);
            socket.setSoTimeout(TIMEOUT_MS);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);

            String banner = in.readLine();
            out.println("EHLO test.local");

            String line;
            boolean hasStarttls = false;
            while ((line = in.readLine()) != null) {
                if (line.toUpperCase().contains("STARTTLS")) hasStarttls = true;
                if (line.startsWith("250 ")) break;
            }

            if (hasStarttls) {
                out.println("STARTTLS");
                String resp = in.readLine();
                if (resp != null && resp.startsWith("220")) {
                    pass(test, "STARTTLS accepted — TLS upgrade available");
                } else {
                    fail(test, "STARTTLS rejected: " + resp);
                }
            } else {
                fail(test, "STARTTLS not advertised");
            }
            out.println("QUIT");
        } catch (IOException e) {
            fail(test, e.getMessage());
        }
    }

    // ════════════════════════════════════════════════════════════════════
    //  SSL/TLS Certificate Tests
    // ════════════════════════════════════════════════════════════════════

    private static void testSslCertificate(int port, String service) {
        String test = service + " SSL certificate on port " + port;
        try {
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, new TrustManager[]{new X509TrustAllManager()}, new java.security.SecureRandom());

            SSLSocketFactory factory = ctx.getSocketFactory();
            try (SSLSocket socket = (SSLSocket) factory.createSocket()) {
                socket.connect(new InetSocketAddress(SERVER_IP, port), TIMEOUT_MS);
                socket.setSoTimeout(TIMEOUT_MS);

                // Set SNI hostname
                SSLParameters params = socket.getSSLParameters();
                params.setServerNames(Collections.singletonList(new SNIHostName(MAIL_HOST)));
                socket.setSSLParameters(params);

                socket.startHandshake();

                java.security.cert.X509Certificate cert =
                    (java.security.cert.X509Certificate) socket.getSession().getPeerCertificates()[0];

                String subject = cert.getSubjectX500Principal().getName();
                Date expiry = cert.getNotAfter();
                long daysLeft = (expiry.getTime() - System.currentTimeMillis()) / (1000 * 60 * 60 * 24);

                String info = "Subject: " + subject + ", Expires: " + expiry.toString()
                    + " (" + daysLeft + " days left)";

                if (daysLeft > 0) {
                    pass(test, info);
                } else {
                    fail(test, "EXPIRED! " + info);
                }
            }
        } catch (Exception e) {
            fail(test, e.getMessage());
        }
    }

    // ════════════════════════════════════════════════════════════════════
    //  HTTPS / Webmail Tests
    // ════════════════════════════════════════════════════════════════════

    private static void testHttpsUrl(String urlStr, String label) {
        String test = label + " responds at " + urlStr;
        try {
            // Trust all certs for testing
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, new TrustManager[]{new X509TrustAllManager()}, new java.security.SecureRandom());
            HttpsURLConnection.setDefaultSSLSocketFactory(ctx.getSocketFactory());
            HttpsURLConnection.setDefaultHostnameVerifier((h, s) -> true);

            URL url = URI.create(urlStr).toURL();
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(false);

            int code = conn.getResponseCode();
            String location = conn.getHeaderField("Location");

            if (code >= 200 && code < 400) {
                String detail = "HTTP " + code;
                if (location != null) detail += " → " + location;
                pass(test, detail);
            } else {
                fail(test, "HTTP " + code);
            }
            conn.disconnect();
        } catch (Exception e) {
            fail(test, e.getMessage());
        }
    }

    // ════════════════════════════════════════════════════════════════════
    //  IMAP Tests
    // ════════════════════════════════════════════════════════════════════

    private static void testImapBanner() {
        String test = "IMAP banner on port 993 (SSL)";
        try {
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, new TrustManager[]{new X509TrustAllManager()}, new java.security.SecureRandom());
            SSLSocketFactory factory = ctx.getSocketFactory();

            try (SSLSocket socket = (SSLSocket) factory.createSocket()) {
                socket.connect(new InetSocketAddress(SERVER_IP, 993), TIMEOUT_MS);
                socket.setSoTimeout(TIMEOUT_MS);

                SSLParameters params = socket.getSSLParameters();
                params.setServerNames(Collections.singletonList(new SNIHostName(MAIL_HOST)));
                socket.setSSLParameters(params);

                socket.startHandshake();

                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                PrintWriter out = new PrintWriter(socket.getOutputStream(), true);

                String banner = in.readLine();
                if (banner != null && banner.contains("OK")) {
                    pass(test, banner.trim());
                } else {
                    fail(test, "Unexpected: " + banner);
                }
                out.println("a001 LOGOUT");
            }
        } catch (Exception e) {
            fail(test, e.getMessage());
        }
    }

    // ════════════════════════════════════════════════════════════════════
    //  Helpers
    // ════════════════════════════════════════════════════════════════════

    private static void section(String title) {
        System.out.println();
        System.out.println(BOLD + "── " + title + " " + "─".repeat(Math.max(0, 50 - title.length())) + RESET);
    }

    private static void pass(String test, String detail) {
        passed++;
        System.out.printf("  %s✓ PASS%s  %-45s %s%s%s%n", GREEN, RESET, test, CYAN, detail, RESET);
    }

    private static void fail(String test, String detail) {
        failed++;
        System.out.printf("  %s✗ FAIL%s  %-45s %s%s%s%n", RED, RESET, test, RED, detail, RESET);
    }

    private static void skip(String test, String detail) {
        skipped++;
        System.out.printf("  %s⊘ SKIP%s  %-45s %s%s%s%n", YELLOW, RESET, test, YELLOW, detail, RESET);
    }

    private static void printSummary() {
        int total = passed + failed + skipped;
        System.out.println();
        System.out.println(BOLD + "══════════════════════════════════════════════════════" + RESET);
        System.out.printf(BOLD + "  Results: %s%d passed%s, %s%d failed%s, %s%d skipped%s — %d total%n",
            GREEN, passed, RESET + BOLD,
            (failed > 0 ? RED : GREEN), failed, RESET + BOLD,
            YELLOW, skipped, RESET + BOLD,
            total);
        System.out.println("══════════════════════════════════════════════════════" + RESET);
        System.out.println();

        if (failed > 0) {
            System.exit(1);
        }
    }

    static String readStream(InputStream is) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append("\n");
        }
        return sb.toString();
    }

    static String padRight(String s, int n) {
        return ("%-" + n + "s").formatted(s);
    }

    static void parseArgs(String[] args) {
        for (int i = 0; i < args.length; i++) {
            if ("--host".equals(args[i]) && i + 1 < args.length) {
                MAIL_HOST = args[++i];
            } else if ("--ip".equals(args[i]) && i + 1 < args.length) {
                SERVER_IP = args[++i];
            } else if ("--domain".equals(args[i]) && i + 1 < args.length) {
                DOMAIN = args[++i];
            }
        }
    }

    // ── Trust-all manager for self-signed cert testing ─────────────────
    private static class X509TrustAllManager implements javax.net.ssl.X509TrustManager {
        public java.security.cert.X509Certificate[] getAcceptedIssuers() { return null; }
        public void checkClientTrusted(java.security.cert.X509Certificate[] c, String a) {}
        public void checkServerTrusted(java.security.cert.X509Certificate[] c, String a) {}
    }
}
