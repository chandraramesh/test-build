package com.toadvm.mailtest;

import org.junit.jupiter.api.*;

import java.io.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for SendTestEmail helper methods and SMTP protocol logic.
 */
class SendTestEmailTest {

    private String origHost;
    private String origIp;
    private String origDomain;
    private int origPort;

    @BeforeEach
    void setUp() {
        origHost = SendTestEmail.MAIL_HOST;
        origIp = SendTestEmail.SERVER_IP;
        origDomain = SendTestEmail.FROM_DOMAIN;
        origPort = SendTestEmail.SMTP_PORT;
    }

    @AfterEach
    void tearDown() {
        SendTestEmail.MAIL_HOST = origHost;
        SendTestEmail.SERVER_IP = origIp;
        SendTestEmail.FROM_DOMAIN = origDomain;
        SendTestEmail.SMTP_PORT = origPort;
    }

    // ── readResponse tests ─────────────────────────────────────────────

    @Test
    @DisplayName("readResponse returns the line from the server")
    void readResponse_returnsLine() throws IOException {
        BufferedReader reader = readerOf("220 mail.toadvm.com ESMTP\r\n");
        String resp = SendTestEmail.readResponse(reader);
        assertEquals("220 mail.toadvm.com ESMTP", resp);
    }

    @Test
    @DisplayName("readResponse throws IOException when connection closed")
    void readResponse_throwsOnNull() {
        BufferedReader reader = readerOf("");
        assertThrows(IOException.class, () -> SendTestEmail.readResponse(reader));
    }

    // ── readMultilineResponse tests ────────────────────────────────────

    @Test
    @DisplayName("readMultilineResponse reads until final line with space after code")
    void readMultilineResponse_basic() throws IOException {
        String input = "250-mail.toadvm.com\r\n250-STARTTLS\r\n250 OK\r\n";
        BufferedReader reader = readerOf(input);
        String result = SendTestEmail.readMultilineResponse(reader);
        assertTrue(result.contains("250-mail.toadvm.com"));
        assertTrue(result.contains("250-STARTTLS"));
        assertTrue(result.contains("250 OK"));
    }

    @Test
    @DisplayName("readMultilineResponse handles single line response")
    void readMultilineResponse_singleLine() throws IOException {
        BufferedReader reader = readerOf("250 OK\r\n");
        String result = SendTestEmail.readMultilineResponse(reader);
        assertTrue(result.contains("250 OK"));
    }

    // ── expect tests ───────────────────────────────────────────────────

    @Test
    @DisplayName("expect succeeds when response starts with expected code")
    void expect_matchingCode() {
        assertDoesNotThrow(() ->
            SendTestEmail.expect("250", "250 OK", "Test")
        );
    }

    @Test
    @DisplayName("expect throws RuntimeException on code mismatch")
    void expect_mismatchingCode() {
        RuntimeException ex = assertThrows(RuntimeException.class, () ->
            SendTestEmail.expect("250", "550 Rejected", "RCPT TO")
        );
        assertTrue(ex.getMessage().contains("RCPT TO"));
        assertTrue(ex.getMessage().contains("expected 250"));
        assertTrue(ex.getMessage().contains("550 Rejected"));
    }

    @Test
    @DisplayName("expect throws RuntimeException on null response")
    void expect_nullResponse() {
        assertThrows(RuntimeException.class, () ->
            SendTestEmail.expect("220", null, "Banner")
        );
    }

    @Test
    @DisplayName("expect matches partial code at start of response")
    void expect_partialMatch() {
        assertDoesNotThrow(() ->
            SendTestEmail.expect("334", "334 VXNlcm5hbWU6", "AUTH prompt")
        );
    }

    // ── send tests (credential masking) ────────────────────────────────

    @Test
    @DisplayName("send writes command to PrintWriter")
    void send_writesCommand() {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw, true);
        SendTestEmail.send(pw, "EHLO test.local");
        assertTrue(sw.toString().contains("EHLO test.local"));
    }

    @Test
    @DisplayName("send masks base64-encoded credentials in output")
    void send_masksCredentials() {
        // Base64 "admin" = "YWRtaW4="
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw, true);

        // Capture stdout to verify masking
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PrintStream origOut = System.out;
        System.setOut(new PrintStream(baos));
        try {
            SendTestEmail.send(pw, "YWRtaW4=");
        } finally {
            System.setOut(origOut);
        }
        String consoleOutput = baos.toString();
        assertTrue(consoleOutput.contains("****"), "Credentials should be masked in console output");

        // But the actual data sent to the writer should contain the real value
        assertTrue(sw.toString().contains("YWRtaW4="));
    }

    @Test
    @DisplayName("send does not mask normal SMTP commands")
    void send_doesNotMaskCommands() {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw, true);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PrintStream origOut = System.out;
        System.setOut(new PrintStream(baos));
        try {
            SendTestEmail.send(pw, "MAIL FROM:<admin@toadvm.com>");
        } finally {
            System.setOut(origOut);
        }
        String consoleOutput = baos.toString();
        assertTrue(consoleOutput.contains("MAIL FROM:<admin@toadvm.com>"));
        assertFalse(consoleOutput.contains("****"));
    }

    // ── Configuration defaults ─────────────────────────────────────────

    @Test
    @DisplayName("Default MAIL_HOST is mail.toadvm.com")
    void defaultMailHost() {
        assertEquals("mail.toadvm.com", origHost);
    }

    @Test
    @DisplayName("Default SERVER_IP is 167.172.239.141")
    void defaultServerIp() {
        assertEquals("167.172.239.141", origIp);
    }

    @Test
    @DisplayName("Default FROM_DOMAIN is toadvm.com")
    void defaultFromDomain() {
        assertEquals("toadvm.com", origDomain);
    }

    @Test
    @DisplayName("Default SMTP_PORT is 587")
    void defaultSmtpPort() {
        assertEquals(587, origPort);
    }

    @Test
    @DisplayName("TIMEOUT_MS is 15 seconds")
    void timeoutValue() {
        assertEquals(15_000, SendTestEmail.TIMEOUT_MS);
    }

    // ── Argument parsing (inline in main, tested via field mutation) ───

    @Test
    @DisplayName("From address is constructed from username and domain")
    void fromAddressFormat() {
        String fromAddress = "admin" + "@" + SendTestEmail.FROM_DOMAIN;
        assertEquals("admin@toadvm.com", fromAddress);
    }

    // ── Helper ─────────────────────────────────────────────────────────

    private BufferedReader readerOf(String text) {
        return new BufferedReader(new InputStreamReader(
            new ByteArrayInputStream(text.getBytes())
        ));
    }
}
