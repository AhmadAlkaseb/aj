import io.restassured.path.json.JsonPath;
import org.hamcrest.Matcher;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.jupiter.api.Assertions.*;

// Lille testhjælper omkring grpcurl. statusCode er en gRPC-status, ikke en HTTP-status.
record GrpcTestClient(int exitCode, String output) {
    static GrpcTestClient call(String address, String endpoint, String json,
                                     String sessionId, String csrfToken) throws Exception {
        // Output gemmes midlertidigt, så processen ikke kan blokere på en fuld outputbuffer.
        var outputFile = Files.createTempFile("grpc-api-test-", ".txt");
        Process process = null;
        try {
            process = new ProcessBuilder("grpcurl", "-plaintext", "-max-time", "5",
                    "-import-path", "src/main/java", "-proto", "p4_grpc/chat.proto",
                    "-H", "x-session-id: " + sessionId,
                    "-H", "x-csrf-token: " + csrfToken,
                    "-d", "@", address, endpoint)
                    .redirectErrorStream(true).redirectOutput(outputFile.toFile()).start();
            // JSON sendes som UTF-8 via stdin; lukning signalerer, at requesten er færdig.
            try (var input = process.getOutputStream()) {
                input.write(json.getBytes(StandardCharsets.UTF_8));
            }
            assertTrue(process.waitFor(10, TimeUnit.SECONDS), "grpcurl svarede ikke inden 10 sekunder");
            return new GrpcTestClient(process.exitValue(),
                    Files.readString(outputFile, StandardCharsets.UTF_8));
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly().waitFor();
            }
            Files.deleteIfExists(outputFile);
        }
    }

    GrpcTestClient statusCode(String expected) {
        if ("OK".equals(expected)) {
            assertEquals(0, exitCode, output);
        } else {
            assertNotEquals(0, exitCode, output);
            var status = Pattern.compile("(?m)^\\s*Code: (\\w+)\\s*$").matcher(output);
            assertTrue(status.find(), "Intet gRPC-statusfelt i svaret: " + output);
            assertEquals(expected, status.group(1), output);
        }
        return this;
    }

    <T> GrpcTestClient body(String path, Matcher<T> expected) {
        T value = JsonPath.from(output).get(path);
        assertThat(path + " i svaret: " + output, value, expected);
        return this;
    }

    String string(String path) {
        return JsonPath.from(output).getString(path);
    }
}
