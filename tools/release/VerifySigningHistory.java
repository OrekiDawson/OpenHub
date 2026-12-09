import com.android.apksig.SigningCertificateLineage;
import com.android.apksig.SigningCertificateLineage.SignerCapabilities;
import java.io.File;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.util.HexFormat;
import java.util.List;

/** 在签名之前核对两个混合签名者的谱系，以及原始签名者保留已安装数据的权限。 */
class VerifySigningHistory {
    private record Ancestor(X509Certificate certificate, SignerCapabilities capabilities) {}

    public static void main(String[] args) {
        if (args.length != 5) {
            System.err.println("需要两个谱系文件，以及原始、混合经典和混合 PQC 证书的 SHA-256。");
            System.exit(2);
        }
        try {
            String original = normalizeFingerprint(args[2]);
            String classical = normalizeFingerprint(args[3]);
            String pqc = normalizeFingerprint(args[4]);
            require(!original.equals(classical) && !original.equals(pqc) && !classical.equals(pqc),
                    "原始证书和两个混合签名证书必须互不相同。");
            List<Ancestor> classicalAncestry = verify(args[0], original, classical, "经典");
            List<Ancestor> pqcAncestry = verify(args[1], original, pqc, "PQC");
            require(classicalAncestry.equals(pqcAncestry), "经典和 PQC 签名谱系的共同证书或权限不一致。");
            System.out.println("混合签名谱系与签名身份匹配，原始签名者具备保留已安装数据的权限。");
        } catch (IllegalArgumentException error) {
            System.err.println(error.getMessage());
            System.exit(1);
        } catch (Exception error) {
            System.err.println("无法读取或验证混合签名谱系（" + error.getClass().getSimpleName() + "）。");
            System.exit(1);
        }
    }

    private static List<Ancestor> verify(String path, String original, String current, String role)
            throws Exception {
        SigningCertificateLineage lineage = SigningCertificateLineage.readFromFile(new File(path));
        List<X509Certificate> certificates = lineage.getCertificatesInLineage();
        require(certificates.size() >= 2, role + "谱系没有原始签名证书。");
        X509Certificate originalCertificate = certificates.getFirst();
        require(fingerprint(originalCertificate).equals(original), role + "谱系的原始证书不匹配。");
        require(fingerprint(certificates.getLast()).equals(current), role + "谱系的末尾签名证书不匹配。");
        require(lineage.getSignerCapabilities(originalCertificate).hasInstalledData(),
                role + "谱系未保留原始签名者的已安装数据权限。");
        return certificates.subList(0, certificates.size() - 1).stream()
                .map(certificate -> new Ancestor(certificate, lineage.getSignerCapabilities(certificate)))
                .toList();
    }

    private static String fingerprint(X509Certificate certificate) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded());
        return HexFormat.of().formatHex(digest);
    }

    private static String normalizeFingerprint(String value) {
        require(value.matches("[0-9A-Fa-f]{64}"), "证书指纹必须是 64 位十六进制 SHA-256。");
        return value.toLowerCase(java.util.Locale.ROOT);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }
}
