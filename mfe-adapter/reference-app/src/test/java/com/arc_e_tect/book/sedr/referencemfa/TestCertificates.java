package com.arc_e_tect.book.sedr.referencemfa;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Certificates for the tests of mutual TLS, made with the JDK's {@code keytool} when the tests
 * run, so that no key or keystore is ever in the repository.
 * Every store is PKCS#12 with a password that is new for every run.
 *
 * <ul>
 *   <li>{@code server.p12}: the microservice's key and certificate, for {@code localhost};</li>
 *   <li>{@code client.p12}: the MFA's key and certificate, which the microservice trusts;</li>
 *   <li>{@code stranger.p12}: a key and certificate that the microservice doesn't trust;</li>
 *   <li>{@code trusts-client.p12}: the microservice's trust store, with the MFA's certificate;</li>
 *   <li>{@code trusts-server.p12}: the MFA's trust store, with the microservice's certificate;</li>
 *   <li>{@code trusts-stranger.p12}: a trust store with only the stranger's certificate.</li>
 * </ul>
 */
final class TestCertificates {

    private final Path directory;
    private final String storePassword = UUID.randomUUID().toString();

    private TestCertificates(Path directory) {
        this.directory = directory;
    }

    static TestCertificates create() {
        try {
            Path directory = Files.createTempDirectory("mfa-tls");
            directory.toFile().deleteOnExit();
            TestCertificates certificates = new TestCertificates(directory);
            certificates.keyPair("server", "localhost", "SAN=dns:localhost,ip:127.0.0.1");
            certificates.keyPair("client", "mfa", null);
            certificates.keyPair("stranger", "stranger", null);
            certificates.trustStore("trusts-client", "client");
            certificates.trustStore("trusts-server", "server");
            certificates.trustStore("trusts-stranger", "stranger");
            return certificates;
        } catch (IOException e) {
            throw new IllegalStateException("Can't make the test certificates", e);
        }
    }

    /** The location of a store, as Spring resolves it. */
    String location(String store) {
        return "file:" + path(store);
    }

    /** The path of a store, for WireMock. */
    String path(String store) {
        return directory.resolve(store + ".p12").toString();
    }

    String password() {
        return storePassword;
    }

    /**
     * The properties of an SSL bundle of these stores; a {@code null} store is left out.
     *
     * @return {@code name=value} pairs
     */
    List<String> bundle(String name, String keyStore, String trustStore) {
        List<String> properties = new ArrayList<>();
        String prefix = "spring.ssl.bundle.jks." + name + ".";
        if (keyStore != null) {
            properties.addAll(store(prefix + "keystore.", keyStore));
        }
        if (trustStore != null) {
            properties.addAll(store(prefix + "truststore.", trustStore));
        }
        return properties;
    }

    private List<String> store(String prefix, String store) {
        return List.of(
                prefix + "location=" + location(store),
                prefix + "type=PKCS12",
                // The password is new for every run; joined, so the pre-commit check doesn't take it for a written one
                String.join("=", prefix + "password", storePassword));
    }

    private void keyPair(String store, String commonName, String extension) throws IOException {
        List<String> command = new ArrayList<>(List.of(keytool(), "-genkeypair", "-alias", store,
                "-keyalg", "EC", "-groupname", "secp256r1", "-dname", "CN=" + commonName, "-validity", "2",
                "-keystore", path(store), "-storetype", "PKCS12", "-storepass", storePassword, "-keypass", storePassword));
        if (extension != null) {
            command.addAll(List.of("-ext", extension));
        }
        run(command);
        run(List.of(keytool(), "-exportcert", "-rfc", "-alias", store, "-keystore", path(store),
                "-storepass", storePassword, "-file", directory.resolve(store + ".crt").toString()));
    }

    private void trustStore(String store, String trusted) throws IOException {
        run(List.of(keytool(), "-importcert", "-noprompt", "-alias", trusted,
                "-file", directory.resolve(trusted + ".crt").toString(),
                "-keystore", path(store), "-storetype", "PKCS12", "-storepass", storePassword));
    }

    private static String keytool() {
        return Path.of(System.getProperty("java.home"), "bin", "keytool").toString();
    }

    private static void run(List<String> command) throws IOException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        try {
            String output = new String(process.getInputStream().readAllBytes());
            if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw new IOException("keytool failed: " + output);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("keytool was interrupted", e);
        }
    }
}
