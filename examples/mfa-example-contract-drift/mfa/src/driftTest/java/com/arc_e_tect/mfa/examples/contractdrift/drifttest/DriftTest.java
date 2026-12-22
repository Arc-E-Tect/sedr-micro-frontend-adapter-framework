package com.arc_e_tect.mfa.examples.contractdrift.drifttest;

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Each kind of drift between the MFA's contract, its implementation and its tests fails the
 * build, so it never reaches production.
 *
 * <p>The example is copied once, without its MFE, and committed to a git repository of its own
 * on {@code main}, as CI checks it out. Each test changes the copy the way a developer might,
 * builds it with Gradle TestKit as CI would, and puts the files it changed back. The copy keeps
 * its build output between tests, so only the first build is slow.
 */
@DisplayName("Drift fails the build")
class DriftTest {

    private static final Path EXAMPLE = Path.of(System.getProperty("example.dir"));
    // Not copied: what a build or npm install makes, and the MFE, which the MFA's build doesn't use
    private static final Set<String> NOT_COPIED = Set.of("build", ".gradle", "mfe", "node_modules");

    private static final String CONTROLLER =
            "mfa/src/main/java/com/arc_e_tect/mfa/examples/contractdrift/FamilyTiesController.java";
    private static final String CONTRACT = "openapi/mfa-api.yaml";

    @TempDir
    static Path copy;

    private final Map<Path, byte[]> originals = new HashMap<>();

    @BeforeAll
    static void copyTheExample() throws IOException, InterruptedException {
        copyTree(EXAMPLE, copy);
        // The framework, through the composite build, from where the example is, not from the copy
        Path settings = copy.resolve("mfa/settings.gradle");
        Path framework = EXAMPLE.resolve("../../mfe-adapter").toRealPath();
        Files.writeString(settings, Files.readString(settings)
                .replace("'../../../mfe-adapter'", "'" + framework.toString().replace('\\', '/') + "'"));
        git("init", "--quiet", "--initial-branch=main");
        git("add", "--all");
        git("commit", "--quiet", "--message=The example as it is on main");
    }

    @AfterEach
    void putTheFilesBack() throws IOException {
        for (Map.Entry<Path, byte[]> original : originals.entrySet()) {
            Files.write(original.getKey(), original.getValue());
        }
    }

    @Test
    @DisplayName("none, in the example as committed: its build passes")
    void noDrift() {
        BuildResult build = build().build();

        assertThat(build.getOutput()).contains("BUILD SUCCESSFUL");
    }

    @Test
    @DisplayName("an operation the MFA serves but its contract doesn't describe: Shadow")
    void undocumentedOperation() throws IOException {
        // A mapping added before the class's closing brace
        change(CONTROLLER, controller -> controller.substring(0, controller.lastIndexOf('}')) + """

                    @GetMapping("/v1/familyties/lastnames/{lastName}/children")
                    ResponseEntity<byte[]> findChildren(HttpServletRequest request) throws IOException {
                        return proxy.forward(request);
                    }
                }
                """);

        assertThat(failingBuild().getOutput()).contains("Execution failed for task ':detectShadowApis'");
        assertThat(report("shadow-api-detector/shadow-apis.adoc"))
                .contains("/v1/familyties/lastnames/{lastName}/children");
    }

    @Test
    @DisplayName("an operation the contract describes but the MFA doesn't serve: Mirage")
    void unimplementedOperation() throws IOException {
        // The method stays, so everything still compiles; only its mapping goes
        change(CONTROLLER, controller -> controller.replace("@DeleteMapping(", "// @DeleteMapping("));

        assertThat(failingBuild().getOutput()).contains("Execution failed for task ':detectMirageApis'");
        assertThat(report("mirage-api-detector/mirage-apis.adoc"))
                .contains("DELETE")
                .contains("deletePerson");
    }

    @Test
    @DisplayName("an operation whose contract tests no class runs: the contract suite's guard")
    void untestedOperation() throws IOException {
        Path test = copy.resolve(
                "mfa/src/contractTest/java/com/arc_e_tect/mfa/examples/contractdrift/contracttest/AddRelationshipContractTest.java");
        originals.put(test, Files.readAllBytes(test));
        Files.delete(test);

        assertThat(failingBuild().getOutput())
                .contains("Every operation of the contract > has a class here that runs its generated contract tests FAILED");
        assertThat(copy.resolve("mfa/build/test-results/contractTest/"
                + "TEST-com.arc_e_tect.mfa.examples.contractdrift.contracttest.EveryOperationIsTestedTest.xml"))
                .content().contains("AddRelationship");
    }

    @Test
    @DisplayName("a contract changed without a new version: the Publisher's version guard")
    void contractChangedWithoutNewVersion() throws IOException {
        change(CONTRACT, contract -> contract.replace(
                "summary: Add a new person to the family tree",
                "summary: Add a person to the family tree"));

        assertThat(failingBuild().getOutput())
                .contains("Execution failed for task ':publishApiContract'")
                .contains("mfa-api changed since the merge-base with main")
                .contains("but its version is still " + contractVersion());
    }

    // ---------------------------------------------------------------------------------------

    /** The contract's version as the example has it, which a changed contract must raise. */
    private static String contractVersion() throws IOException {
        Properties bundle = new Properties();
        try (var reader = Files.newBufferedReader(EXAMPLE.resolve("openapi/mfa-api.bundle.properties"))) {
            bundle.load(reader);
        }
        return bundle.getProperty("version");
    }

    private void change(String file, UnaryOperator<String> edit) throws IOException {
        Path path = copy.resolve(file);
        String before = Files.readString(path);
        String after = edit.apply(before);
        assertThat(after).as("the change to %s", file).isNotEqualTo(before);
        originals.put(path, before.getBytes(StandardCharsets.UTF_8));
        Files.writeString(path, after);
    }

    private static String report(String path) throws IOException {
        return Files.readString(copy.resolve("mfa/build/reports").resolve(path));
    }

    private static BuildResult failingBuild() {
        return build().buildAndFail();
    }

    // The build as CI runs it, without this suite itself
    private static GradleRunner build() {
        return GradleRunner.create()
                .withProjectDir(copy.resolve("mfa").toFile())
                .withArguments("check", "-x", "driftTest", "--continue", "--stacktrace")
                .forwardOutput();
    }

    // Without the user's own git configuration: no identity, signing or hooks needed
    private static void git(String... arguments) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of("git",
                "-c", "user.name=Drift Test", "-c", "user.email=drift-test@example.invalid",
                "-c", "commit.gpgsign=false", "-c", "core.hooksPath=" + copy.resolve(".no-hooks")));
        command.addAll(List.of(arguments));
        Process git = new ProcessBuilder(command).directory(copy.toFile()).inheritIO().start();
        assertThat(git.waitFor()).as("git %s", String.join(" ", arguments)).isZero();
    }

    private static void copyTree(Path from, Path to) throws IOException {
        try (Stream<Path> paths = Files.walk(from)) {
            paths.filter(path -> from.relativize(path).toString().isEmpty()
                            || !notCopied(from.relativize(path)))
                    .forEach(path -> {
                        try {
                            Path target = to.resolve(from.relativize(path).toString());
                            if (!Files.isDirectory(target)) {
                                Files.copy(path, target, StandardCopyOption.COPY_ATTRIBUTES);
                            }
                        } catch (IOException e) {
                            throw new UncheckedIOException(e);
                        }
                    });
        }
    }

    // The MFE at the top, and a build's output at the top or in mfa/
    private static boolean notCopied(Path relative) {
        String first = relative.getName(0).toString();
        return NOT_COPIED.contains(first)
                || (first.equals("mfa") && relative.getNameCount() > 1
                    && NOT_COPIED.contains(relative.getName(1).toString()));
    }
}
