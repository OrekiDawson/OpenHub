import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** 核对安装过任一已公开版本的用户仍可升级。 */
public final class VerifyVersionCode {
    public static void main(String[] args) throws InterruptedException {
        try {
            int candidateCode;
            try (var input = Files.newInputStream(Path.of("gradle.properties"))) {
                candidateCode = readVersionCode(input, "当前发行");
            }
            if (args.length == 1 && args[0].equals("--print-current")) {
                System.out.println(candidateCode);
                return;
            }
            if (args.length != 0) throw new IllegalArgumentException("用法：VerifyVersionCode.java [--print-current]");
            verifyVersionCodes(candidateCode);
        } catch (IOException | IllegalArgumentException error) {
            new PrintWriter(System.err, true, StandardCharsets.UTF_8).println(error.getMessage());
            System.exit(1);
        }
    }

    private static void verifyVersionCodes(int candidateCode) throws IOException, InterruptedException {
        try (var tags = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            String tag;
            while ((tag = tags.readLine()) != null) {
                if (tag.isEmpty()) continue;
                String label = "已公开发行 " + tag;
                int previousCode = readPublishedCode(tag, label);
                if (candidateCode <= previousCode) {
                    throw new IOException("VERSION_CODE " + candidateCode + " 必须高于 " + label
                            + " 的 " + previousCode + "。");
                }
            }
        }
    }

    private static int readPublishedCode(String tag, String label) throws IOException, InterruptedException {
        var git = new ProcessBuilder("git", "show", "refs/tags/" + tag + "^{commit}:gradle.properties")
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        byte[] content;
        try (var output = git.getInputStream()) {
            content = output.readAllBytes();
        }
        if (git.waitFor() != 0) {
            throw new IOException("无法读取 " + label + " 标签中的 gradle.properties。");
        }
        return readVersionCode(new ByteArrayInputStream(content), label);
    }

    private static int readVersionCode(InputStream input, String label) throws IOException {
        var properties = new Properties();
        properties.load(input);
        String value = properties.getProperty("VERSION_CODE", "").trim();
        try {
            int code = Integer.parseInt(value);
            if (code > 0) return code;
        } catch (NumberFormatException ignored) {
            // 缺失、非整数或超出 Android 版本代码范围。
        }
        throw new IOException(label + " 的 VERSION_CODE 必须是正整数。");
    }
}
