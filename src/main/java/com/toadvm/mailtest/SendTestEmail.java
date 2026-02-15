package com.toadvm.mailtest;

import java.io.*;
import java.net.*;
import javax.net.ssl.*;
import java.util.Base64;

/**
 * Send a test email via raw SMTP protocol.
 *
 * Usage:
 *   java -cp target/classes com.toadvm.mailtest.SendTestEmail &lt;to-address&gt; &lt;username&gt; &lt;password&gt;
 *
 * Example:
 *   java -cp target/classes com.toadvm.mailtest.SendTestEmail rchandra.mishra@gmail.com admin "Tg8#kLm2$nPq4Rx!"
 */
public class SendTestEmail {

    static String MAIL_HOST = "mail.toadvm.com";
    static String SERVER_IP = "167.172.239.141";
    static String FROM_DOMAIN = "toadvm.com";
    static int SMTP_PORT = 587;
    static final int TIMEOUT_MS = 15_000;

    // Colors
    private static final String GREEN  = "\u001B[32m";
    private static final String RED    = "\u001B[31m";
    private static final String CYAN   = "\u001B[36m";
    private static final String BOLD   = "\u001B[1m";
    private static final String RESET  = "\u001B[0m";

    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            System.out.println("Usage: java com.toadvm.mailtest.SendTestEmail <to> <username> <password> [--host IP] [--port PORT]");
            System.out.println("Example: java com.toadvm.mailtest.SendTestEmail rchandra.mishra@gmail.com admin \"password\"");
            System.out.println("Tunnel:  java com.toadvm.mailtest.SendTestEmail rchandra.mishra@gmail.com admin \"password\" --host 127.0.0.1 --port 5587");
            System.exit(1);
        }

        // Parse optional --host / --port flags
        for (int i = 3; i < args.length; i++) {
            if ("--host".equals(args[i]) && i + 1 < args.length) {
                SERVER_IP = args[++i];
            } else if ("--port".equals(args[i]) && i + 1 < args.length) {
                SMTP_PORT = Integer.parseInt(args[++i]);
            }
        }

        String toAddress = args[0];
        String username  = args[1];
        String password  = args[2];
        String fromAddress = username + "@" + FROM_DOMAIN;

        System.out.println();
        System.out.println(BOLD + CYAN + "╔════════════════════════════════════════════════╗" + RESET);
        System.out.println(BOLD + CYAN + "║       Send Test Email via SMTP + STARTTLS      ║" + RESET);
        System.out.println(BOLD + CYAN + "╚════════════════════════════════════════════════╝" + RESET);
        System.out.println();
        info("Server", SERVER_IP + ":" + SMTP_PORT);
        info("From  ", fromAddress);
        info("To    ", toAddress);
        System.out.println();

        Socket socket = null;
        BufferedReader in = null;
        PrintWriter out = null;

        try {
            // ── Connect ────────────────────────────────────────────
            step("Connecting to " + SERVER_IP + ":" + SMTP_PORT + "...");
            socket = new Socket();
            socket.connect(new InetSocketAddress(SERVER_IP, SMTP_PORT), TIMEOUT_MS);
            socket.setSoTimeout(TIMEOUT_MS);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);

            // ── Banner ─────────────────────────────────────────────
            String banner = readResponse(in);
            expect("220", banner, "SMTP Banner");

            // ── EHLO ───────────────────────────────────────────────
            send(out, "EHLO test.local");
            String ehlo = readMultilineResponse(in);
            step("EHLO accepted — capabilities received");

            // ── STARTTLS ───────────────────────────────────────────
            send(out, "STARTTLS");
            String starttlsResp = readResponse(in);
            expect("220", starttlsResp, "STARTTLS");

            // ── TLS Upgrade ────────────────────────────────────────
            step("Upgrading to TLS...");
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, new TrustManager[]{new TrustAllManager()}, new java.security.SecureRandom());
            SSLSocketFactory factory = ctx.getSocketFactory();
            SSLSocket sslSocket = (SSLSocket) factory.createSocket(socket, SERVER_IP, SMTP_PORT, true);

            SSLParameters params = sslSocket.getSSLParameters();
            params.setServerNames(java.util.Collections.singletonList(new SNIHostName(MAIL_HOST)));
            sslSocket.setSSLParameters(params);

            sslSocket.startHandshake();
            step("TLS handshake complete — " + sslSocket.getSession().getProtocol());

            in = new BufferedReader(new InputStreamReader(sslSocket.getInputStream()));
            out = new PrintWriter(sslSocket.getOutputStream(), true);

            // ── EHLO again after TLS ───────────────────────────────
            send(out, "EHLO test.local");
            String ehlo2 = readMultilineResponse(in);

            // ── AUTH LOGIN ─────────────────────────────────────────
            step("Authenticating as '" + username + "'...");
            send(out, "AUTH LOGIN");
            String authResp = readResponse(in);
            expect("334", authResp, "AUTH LOGIN prompt");

            send(out, Base64.getEncoder().encodeToString(username.getBytes()));
            String userResp = readResponse(in);
            expect("334", userResp, "Username accepted");

            send(out, Base64.getEncoder().encodeToString(password.getBytes()));
            String passResp = readResponse(in);
            expect("235", passResp, "Authentication");

            // ── MAIL FROM ──────────────────────────────────────────
            send(out, "MAIL FROM:<" + fromAddress + ">");
            String mailResp = readResponse(in);
            expect("250", mailResp, "MAIL FROM");

            // ── RCPT TO ────────────────────────────────────────────
            send(out, "RCPT TO:<" + toAddress + ">");
            String rcptResp = readResponse(in);
            expect("250", rcptResp, "RCPT TO");

            // ── DATA ───────────────────────────────────────────────
            send(out, "DATA");
            String dataResp = readResponse(in);
            expect("354", dataResp, "DATA");

            // ── Message Body ───────────────────────────────────────
            String dateStr = java.time.ZonedDateTime.now()
                .format(java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME);

            StringBuilder msg = new StringBuilder();
            msg.append("From: " + fromAddress + "\r\n");
            msg.append("To: " + toAddress + "\r\n");
            msg.append("Subject: Test Email from Java - toadvm.com\r\n");
            msg.append("Date: " + dateStr + "\r\n");
            msg.append("MIME-Version: 1.0\r\n");
            msg.append("Content-Type: text/plain; charset=UTF-8\r\n");
            msg.append("X-Mailer: MailServerTest/Java\r\n");
            msg.append("\r\n");
            msg.append("Hello!\r\n");
            msg.append("\r\n");
            msg.append("This is a test email sent from Java via SMTP+STARTTLS.\r\n");
            msg.append("Server: " + MAIL_HOST + " (" + SERVER_IP + ")\r\n");
            msg.append("Port: " + SMTP_PORT + " (Submission + STARTTLS)\r\n");
            msg.append("Auth: LOGIN as " + username + "\r\n");
            msg.append("Time: " + dateStr + "\r\n");
            msg.append("\r\n");
            msg.append("If you received this, the mail server is working correctly!\r\n");
            msg.append("\r\n");
            msg.append("--\r\n");
            msg.append("mail.toadvm.com\r\n");

            out.print(msg.toString());
            out.print("\r\n.\r\n");
            out.flush();

            String sendResp = readResponse(in);
            expect("250", sendResp, "Message accepted");

            // ── QUIT ───────────────────────────────────────────────
            send(out, "QUIT");
            try { readResponse(in); } catch (Exception ignore) {}

            System.out.println();
            System.out.println(GREEN + BOLD + "  ✓ EMAIL SENT SUCCESSFULLY!" + RESET);
            System.out.println(GREEN + "    From: " + fromAddress + RESET);
            System.out.println(GREEN + "    To:   " + toAddress + RESET);
            System.out.println();

        } catch (ConnectException e) {
            System.out.println();
            System.out.println(RED + BOLD + "  ✗ Connection refused on port " + SMTP_PORT + RESET);
            System.out.println(RED + "    Your ISP/network may be blocking outbound port " + SMTP_PORT + RESET);
            System.out.println(RED + "    Try running this on the server directly." + RESET);
            System.out.println();
            System.exit(1);
        } catch (Exception e) {
            System.out.println();
            System.out.println(RED + BOLD + "  ✗ FAILED: " + e.getMessage() + RESET);
            System.out.println();
            System.exit(1);
        } finally {
            try { if (socket != null) socket.close(); } catch (Exception ignore) {}
        }
    }

    // ── Helpers ────────────────────────────────────────────────────────

    static void send(PrintWriter out, String cmd) {
        String display = cmd;
        // Mask base64-encoded credentials
        if (cmd.matches("^[A-Za-z0-9+/=]{4,}$")) display = "****";
        step("→ " + display);
        out.println(cmd);
    }

    static String readResponse(BufferedReader in) throws IOException {
        String line = in.readLine();
        if (line == null) throw new IOException("Connection closed by server");
        step("← " + line);
        return line;
    }

    static String readMultilineResponse(BufferedReader in) throws IOException {
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = in.readLine()) != null) {
            sb.append(line).append("\n");
            // Multi-line responses have "-" after code, last line has space
            if (line.length() >= 4 && line.charAt(3) == ' ') break;
        }
        step("← (multi-line response received)");
        return sb.toString();
    }

    static void expect(String code, String response, String label) {
        if (response != null && response.startsWith(code)) {
            System.out.println("  " + GREEN + "✓" + RESET + " " + label + ": " + response);
        } else {
            throw new RuntimeException(label + " failed — expected " + code + ", got: " + response);
        }
    }

    private static void step(String msg) {
        System.out.println("  " + CYAN + "•" + RESET + " " + msg);
    }

    private static void info(String label, String value) {
        System.out.println("  " + BOLD + label + RESET + "  " + value);
    }

    // ── Trust-all for self-signed cert compatibility ───────────────────
    private static class TrustAllManager implements javax.net.ssl.X509TrustManager {
        public java.security.cert.X509Certificate[] getAcceptedIssuers() { return null; }
        public void checkClientTrusted(java.security.cert.X509Certificate[] c, String a) {}
        public void checkServerTrusted(java.security.cert.X509Certificate[] c, String a) {}
    }
}
