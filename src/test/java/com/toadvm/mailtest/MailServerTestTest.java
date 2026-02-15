package com.toadvm.mailtest;

import org.junit.jupiter.api.*;

import java.io.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for MailServerTest helper methods and configuration parsing.
 */
class MailServerTestTest {

    // Save original values and restore after each test (static fields are shared)
    private String origHost;
    private String origIp;
    private String origDomain;
    private int origPassed;
    private int origFailed;
    private int origSkipped;

    @BeforeEach
    void setUp() {
        origHost = MailServerTest.MAIL_HOST;
        origIp = MailServerTest.SERVER_IP;
        origDomain = MailServerTest.DOMAIN;
        origPassed = MailServerTest.passed;
        origFailed = MailServerTest.failed;
        origSkipped = MailServerTest.skipped;

        // Reset counters
        MailServerTest.passed = 0;
        MailServerTest.failed = 0;
        MailServerTest.skipped = 0;
    }

    @AfterEach
    void tearDown() {
        MailServerTest.MAIL_HOST = origHost;
        MailServerTest.SERVER_IP = origIp;
        MailServerTest.DOMAIN = origDomain;
        MailServerTest.passed = origPassed;
        MailServerTest.failed = origFailed;
        MailServerTest.skipped = origSkipped;
    }

    // ── padRight tests ─────────────────────────────────────────────────

    @Test
    @DisplayName("padRight pads shorter string to target length")
    void padRight_shortString() {
        String result = MailServerTest.padRight("hello", 10);
        assertEquals(10, result.length());
        assertTrue(result.startsWith("hello"));
        assertEquals("hello     ", result);
    }

    @Test
    @DisplayName("padRight returns exact string if already target length")
    void padRight_exactLength() {
        String result = MailServerTest.padRight("hello", 5);
        assertEquals("hello", result);
    }

    @Test
    @DisplayName("padRight handles empty string")
    void padRight_emptyString() {
        String result = MailServerTest.padRight("", 5);
        assertEquals("     ", result);
        assertEquals(5, result.length());
    }

    @Test
    @DisplayName("padRight handles string longer than target")
    void padRight_longerString() {
        String result = MailServerTest.padRight("hello world", 5);
        assertEquals("hello world", result);
    }

    // ── readStream tests ───────────────────────────────────────────────

    @Test
    @DisplayName("readStream reads all lines from InputStream")
    void readStream_multipleLines() throws IOException {
        String input = "line1\nline2\nline3";
        InputStream is = new ByteArrayInputStream(input.getBytes());
        String result = MailServerTest.readStream(is);
        assertEquals("line1\nline2\nline3\n", result);
    }

    @Test
    @DisplayName("readStream returns empty string for empty stream")
    void readStream_emptyStream() throws IOException {
        InputStream is = new ByteArrayInputStream(new byte[0]);
        String result = MailServerTest.readStream(is);
        assertEquals("", result);
    }

    @Test
    @DisplayName("readStream handles single line without newline")
    void readStream_singleLine() throws IOException {
        InputStream is = new ByteArrayInputStream("single line".getBytes());
        String result = MailServerTest.readStream(is);
        assertEquals("single line\n", result);
    }

    // ── parseArgs tests ────────────────────────────────────────────────

    @Test
    @DisplayName("parseArgs sets MAIL_HOST from --host flag")
    void parseArgs_host() {
        MailServerTest.parseArgs(new String[]{"--host", "mail.example.com"});
        assertEquals("mail.example.com", MailServerTest.MAIL_HOST);
    }

    @Test
    @DisplayName("parseArgs sets SERVER_IP from --ip flag")
    void parseArgs_ip() {
        MailServerTest.parseArgs(new String[]{"--ip", "10.0.0.1"});
        assertEquals("10.0.0.1", MailServerTest.SERVER_IP);
    }

    @Test
    @DisplayName("parseArgs sets DOMAIN from --domain flag")
    void parseArgs_domain() {
        MailServerTest.parseArgs(new String[]{"--domain", "example.com"});
        assertEquals("example.com", MailServerTest.DOMAIN);
    }

    @Test
    @DisplayName("parseArgs handles all flags together")
    void parseArgs_allFlags() {
        MailServerTest.parseArgs(new String[]{
            "--host", "mail.test.com",
            "--ip", "192.168.1.1",
            "--domain", "test.com"
        });
        assertEquals("mail.test.com", MailServerTest.MAIL_HOST);
        assertEquals("192.168.1.1", MailServerTest.SERVER_IP);
        assertEquals("test.com", MailServerTest.DOMAIN);
    }

    @Test
    @DisplayName("parseArgs ignores unknown flags")
    void parseArgs_unknownFlags() {
        String beforeHost = MailServerTest.MAIL_HOST;
        MailServerTest.parseArgs(new String[]{"--unknown", "value"});
        assertEquals(beforeHost, MailServerTest.MAIL_HOST);
    }

    @Test
    @DisplayName("parseArgs handles empty args")
    void parseArgs_emptyArgs() {
        String beforeHost = MailServerTest.MAIL_HOST;
        MailServerTest.parseArgs(new String[]{});
        assertEquals(beforeHost, MailServerTest.MAIL_HOST);
    }

    @Test
    @DisplayName("parseArgs ignores flag at end without value")
    void parseArgs_flagWithoutValue() {
        String beforeHost = MailServerTest.MAIL_HOST;
        MailServerTest.parseArgs(new String[]{"--host"});
        assertEquals(beforeHost, MailServerTest.MAIL_HOST);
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
    @DisplayName("Default DOMAIN is toadvm.com")
    void defaultDomain() {
        assertEquals("toadvm.com", origDomain);
    }

    @Test
    @DisplayName("TIMEOUT_MS is 10 seconds")
    void timeoutValue() {
        assertEquals(10_000, MailServerTest.TIMEOUT_MS);
    }
}
